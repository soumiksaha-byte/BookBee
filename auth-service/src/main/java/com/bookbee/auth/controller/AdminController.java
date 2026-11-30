package com.bookbee.auth.controller;

import com.bookbee.auth.dto.SellerDecisionRequest;
import com.bookbee.auth.dto.UserResponse;
import com.bookbee.auth.model.UserStatus;
import com.bookbee.auth.service.AuthService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin endpoints used to verify sellers that applied via signup.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AuthService authService;

    public AdminController(AuthService authService) {
        this.authService = authService;
    }

    /** List sellers, optionally filtered by status (e.g. ?status=PENDING). */
    @GetMapping("/sellers")
    public List<UserResponse> listSellers(@RequestParam(required = false) String status) {
        UserStatus statusFilter = null;
        if (status != null && !status.isBlank()) {
            try {
                statusFilter = UserStatus.valueOf(status.trim().toUpperCase());
            } catch (Exception e) {
                statusFilter = UserStatus.PENDING;
            }
        }
        return authService.listSellers(statusFilter);
    }

    @GetMapping("/sellers/{id}")
    public UserResponse getSeller(@PathVariable Long id) {
        return authService.getSeller(id);
    }

    @PostMapping("/sellers/{id}/approve")
    public UserResponse approveSeller(@PathVariable Long id) {
        return authService.approveSeller(id);
    }

    @PostMapping("/sellers/{id}/reject")
    public UserResponse rejectSeller(@PathVariable Long id,
                                     @RequestBody(required = false) SellerDecisionRequest request) {
        return authService.rejectSeller(id, request);
    }
}
