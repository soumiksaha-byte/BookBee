package com.bookbee.auth.config;

import com.bookbee.auth.model.Role;
import com.bookbee.auth.model.User;
import com.bookbee.auth.model.UserStatus;
import com.bookbee.auth.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Seeds the initial admin account on startup so sellers can be verified.
 * Credentials can be overridden with ADMIN_EMAIL / ADMIN_PASSWORD env vars.
 */
@Configuration
public class DataSeeder {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    @Bean
    CommandLineRunner seedAdmin(UserRepository userRepository,
                                PasswordEncoder passwordEncoder,
                                @Value("${app.admin.email:admin@bookbee.com}") String adminEmail,
                                @Value("${app.admin.password:admin123}") String adminPassword) {
        return args -> {
            if (userRepository.existsByEmail(adminEmail)) {
                return;
            }
            User admin = new User();
            admin.setName("BookBee Admin");
            admin.setEmail(adminEmail);
            admin.setPassword(passwordEncoder.encode(adminPassword));
            admin.setRole(Role.ADMIN);
            admin.setStatus(UserStatus.ACTIVE);
            userRepository.save(admin);
            log.info("Seeded default admin account: {}", adminEmail);
        };
    }
}
