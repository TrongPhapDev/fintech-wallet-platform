package com.fintech.wallet.controller;

import com.fintech.wallet.dto.request.*;
import com.fintech.wallet.dto.response.AuthResponse;
import com.fintech.wallet.dto.response.UserResponse;
import com.fintech.wallet.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "User registration, login, and token management")
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    @Operation(summary = "Register a new user")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        AuthResponse response = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/login")
    @Operation(summary = "Login with email and password")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        AuthResponse response = authService.login(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/refresh")
    @Operation(summary = "Refresh access token using refresh token")
    public ResponseEntity<AuthResponse> refreshToken(@Valid @RequestBody RefreshTokenRequest request) {
        AuthResponse response = authService.refreshToken(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/logout")
    @Operation(summary = "Logout and revoke all refresh tokens")
    public ResponseEntity<Map<String, String>> logout(
            @RequestHeader(value = "Authorization", required = false) String bearerToken,
            Authentication authentication
    ) {
        String token = null;
        if (bearerToken != null && bearerToken.startsWith("Bearer ")) {
            token = bearerToken.substring(7);
        }
        authService.logout(authentication.getName(), token);
        return ResponseEntity.ok(Map.of("message", "Logged out successfully"));
    }

    @PostMapping("/change-password")
    @Operation(summary = "Change password for currently authenticated user")
    public ResponseEntity<Map<String, String>> changePassword(
            Authentication authentication,
            @Valid @RequestBody ChangePasswordRequest request
    ) {
        authService.changePassword(authentication.getName(), request);
        return ResponseEntity.ok(Map.of("message", "Password changed successfully"));
    }

    @GetMapping("/me")
    public UserResponse profile(Authentication authentication) {
        return authService.getProfile(authentication.getName());
    }

    @PostMapping("/set-transaction-pin")
    @Operation(summary = "Set initial transaction PIN for currently authenticated user")
    public ResponseEntity<UserResponse> setTransactionPin(
            Authentication authentication,
            @Valid @RequestBody SetTransactionPinRequest request
    ) {
        UserResponse response = authService.setTransactionPin(authentication.getName(), request.getPin());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/change-transaction-pin")
    @Operation(summary = "Change transaction PIN for currently authenticated user")
    public ResponseEntity<UserResponse> changeTransactionPin(
            Authentication authentication,
            @Valid @RequestBody ChangeTransactionPinRequest request
    ) {
        UserResponse response = authService.changeTransactionPin(
                authentication.getName(),
                request.getOldPin(),
                request.getNewPin()
        );
        return ResponseEntity.ok(response);
    }
}
