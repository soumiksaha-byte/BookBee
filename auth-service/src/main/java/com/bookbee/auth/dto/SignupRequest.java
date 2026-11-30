package com.bookbee.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Signup request. Buyers only need name/email/password.
 * Sellers additionally provide shopName and phone; their account starts as PENDING.
 */
public record SignupRequest(
        @NotBlank(message = "Name is required")
        String name,

        @NotBlank(message = "Email is required")
        @Email(message = "Email must be valid")
        String email,

        @NotBlank(message = "Password is required")
        @Size(min = 6, message = "Password must be at least 6 characters")
        String password,

        @NotBlank(message = "Role is required (BUYER or SELLER)")
        String role,

        String phone,

        String shopName) {
}
