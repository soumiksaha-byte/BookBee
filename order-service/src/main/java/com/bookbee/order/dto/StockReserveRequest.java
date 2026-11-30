package com.bookbee.order.dto;

import java.util.List;

public record StockReserveRequest(List<StockItemRequest> items) {
}
