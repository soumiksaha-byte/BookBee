package com.bookbee.order.repository;

import com.bookbee.order.model.Order;
import com.bookbee.order.model.OrderStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<Order, Long> {

    List<Order> findByBuyerIdOrderByCreatedAtDesc(Long buyerId);

    List<Order> findByStatusOrderByCreatedAtDesc(OrderStatus status);

    List<Order> findAllByOrderByCreatedAtDesc();

    Optional<Order> findByOrderNumber(String orderNumber);

    @Query("SELECT DISTINCT o FROM Order o JOIN o.items i WHERE i.sellerId = :sellerId "
            + "ORDER BY o.createdAt DESC")
    List<Order> findBySellerId(@Param("sellerId") Long sellerId);

    @Query("SELECT CASE WHEN COUNT(i) > 0 THEN true ELSE false END "
            + "FROM Order o JOIN o.items i "
            + "WHERE o.buyerId = :buyerId AND i.bookId = :bookId AND o.status IN :statuses")
    boolean existsPurchase(@Param("buyerId") Long buyerId,
                           @Param("bookId") Long bookId,
                           @Param("statuses") List<OrderStatus> statuses);
}
