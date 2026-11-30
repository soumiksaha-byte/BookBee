package com.bookbee.order.dto;

import java.util.List;

public record StockReleaseRequest(List<StockItemRequest> items) {
}
