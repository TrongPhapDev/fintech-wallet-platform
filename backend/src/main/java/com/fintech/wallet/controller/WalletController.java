package com.fintech.wallet.controller;

import com.fintech.wallet.dto.response.WalletResponse;
import com.fintech.wallet.dto.response.WalletRecipientResponse;
import com.fintech.wallet.dto.response.WalletPerformanceResponse;
import java.util.List;
import com.fintech.wallet.model.User;
import com.fintech.wallet.repository.UserRepository;
import com.fintech.wallet.service.WalletService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/wallets")
@RequiredArgsConstructor
@Tag(name = "Wallet", description = "Wallet creation and balance management")
public class WalletController {

    private final WalletService walletService;
    private final UserRepository userRepository;

    @PostMapping
    @Operation(summary = "Create a wallet for the authenticated user")
    public ResponseEntity<WalletResponse> createWallet(Authentication authentication) {
        Long userId = getUserIdFromAuth(authentication);
        WalletResponse response = walletService.createWallet(userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/me")
    @Operation(summary = "Get the authenticated user's wallet and balance")
    public ResponseEntity<WalletResponse> getMyWallet(Authentication authentication) {
        Long userId = getUserIdFromAuth(authentication);
        WalletResponse response = walletService.getWalletByUserId(userId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{walletNumber}")
    @Operation(summary = "Look up a recipient's name by wallet number")
    public ResponseEntity<WalletRecipientResponse> getWalletByNumber(@PathVariable String walletNumber) {
        return ResponseEntity.ok(walletService.getWalletByNumber(walletNumber));
    }

    @GetMapping("/me/performance")
    @Operation(summary = "Get monthly wallet performance data")
    public ResponseEntity<List<WalletPerformanceResponse>> getWalletPerformance(Authentication authentication) {
        Long userId = getUserIdFromAuth(authentication);
        List<WalletPerformanceResponse> response = walletService.getWalletPerformance(userId);
        return ResponseEntity.ok(response);
    }

    private Long getUserIdFromAuth(Authentication authentication) {
        String email = authentication.getName();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));
        return user.getId();
    }
}
