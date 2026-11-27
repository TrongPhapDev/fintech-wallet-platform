package com.fintech.wallet.service;

import com.fintech.wallet.dto.request.ChangePasswordRequest;
import com.fintech.wallet.dto.request.LoginRequest;
import com.fintech.wallet.dto.request.RefreshTokenRequest;
import com.fintech.wallet.dto.request.RegisterRequest;
import com.fintech.wallet.dto.response.AuthResponse;
import com.fintech.wallet.dto.response.UserResponse;
import com.fintech.wallet.exception.BadRequestException;
import com.fintech.wallet.exception.DuplicateResourceException;
import com.fintech.wallet.exception.ResourceNotFoundException;
import com.fintech.wallet.model.RefreshToken;
import com.fintech.wallet.model.User;
import com.fintech.wallet.repository.RefreshTokenRepository;
import com.fintech.wallet.repository.UserRepository;
import com.fintech.wallet.security.JwtTokenProvider;
import com.fintech.wallet.security.TokenBlacklist;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider jwtTokenProvider;
    private final TokenBlacklist tokenBlacklist;

    @Value("${jwt.refresh-token-expiration}")
    private long refreshTokenExpiration;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail = request.getEmail().toLowerCase().trim();

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateResourceException("Email already registered: " + normalizedEmail);
        }

        User user = User.builder()
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .fullName(request.getFullName().trim())
                .phone(request.getPhone())
                .build();

        user = userRepository.save(user);
        log.info("User registered successfully: {}", user.getEmail());

        String accessToken = jwtTokenProvider.generateAccessToken(user.getEmail());
        RefreshToken refreshToken = createRefreshToken(user);

        return AuthResponse.of(accessToken, refreshToken.getToken(), UserResponse.fromEntity(user));
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        try {

            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            request.getEmail().toLowerCase().trim(),
                            request.getPassword()
                    )
            );

            User user = userRepository.findByEmail(request.getEmail().toLowerCase().trim())
                    .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));

            if (!user.getIsActive()) {
                throw new BadRequestException("Account is deactivated");
            }

            refreshTokenRepository.revokeAllByUser(user);

            String accessToken = jwtTokenProvider.generateAccessToken(authentication);
            RefreshToken refreshToken = createRefreshToken(user);

            log.info("User logged in: {}", user.getEmail());
            return AuthResponse.of(accessToken, refreshToken.getToken(), UserResponse.fromEntity(user));

        } catch (BadCredentialsException ex) {
            log.warn("Login failed for email: {}", request.getEmail());
            throw ex;
        }
    }

    @Transactional
    public AuthResponse refreshToken(RefreshTokenRequest request) {
        RefreshToken refreshToken = refreshTokenRepository.findByToken(request.getRefreshToken())
                .orElseThrow(() -> new BadRequestException("Invalid refresh token"));

        if (!refreshToken.isValid()) {
            throw new BadRequestException("Refresh token is expired or revoked");
        }

        User user = refreshToken.getUser();
        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw new BadCredentialsException("Account is deactivated");
        }

        refreshToken.setRevoked(true);
        refreshTokenRepository.save(refreshToken);

        String accessToken = jwtTokenProvider.generateAccessToken(user.getEmail());
        RefreshToken newRefreshToken = createRefreshToken(user);

        log.info("Token refreshed for user: {}", user.getEmail());
        return AuthResponse.of(accessToken, newRefreshToken.getToken(), UserResponse.fromEntity(user));
    }

    @Transactional(readOnly = true)
    public UserResponse getProfile(String email) {
        return userRepository.findByEmail(email).map(UserResponse::fromEntity)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));
    }

    @Transactional
    public void logout(String email, String accessToken) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        refreshTokenRepository.revokeAllByUser(user);

        if (accessToken != null) {
            tokenBlacklist.blacklist(accessToken);
        }

        log.info("User logged out and token blacklisted: {}", email);
    }

    @Transactional
    public void changePassword(String email, ChangePasswordRequest request) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        if (!passwordEncoder.matches(request.getOldPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Incorrect current password");
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        log.info("Password changed successfully for user: {}", email);
    }

    @Transactional
    public UserResponse setTransactionPin(String email, String pin) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        if (user.getTransactionPinHash() != null) {
            throw new BadRequestException("Transaction PIN is already set. Use change-pin to update it.");
        }

        user.setTransactionPinHash(passwordEncoder.encode(pin));
        user = userRepository.save(user);
        log.info("Transaction PIN set successfully for user: {}", email);
        return UserResponse.fromEntity(user);
    }

    @Transactional
    public UserResponse changeTransactionPin(String email, String oldPin, String newPin) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        if (user.getTransactionPinHash() == null) {
            throw new BadRequestException("Transaction PIN is not set yet.");
        }

        if (!passwordEncoder.matches(oldPin, user.getTransactionPinHash())) {
            throw new BadRequestException("Incorrect old transaction PIN");
        }

        user.setTransactionPinHash(passwordEncoder.encode(newPin));
        user = userRepository.save(user);
        log.info("Transaction PIN changed successfully for user: {}", email);
        return UserResponse.fromEntity(user);
    }

    private RefreshToken createRefreshToken(User user) {
        RefreshToken refreshToken = RefreshToken.builder()
                .user(user)
                .token(UUID.randomUUID().toString())
                .expiryDate(Instant.now().plusMillis(refreshTokenExpiration))
                .build();

        return refreshTokenRepository.save(refreshToken);
    }

    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void purgeExpiredRefreshTokens() {
        Instant cutoff = Instant.now().minus(7, ChronoUnit.DAYS);
        int deleted;
        int totalDeleted = 0;
        do {
            deleted = refreshTokenRepository.deleteExpiredOrRevokedBatch(cutoff, 1000);
            totalDeleted += deleted;
        } while (deleted == 1000);
        if (totalDeleted > 0) {
            log.info("Purged {} expired/revoked refresh tokens", totalDeleted);
        }
    }
}
