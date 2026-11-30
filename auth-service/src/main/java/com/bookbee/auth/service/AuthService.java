package com.bookbee.auth.service;

import com.bookbee.auth.config.TokenService;
import com.bookbee.auth.dto.AuthResponse;
import com.bookbee.auth.dto.LoginRequest;
import com.bookbee.auth.dto.SellerDecisionRequest;
import com.bookbee.auth.dto.SignupRequest;
import com.bookbee.auth.dto.UserResponse;
import com.bookbee.auth.exception.ApiException;
import com.bookbee.auth.model.Role;
import com.bookbee.auth.model.User;
import com.bookbee.auth.model.UserStatus;
import com.bookbee.auth.repository.UserRepository;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       TokenService tokenService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
    }

    /** Buyer signup is active immediately; seller signup goes to PENDING for admin approval. */
    public AuthResponse signup(SignupRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "An account with this email already exists");
        }

        Role role;
        try {
            role = Role.valueOf(request.role().trim().toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Role must be BUYER or SELLER");
        }
        if (role == Role.ADMIN) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Admin accounts cannot be created via signup");
        }
        if (role == Role.SELLER && (request.shopName() == null || request.shopName().isBlank())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Shop name is required for seller signup");
        }

        User user = new User();
        user.setName(request.name().trim());
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setRole(role);
        user.setPhone(request.phone());
        user.setShopName(request.shopName() == null ? null : request.shopName().trim());
        if (role == Role.SELLER) {
            user.setStatus(UserStatus.PENDING);
        } else {
            user.setStatus(UserStatus.ACTIVE);
        }
        userRepository.save(user);

        UserResponse response = UserResponse.from(user);
        if (role == Role.SELLER) {
            return AuthResponse.pending(
                    "Seller application submitted successfully. An admin will verify your details shortly.",
                    response);
        }
        return AuthResponse.withToken("Registration successful", tokenService.generateToken(user), response);
    }

    public AuthResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));
        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }

        if (user.getRole() == Role.SELLER) {
            if (user.getStatus() == UserStatus.PENDING) {
                throw new ApiException(HttpStatus.FORBIDDEN,
                        "Your seller account is awaiting admin approval");
            }
            if (user.getStatus() == UserStatus.REJECTED) {
                String reason = user.getRejectionReason() == null ? "" : " - " + user.getRejectionReason();
                throw new ApiException(HttpStatus.FORBIDDEN,
                        "Your seller application was rejected" + reason);
            }
        }
        if (user.getStatus() == UserStatus.REJECTED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Your account has been disabled");
        }

        return AuthResponse.withToken("Login successful", tokenService.generateToken(user),
                UserResponse.from(user));
    }

    public UserResponse me(Long userId) {
        return UserResponse.from(findUser(userId));
    }

    // ----- Admin: seller verification -----

    public List<UserResponse> listSellers(UserStatus statusFilter) {
        List<User> sellers = statusFilter == null
                ? userRepository.findByRole(Role.SELLER)
                : userRepository.findByRoleAndStatus(Role.SELLER, statusFilter);
        return sellers.stream().map(UserResponse::from).toList();
    }

    public UserResponse getSeller(Long id) {
        User user = findUser(id);
        requireSeller(user);
        return UserResponse.from(user);
    }

    public UserResponse approveSeller(Long id) {
        User user = findUser(id);
        requireSeller(user);
        if (user.getStatus() != UserStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "Seller is not pending approval (current status: "
                    + user.getStatus() + ")");
        }
        user.setStatus(UserStatus.APPROVED);
        user.setRejectionReason(null);
        userRepository.save(user);
        return UserResponse.from(user);
    }

    public UserResponse rejectSeller(Long id, SellerDecisionRequest request) {
        User user = findUser(id);
        requireSeller(user);
        if (user.getStatus() != UserStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "Seller is not pending approval (current status: "
                    + user.getStatus() + ")");
        }
        user.setStatus(UserStatus.REJECTED);
        String reason = (request == null || request.reason() == null || request.reason().isBlank())
                ? "Did not meet the verification requirements"
                : request.reason().trim();
        user.setRejectionReason(reason);
        userRepository.save(user);
        return UserResponse.from(user);
    }

    private User findUser(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private void requireSeller(User user) {
        if (user.getRole() != Role.SELLER) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "User is not a seller");
        }
    }
}
