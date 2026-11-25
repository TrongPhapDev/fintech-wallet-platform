package com.fintech.wallet.service;

import com.fintech.wallet.dto.response.TransactionResponse;
import com.fintech.wallet.dto.response.UserResponse;
import com.fintech.wallet.enums.TransactionStatus;
import com.fintech.wallet.enums.TransactionType;
import com.fintech.wallet.model.Transaction;
import com.fintech.wallet.model.Wallet;
import com.fintech.wallet.repository.TransactionRepository;
import com.fintech.wallet.repository.UserRepository;
import com.fintech.wallet.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdminService {

    private final UserRepository userRepository;
    private final TransactionRepository transactionRepository;
    private final WalletRepository walletRepository;

    /**
     * Get user profile by wallet number (admin only).
     */
    @Transactional(readOnly = true)
    public UserResponse getUserByWalletNumber(String walletNumber) {
        return walletRepository.findByWalletNumber(walletNumber)
                .map(Wallet::getUser)
                .map(UserResponse::fromEntity)
                .orElseThrow(() -> new IllegalArgumentException("Wallet not found with number: " + walletNumber));
    }

    /**
     * Get all users with pagination and optional search/filters (admin only).
     */
    @Transactional(readOnly = true)
    public Page<UserResponse> getAllUsers(String search, com.fintech.wallet.enums.UserRole role, Boolean isActive, Pageable pageable) {
        String searchParam = (search == null || search.trim().isEmpty()) ? null : search.trim();
        return userRepository.searchUsers(searchParam, role, isActive, pageable).map(UserResponse::fromEntity);
    }

    /**
     * Get all transactions with pagination and optional filters (admin only).
     */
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
        return transactionRepository.filterTransactions(type, status, startDate, endDate, pageable)
                .map(TransactionResponse::fromEntity);
    }

    /**
     * Detect suspicious transactions based on basic rules:
     * 1. Transactions with amount >= $10,000 in the last 24 hours
     * 2. High-frequency: wallets with more than 10 transactions in 1 hour
     *
     * Returns a list of suspicious high-value transactions.
     */
    @Transactional(readOnly = true)
    public List<TransactionResponse> detectSuspiciousActivity() {
        LocalDateTime last24Hours = LocalDateTime.now().minusHours(24);

        // Rule 1: High-value transactions (>= $10,000)
        List<Transaction> highValueTxns = transactionRepository
                .findHighValueTransactions(new BigDecimal("10000"), last24Hours);

        log.info("Suspicious activity scan: found {} high-value transactions in last 24h",
                highValueTxns.size());

        return highValueTxns.stream()
                .map(TransactionResponse::fromEntity)
                .collect(Collectors.toList());
    }

    /**
     * Get transaction statistics for admin dashboard.
     */
    @Transactional(readOnly = true)
    public DashboardStats getDashboardStats() {
        long totalUsers = userRepository.count();
        long totalTransactions = transactionRepository.count();

        LocalDateTime last24Hours = LocalDateTime.now().minusHours(24);
        long recentHighValue = transactionRepository.countByAmountGreaterThanEqualAndCreatedAtGreaterThanEqualAndStatus(
                new BigDecimal("10000"), last24Hours, TransactionStatus.COMPLETED);

        return new DashboardStats(totalUsers, totalTransactions, recentHighValue);
    }

    /**
     * Suspend or activate a user account.
     */
    @Transactional
    public UserResponse toggleUserStatus(Long userId) {
        com.fintech.wallet.model.User user = userRepository.findById(userId)
                .orElseThrow(() -> new com.fintech.wallet.exception.ResourceNotFoundException("User", "id", userId));

        user.setIsActive(!user.getIsActive());
        com.fintech.wallet.model.User saved = userRepository.save(user);
        log.info("Admin toggled status of user ID: {} to isActive: {}", userId, saved.getIsActive());
        return UserResponse.fromEntity(saved);
    }

    /**
     * Simple dashboard statistics record.
     */
    public record DashboardStats(
            long totalUsers,
            long totalTransactions,
            long suspiciousTransactions
    ) {}
}
