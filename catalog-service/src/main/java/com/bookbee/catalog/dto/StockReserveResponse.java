package com.bookbee.catalog.dto;

import java.util.List;

public record StockReserveResponse(List<BookSnapshot> books) {
}
