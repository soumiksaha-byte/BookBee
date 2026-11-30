package com.bookbee.order.service;

import com.bookbee.order.clients.CatalogClient;
import com.bookbee.order.clients.PaymentClient;
import com.bookbee.order.dto.BookSnapshot;
import com.bookbee.order.dto.CreateOrderRequest;
import com.bookbee.order.dto.MarkPaidRequest;
import com.bookbee.order.dto.OrderItemRequest;
import com.bookbee.order.dto.OrderItemResponse;
import com.bookbee.order.dto.OrderResponse;
import com.bookbee.order.dto.PaymentFailedRequest;
import com.bookbee.order.dto.PaymentIntentRequest;
import com.bookbee.order.dto.PaymentIntentResponse;
import com.bookbee.order.dto.StockItemRequest;
import com.bookbee.order.dto.StockReleaseRequest;
import com.bookbee.order.dto.StockReserveRequest;
import com.bookbee.order.dto.StockReserveResponse;
import com.bookbee.order.exception.ApiException;
import com.bookbee.order.model.Order;
import com.bookbee.order.model.OrderItem;
import com.bookbee.order.model.OrderStatus;
import com.bookbee.order.repository.OrderRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import feign.FeignException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private static final List<OrderStatus> PURCHASED_STATUSES =
            List.of(OrderStatus.CONFIRMED, OrderStatus.SHIPPED, OrderStatus.DELIVERED);

    private final OrderRepository orderRepository;
    private final CatalogClient catalogClient;
    private final PaymentClient paymentClient;
    private final ObjectMapper objectMapper;

    public OrderService(OrderRepository orderRepository,
                        CatalogClient catalogClient,
                        PaymentClient paymentClient,
                        ObjectMapper objectMapper) {
        this.orderRepository = orderRepository;
        this.catalogClient = catalogClient;
        this.paymentClient = paymentClient;
        this.objectMapper = objectMapper;
    }

    // ---------- Buyer ----------

    /**
     * Checkout: reserves stock in the catalogue, persists the PENDING order and
     * creates a payment intent. Compensates (releases stock, cancels the order)
     * if payment initiation fails.
     */
    public OrderResponse create(CreateOrderRequest request, Long buyerId, String buyerEmail, String buyerName) {
        if (request.items() == null || request.items().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Order must contain at least one item");
        }

        StockReserveRequest reserveRequest = new StockReserveRequest(request.items().stream()
                .map(item -> new StockItemRequest(item.bookId(), item.quantity()))
                .toList());

        StockReserveResponse reserved;
        try {
            reserved = catalogClient.reserve(reserveRequest);
        } catch (FeignException fe) {
            throw translate(fe, "Unable to reserve books from the catalogue");
        } catch (RuntimeException e) {
            log.error("Catalogue reserve call failed", e);
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Unable to reserve books from the catalogue");
        }

        Map<Long, Integer> quantities = request.items().stream()
                .collect(Collectors.toMap(OrderItemRequest::bookId, OrderItemRequest::quantity,
                        Integer::sum));

        Order order = new Order();
        order.setOrderNumber(generateOrderNumber());
        order.setBuyerId(buyerId);
        order.setBuyerEmail(buyerEmail);
        order.setBuyerName(buyerName);
        order.setStatus(OrderStatus.PENDING);
        order.setShippingAddress(request.shippingAddress());

        BigDecimal total = BigDecimal.ZERO;
        String currency = "usd";
        List<OrderItem> items = new ArrayList<>();
        for (BookSnapshot snapshot : reserved.books()) {
            int quantity = quantities.getOrDefault(snapshot.bookId(), 1);
            OrderItem item = new OrderItem();
            item.setOrder(order);
            item.setBookId(snapshot.bookId());
            item.setTitle(snapshot.title());
            item.setAuthor(snapshot.author());
            item.setUnitPrice(snapshot.price());
            item.setQuantity(quantity);
            item.setSellerId(snapshot.sellerId());
            items.add(item);
            total = total.add(snapshot.price().multiply(BigDecimal.valueOf(quantity)));
            if (snapshot.currency() != null && !snapshot.currency().isBlank()) {
                currency = snapshot.currency();
            }
        }
        order.setItems(items);
        order.setTotalAmount(total);
        order.setCurrency(currency);

        Order saved;
        try {
            saved = orderRepository.save(order);
        } catch (Exception e) {
            releaseStock(reserveRequest);
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to create the order");
        }

        try {
            PaymentIntentResponse intent = paymentClient.createIntent(
                    new PaymentIntentRequest(saved.getId(), total, currency, buyerEmail, buyerId));
            saved.setPaymentId(intent.paymentId());
            saved.setPaymentClientSecret(intent.clientSecret());
            saved = orderRepository.save(saved);
            return OrderResponse.from(saved);
        } catch (Exception e) {
            log.error("Payment initiation failed for order {}", saved.getOrderNumber(), e);
            releaseStock(reserveRequest);
            saved.setStatus(OrderStatus.CANCELLED);
            orderRepository.save(saved);
            throw new ApiException(HttpStatus.BAD_GATEWAY,
                    "Could not start the payment for this order. No charge was made.");
        }
    }

    public List<OrderResponse> myOrders(Long buyerId) {
        return orderRepository.findByBuyerIdOrderByCreatedAtDesc(buyerId).stream()
                .map(OrderResponse::from)
                .toList();
    }

    public OrderResponse get(Long id, Long requesterId, String role) {
        Order order = find(id);
        if (!isAdmin(role) && !order.getBuyerId().equals(requesterId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Order not found");
        }
        return OrderResponse.from(order);
    }

    /** Buyer may cancel only a PENDING (unpaid) order; stock is released. */
    public OrderResponse cancel(Long id, Long buyerId) {
        Order order = find(id);
        if (!order.getBuyerId().equals(buyerId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Order not found");
        }
        if (order.getStatus() != OrderStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Only unpaid orders can be cancelled (current status: " + order.getStatus() + ")");
        }
        order.setStatus(OrderStatus.CANCELLED);
        order = orderRepository.save(order);
        releaseStockFor(order);
        try {
            paymentClient.cancelPaymentForOrder(order.getId());
        } catch (Exception e) {
            log.warn("Could not cancel payment for order {}: {}", order.getOrderNumber(), e.getMessage());
        }
        return OrderResponse.from(order);
    }

    // ---------- Seller ----------

    /** Orders that contain at least one book of this seller, with only their line items. */
    public List<OrderResponse> sellerOrders(Long sellerId) {
        return orderRepository.findBySellerId(sellerId).stream()
                .map(order -> toSellerView(order, sellerId))
                .toList();
    }

    // ---------- Admin ----------

    public List<OrderResponse> adminList(OrderStatus status) {
        List<Order> orders = status == null
                ? orderRepository.findAllByOrderByCreatedAtDesc()
                : orderRepository.findByStatusOrderByCreatedAtDesc(status);
        return orders.stream().map(OrderResponse::from).toList();
    }

    public OrderResponse updateStatus(Long id, OrderStatus newStatus) {
        Order order = find(id);
        if (newStatus == OrderStatus.PENDING) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Orders cannot be moved back to PENDING");
        }
        OrderStatus previous = order.getStatus();
        order.setStatus(newStatus);
        order = orderRepository.save(order);
        if (newStatus == OrderStatus.CANCELLED && previous != OrderStatus.CANCELLED
                && previous != OrderStatus.DELIVERED) {
            releaseStockFor(order);
            try {
                paymentClient.cancelPaymentForOrder(order.getId());
            } catch (Exception e) {
                log.warn("Could not cancel payment for order {}: {}", order.getOrderNumber(), e.getMessage());
            }
        }
        return OrderResponse.from(order);
    }

    // ---------- Internal (called by payment / review services) ----------

    public void markPaid(Long orderId, MarkPaidRequest request) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found"));
        if (order.getStatus() == OrderStatus.PENDING) {
            order.setStatus(OrderStatus.CONFIRMED);
            if (request != null && request.paymentId() != null) {
                order.setPaymentId(request.paymentId());
            }
            orderRepository.save(order);
            log.info("Order {} marked as CONFIRMED after successful payment", order.getOrderNumber());
        }
    }

    public void markPaymentFailed(Long orderId, PaymentFailedRequest request) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found"));
        if (order.getStatus() == OrderStatus.PENDING) {
            order.setStatus(OrderStatus.CANCELLED);
            orderRepository.save(order);
            releaseStockFor(order);
            log.info("Order {} cancelled after payment failure: {}", order.getOrderNumber(),
                    request == null ? "unknown reason" : request.reason());
        }
    }

    public boolean hasPurchased(Long bookId, Long buyerId) {
        return orderRepository.existsPurchase(buyerId, bookId, PURCHASED_STATUSES);
    }

    // ---------- Helpers ----------

    private OrderResponse toSellerView(Order order, Long sellerId) {
        List<OrderItemResponse> sellerItems = order.getItems().stream()
                .filter(item -> sellerId.equals(item.getSellerId()))
                .map(item -> new OrderItemResponse(
                        item.getBookId(),
                        item.getTitle(),
                        item.getAuthor(),
                        item.getUnitPrice(),
                        item.getQuantity(),
                        item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())),
                        item.getSellerId()))
                .toList();
        BigDecimal sellerTotal = sellerItems.stream()
                .map(OrderItemResponse::subtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new OrderResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getBuyerId(),
                order.getBuyerEmail(),
                order.getBuyerName(),
                sellerItems,
                sellerTotal,
                order.getCurrency(),
                order.getStatus(),
                order.getPaymentId(),
                null,
                order.getShippingAddress(),
                order.getCreatedAt(),
                order.getUpdatedAt());
    }

    private void releaseStockFor(Order order) {
        List<StockItemRequest> items = order.getItems().stream()
                .map(item -> new StockItemRequest(item.getBookId(), item.getQuantity()))
                .toList();
        releaseStock(new StockReleaseRequest(items));
    }

    private void releaseStock(StockReleaseRequest request) {
        try {
            catalogClient.release(request);
        } catch (Exception e) {
            log.error("Failed to release stock, manual correction may be required", e);
        }
    }

    private Order find(Long id) {
        return orderRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found"));
    }

    private boolean isAdmin(String role) {
        return "ADMIN".equalsIgnoreCase(role);
    }

    private String generateOrderNumber() {
        return "BB-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
    }

    private ApiException translate(FeignException fe, String fallback) {
        String message = extractMessage(fe, fallback);
        if (fe.status() == 409) {
            return new ApiException(HttpStatus.CONFLICT, message);
        }
        if (fe.status() == 404) {
            return new ApiException(HttpStatus.NOT_FOUND, message);
        }
        if (fe.status() >= 400 && fe.status() < 500) {
            return new ApiException(HttpStatus.BAD_REQUEST, message);
        }
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, fallback);
    }

    private String extractMessage(FeignException fe, String fallback) {
        try {
            String content = fe.contentUTF8();
            if (content != null && !content.isBlank()) {
                JsonNode node = objectMapper.readTree(content);
                if (node.hasNonNull("message")) {
                    return node.get("message").asText();
                }
            }
        } catch (Exception ignored) {
            // fall through to the generic message
        }
        return fallback;
    }
}
