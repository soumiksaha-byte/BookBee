package com.bookbee.auth.dto;

import com.bookbee.auth.model.Role;
import com.bookbee.auth.model.User;
import com.bookbee.auth.model.UserStatus;
import java.time.LocalDateTime;

public record UserResponse(
        Long id,
        String name,
        String email,
        Role role,
        UserStatus status,
        String phone,
        String shopName,
        String rejectionReason,
        LocalDateTime createdAt) {

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.getStatus(),
                user.getPhone(),
                user.getShopName(),
                user.getRejectionReason(),
                user.getCreatedAt());
    }
}
