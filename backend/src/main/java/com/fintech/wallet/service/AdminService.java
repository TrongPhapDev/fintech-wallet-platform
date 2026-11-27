package com.fintech.wallet.service;

import com.fintech.wallet.dto.response.TransactionResponse;
import com.fintech.wallet.dto.response.UserResponse;
import com.fintech.wallet.enums.TransactionStatus;
import com.fintech.wallet.enums.TransactionType;
import com.fintech.wallet.model.Transaction;
import com.fintech.wallet.model.Wallet;
import com.fintech.wallet.repository.RefreshTokenRepository;
import com.fintech.wallet.repository.TransactionRepository;
import com.fintech.wallet.repository.UserRepository;
import com.fintech.wallet.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdminService {

    private static final int MAX_SUSPICIOUS_RESULTS = 100;

    private final UserRepository userRepository;
    private final TransactionRepository transactionRepository;
    private final WalletRepository walletRepository;

    @Autowired(required = false)
    private RefreshTokenRepository refreshTokenRepository;

    @Transactional(readOnly = true)
    public UserResponse getUserByWalletNumber(String walletNumber) {
        return walletRepository.findByWalletNumber(walletNumber)
                .map(Wallet::getUser)
                .map(UserResponse::fromEntity)
                .orElseThrow(() -> new IllegalArgumentException("Wallet not found with number: " + walletNumber));
    }

    @Transactional(readOnly = true)
    public Page<UserResponse> getAllUsers(String search, com.fintech.wallet.enums.UserRole role, Boolean isActive, Pageable pageable) {
        String searchParam = (search == null || search.trim().isEmpty()) ? null : search.trim();
        return userRepository.searchUsers(searchParam, role, isActive, pageable).map(UserResponse::fromEntity);
    }

    @Transactional(readOnly = true)
    public Page<TransactionResponse> getAllTransactions(
            TransactionType type,
            TransactionStatus status,
            LocalDateTime startDate,
            LocalDateTime endDate,
            Pageable pageable
    ) {
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw new com.fintech.wallet.exception.BadRequestException("The start date must be before or on the end date.");
        }
        Instant startInstant = startDate == null ? null : startDate.toInstant(ZoneOffset.UTC);
        Instant endInstant = endDate == null ? null : endDate.toInstant(ZoneOffset.UTC);
        return transactionRepository.filterTransactions(type, status, startInstant, endInstant, pageable)
                .map(TransactionResponse::fromEntity);
    }

    @Transactional(readOnly = true)
    public List<TransactionResponse> detectSuspiciousActivity() {
        Instant last24Hours = Instant.now().minus(24, ChronoUnit.HOURS);

        Page<Transaction> highValueTxns = transactionRepository
                .findHighValueTransactions(new BigDecimal("10000"), last24Hours, PageRequest.of(0, MAX_SUSPICIOUS_RESULTS));

        log.info("Suspicious activity scan: found {} high-value transactions in last 24h",
                highValueTxns.getNumberOfElements());

        return highValueTxns.getContent().stream()
                .map(TransactionResponse::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public DashboardStats getDashboardStats() {
        long totalUsers = userRepository.count();
        long totalTransactions = transactionRepository.count();

        Instant last24Hours = Instant.now().minus(24, ChronoUnit.HOURS);
        long recentHighValue = transactionRepository.countByAmountGreaterThanEqualAndCreatedAtGreaterThanEqualAndStatus(
                new BigDecimal("10000"), last24Hours, TransactionStatus.COMPLETED);

        return new DashboardStats(totalUsers, totalTransactions, recentHighValue);
    }

    @Transactional
    public UserResponse toggleUserStatus(Long userId) {
        com.fintech.wallet.model.User user = userRepository.findById(userId)
                .orElseThrow(() -> new com.fintech.wallet.exception.ResourceNotFoundException("User", "id", userId));

        user.setIsActive(!user.getIsActive());
        com.fintech.wallet.model.User saved = userRepository.save(user);
        if (!Boolean.TRUE.equals(saved.getIsActive()) && refreshTokenRepository != null) {
            refreshTokenRepository.revokeAllByUser(saved);
        }
        log.info("Admin toggled status of user ID: {} to isActive: {}", userId, saved.getIsActive());
        return UserResponse.fromEntity(saved);
    }

    public record DashboardStats(
            long totalUsers,
            long totalTransactions,
            long suspiciousTransactions
    ) {}
}
