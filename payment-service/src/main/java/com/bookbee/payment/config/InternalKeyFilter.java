package com.bookbee.payment.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Protects internal endpoints that are called by other services (not by end users)
 * with a shared secret header instead of a user JWT.
 */
public class InternalKeyFilter extends OncePerRequestFilter {

    public static final String HEADER_NAME = "X-Internal-Key";

    private final String expectedKey;

    public InternalKeyFilter(String expectedKey) {
        this.expectedKey = expectedKey;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String uri = request.getRequestURI();
        if (uri != null && uri.contains("/internal/")) {
            String provided = request.getHeader(HEADER_NAME);
            if (provided == null || !provided.equals(expectedKey)) {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType("application/json");
                response.getWriter().write(
                        "{\"message\":\"Unauthorized: missing or invalid internal service key\"}");
                return;
            }
        }
        filterChain.doFilter(request, response);
    }
}
