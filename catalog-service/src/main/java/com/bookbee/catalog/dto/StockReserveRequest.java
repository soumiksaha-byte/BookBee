package com.bookbee.catalog.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record StockReserveRequest(
        @NotEmpty(message = "items are required")
        List<StockItemRequest> items) {
}
