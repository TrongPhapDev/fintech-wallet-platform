package com.fintech.wallet.controller;

import com.fintech.wallet.model.SavingsPocket;
import com.fintech.wallet.model.User;
import com.fintech.wallet.repository.UserRepository;
import com.fintech.wallet.service.SavingsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/savings")
@RequiredArgsConstructor
@Tag(name = "Savings Pocket", description = "Deposit and withdraw money in savings pocket with compounding APY")
public class SavingsController {

    private final SavingsService savingsService;
    private final UserRepository userRepository;

    public record SavingsAmount(@NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal amount) {}

    @GetMapping("/me")
    @Operation(summary = "Get user savings pocket details")
    public ResponseEntity<SavingsPocket> getSavings(Authentication authentication) {
        Long userId = getUserIdFromAuth(authentication);
        SavingsPocket pocket = savingsService.getSavingsPocket(userId);
        return ResponseEntity.ok(pocket);
    }

    @PostMapping("/deposit")
    @Operation(summary = "Move money from main wallet to savings pocket")
    public ResponseEntity<SavingsPocket> deposit(
            Authentication authentication,
            @Valid @RequestBody SavingsAmount request
    ) {
        Long userId = getUserIdFromAuth(authentication);
        SavingsPocket pocket = savingsService.depositToSavings(userId, request.amount());
        return ResponseEntity.ok(pocket);
    }

    @PostMapping("/withdraw")
    @Operation(summary = "Move money from savings pocket to main wallet")
    public ResponseEntity<SavingsPocket> withdraw(
            Authentication authentication,
            @Valid @RequestBody SavingsAmount request
    ) {
        Long userId = getUserIdFromAuth(authentication);
        SavingsPocket pocket = savingsService.withdrawFromSavings(userId, request.amount());
        return ResponseEntity.ok(pocket);
    }

    private Long getUserIdFromAuth(Authentication authentication) {
        String email = authentication.getName();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED));
        return user.getId();
    }
}
