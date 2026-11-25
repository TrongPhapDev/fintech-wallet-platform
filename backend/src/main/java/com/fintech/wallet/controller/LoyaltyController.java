package com.fintech.wallet.controller;

import com.fintech.wallet.model.User;
import com.fintech.wallet.repository.UserRepository;
import com.fintech.wallet.service.LoyaltyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/loyalty")
@RequiredArgsConstructor
@Tag(name = "Loyalty Points", description = "View user reward points accumulated from transactions")
public class LoyaltyController {

    private final LoyaltyService loyaltyService;
    private final UserRepository userRepository;

    @GetMapping("/me")
    @Operation(summary = "Get current user's loyalty points balance")
    public ResponseEntity<Map<String, Long>> getMyPoints(Authentication authentication) {
        String email = authentication.getName();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));

        Long points = loyaltyService.getPointsByUserId(user.getId());
        return ResponseEntity.ok(Map.of("points", points));
    }
}
