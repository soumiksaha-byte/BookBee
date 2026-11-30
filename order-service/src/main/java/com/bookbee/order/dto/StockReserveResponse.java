package com.bookbee.order.dto;

import java.util.List;

public record StockReserveResponse(List<BookSnapshot> books) {
}
