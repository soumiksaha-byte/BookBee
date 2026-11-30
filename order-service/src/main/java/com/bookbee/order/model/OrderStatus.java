package com.bookbee.order.model;

public enum OrderStatus {
    /** Created, stock reserved, waiting for payment. */
    PENDING,
    /** Payment succeeded. */
    CONFIRMED,
    SHIPPED,
    DELIVERED,
    /** Cancelled by buyer/admin or payment failed; stock released. */
    CANCELLED
}
