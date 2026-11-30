package com.bookbee.auth.model;

/**
 * Lifecycle of a user account.
 * Buyers and admins are ACTIVE immediately; sellers go PENDING -> APPROVED / REJECTED.
 */
public enum UserStatus {
    ACTIVE,
    PENDING,
    APPROVED,
    REJECTED
}
