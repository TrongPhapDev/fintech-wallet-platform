package com.fintech.wallet.config;

import com.fintech.wallet.enums.UserRole;
import com.fintech.wallet.model.User;
import com.fintech.wallet.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.demo.enabled:false}")
    private boolean demoEnabled;

    @Value("${app.admin.email:}")
    private String adminEmail;

    @Value("${app.admin.password:}")
    private String adminPassword;

    @Override
    public void run(String... args) {
        String email = adminEmail.trim().toLowerCase(java.util.Locale.ROOT);
        String password = adminPassword;
        if (email.isEmpty() && password.isEmpty() && demoEnabled) {
            email = "admin@fintech.com";
            password = "admin123";
        }
        if (email.isEmpty() && password.isEmpty()) return;
        if (email.isEmpty() || password.isBlank() || (!demoEnabled && password.length() < 12)) {
            throw new IllegalStateException("Configure APP_ADMIN_EMAIL and APP_ADMIN_PASSWORD (at least 12 characters outside demo).");
        }

        var existing = userRepository.findByEmail(email);
        if (existing.isPresent()) {
            if (existing.get().getRole() != UserRole.ADMIN) {
                throw new IllegalStateException("The configured admin email belongs to a customer account.");
            }
            return;
        }

        userRepository.save(User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(password))
                .fullName("System Admin")
                .role(UserRole.ADMIN)
                .build());
        log.info("Admin account initialized");
    }
}
