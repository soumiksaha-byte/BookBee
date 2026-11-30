package com.bookbee.catalog.dto;

import java.util.List;

public record StockReleaseRequest(List<StockItemRequest> items) {
}
