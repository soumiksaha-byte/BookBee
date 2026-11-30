package com.bookbee.auth.config;

import com.bookbee.auth.model.User;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Issues HS256 signed JWTs. Validation is done by every service through
 * Spring Security's OAuth2 resource server using the same shared secret.
 */
@Service
public class TokenService {

    private final ObjectMapper objectMapper;
    private final byte[] keyBytes;
    private final long ttlSeconds;

    public TokenService(ObjectMapper objectMapper,
                        @Value("${app.jwt-secret}") String secret,
                        @Value("${app.jwt-ttl-hours:12}") long ttlHours) {
        this.objectMapper = objectMapper;
        this.keyBytes = Base64.getDecoder().decode(secret.trim());
        if (this.keyBytes.length < 32) {
            throw new IllegalArgumentException("JWT secret must decode to at least 32 bytes for HS256");
        }
        this.ttlSeconds = ttlHours * 3600;
    }

    public String generateToken(User user) {
        long now = System.currentTimeMillis() / 1000;
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", String.valueOf(user.getId()));
        claims.put("email", user.getEmail());
        claims.put("name", user.getName());
        claims.put("role", user.getRole().name());
        claims.put("status", user.getStatus().name());
        claims.put("iat", now);
        claims.put("exp", now + ttlSeconds);

        String header = base64Url("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload;
        try {
            payload = base64Url(objectMapper.writeValueAsBytes(claims));
        } catch (Exception e) {
            throw new IllegalStateException("Unable to encode token claims", e);
        }
        String signature = hmacSha256(header + "." + payload);
        return header + "." + payload + "." + signature;
    }

    private String base64Url(byte[] data) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }

    private String hmacSha256(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(keyBytes, "HmacSHA256"));
            byte[] digest = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return base64Url(digest);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to sign token", e);
        }
    }
}
