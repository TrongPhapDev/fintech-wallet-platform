package com.fintech.wallet.service;

import com.fintech.wallet.dto.response.TransactionResponse;
import com.fintech.wallet.dto.response.UserResponse;
import com.fintech.wallet.enums.TransactionStatus;
import com.fintech.wallet.enums.TransactionType;
import com.fintech.wallet.enums.UserRole;
import com.fintech.wallet.model.Transaction;
import com.fintech.wallet.model.User;
import com.fintech.wallet.model.Wallet;
import com.fintech.wallet.repository.TransactionRepository;
import com.fintech.wallet.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for AdminService.
 *
 * Tests cover:
 * - getAllUsers: pagination
 * - getAllTransactions: with and without filters
 * - detectSuspiciousActivity: high-value transaction detection
 * - getDashboardStats: total counts and suspicious activity count
 */
@ExtendWith(MockitoExtension.class)
class AdminServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private TransactionRepository transactionRepository;

    @InjectMocks
    private AdminService adminService;

    private User adminUser;
    private User normalUser;

    @BeforeEach
    void setUp() {
        adminUser = User.builder()
                .id(1L).email("admin@fintech.com").fullName("Admin")
                .passwordHash("h").role(UserRole.ADMIN).isActive(true)
                .createdAt(LocalDateTime.now()).updatedAt(LocalDateTime.now())
                .build();

        normalUser = User.builder()
                .id(2L).email("user@fintech.com").fullName("Normal User")
                .passwordHash("h").role(UserRole.USER).isActive(true)
                .createdAt(LocalDateTime.now()).updatedAt(LocalDateTime.now())
                .build();
    }

    // ==================== GET ALL USERS TESTS ====================

    @Nested
    @DisplayName("Get All Users Tests")
    class GetAllUsersTests {

        @Test
        @DisplayName("Should return paginated users")
        void getAllUsers_ReturnsPaginatedUsers() {
            Pageable pageable = PageRequest.of(0, 20);
            Page<User> userPage = new PageImpl<>(List.of(adminUser, normalUser), pageable, 2);

            when(userRepository.searchUsers(any(), any(), any(), eq(pageable))).thenReturn(userPage);

            Page<UserResponse> result = adminService.getAllUsers(null, null, null, pageable);

            assertThat(result.getTotalElements()).isEqualTo(2);
            assertThat(result.getContent()).hasSize(2);
            assertThat(result.getContent().get(0).getEmail()).isEqualTo("admin@fintech.com");
            assertThat(result.getContent().get(1).getEmail()).isEqualTo("user@fintech.com");
        }

        @Test
        @DisplayName("Should return empty page when no users")
        void getAllUsers_EmptyPage() {
            Pageable pageable = PageRequest.of(0, 20);
            Page<User> emptyPage = new PageImpl<>(Collections.emptyList(), pageable, 0);

            when(userRepository.searchUsers(any(), any(), any(), eq(pageable))).thenReturn(emptyPage);

            Page<UserResponse> result = adminService.getAllUsers(null, null, null, pageable);

            assertThat(result.getTotalElements()).isZero();
            assertThat(result.getContent()).isEmpty();
        }
    }

    // ==================== GET ALL TRANSACTIONS TESTS ====================

    @Nested
    @DisplayName("Get All Transactions Tests")
    class GetAllTransactionsTests {

        @Test
        @DisplayName("Should return filtered transactions")
        void getAllTransactions_WithFilters() {
            Pageable pageable = PageRequest.of(0, 20);
            Wallet wallet = Wallet.builder()
                    .id(10L).user(normalUser).walletNumber("WLT-TEST")
                    .balance(BigDecimal.ZERO).currency("USD").version(0L)
                    .build();
            Transaction txn = Transaction.builder()
                    .id(1L).transactionRef("TXN-1").idempotencyKey("key-1")
                    .sourceWallet(wallet).type(TransactionType.DEPOSIT)
                    .status(TransactionStatus.COMPLETED)
                    .amount(new BigDecimal("1000.00")).currency("USD")
                    .createdAt(LocalDateTime.now())
                    .build();
            Page<Transaction> txnPage = new PageImpl<>(List.of(txn), pageable, 1);

            when(transactionRepository.filterTransactions(
                    eq(TransactionType.DEPOSIT), eq(TransactionStatus.COMPLETED),
                    any(), any(), eq(pageable)
            )).thenReturn(txnPage);

            Page<TransactionResponse> result = adminService.getAllTransactions(
                    TransactionType.DEPOSIT, TransactionStatus.COMPLETED,
                    null, null, pageable
            );

            assertThat(result.getTotalElements()).isEqualTo(1);
            assertThat(result.getContent().get(0).getType()).isEqualTo(TransactionType.DEPOSIT);
        }

        @Test
        @DisplayName("Should return all transactions without filters")
        void getAllTransactions_NoFilters() {
            Pageable pageable = PageRequest.of(0, 20);
            Page<Transaction> emptyPage = new PageImpl<>(Collections.emptyList(), pageable, 0);

            when(transactionRepository.filterTransactions(null, null, null, null, pageable))
                    .thenReturn(emptyPage);

            Page<TransactionResponse> result = adminService.getAllTransactions(
                    null, null, null, null, pageable
            );

            assertThat(result.getTotalElements()).isZero();
        }
    }

    // ==================== SUSPICIOUS ACTIVITY TESTS ====================

    @Nested
    @DisplayName("Suspicious Activity Detection Tests")
    class SuspiciousActivityTests {

        @Test
        @DisplayName("Should detect high-value transactions >= $10,000")
        void detectSuspicious_HighValueTransactions() {
            Wallet wallet = Wallet.builder()
                    .id(10L).user(normalUser).walletNumber("WLT-SUS")
                    .balance(BigDecimal.ZERO).currency("USD").version(0L)
                    .build();
            Transaction highValueTxn = Transaction.builder()
                    .id(1L).transactionRef("TXN-HIGHVAL").idempotencyKey("key-sus")
                    .sourceWallet(wallet).type(TransactionType.TRANSFER)
                    .status(TransactionStatus.COMPLETED)
                    .amount(new BigDecimal("50000.00")).currency("USD")
                    .createdAt(LocalDateTime.now())
                    .build();

            when(transactionRepository.findHighValueTransactions(any(BigDecimal.class), any(LocalDateTime.class)))
                    .thenReturn(List.of(highValueTxn));

            List<TransactionResponse> result = adminService.detectSuspiciousActivity();

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getAmount()).isEqualByComparingTo(new BigDecimal("50000.00"));
        }

        @Test
        @DisplayName("Should return empty list when no suspicious activity")
        void detectSuspicious_NoSuspicious() {
            when(transactionRepository.findHighValueTransactions(any(), any()))
                    .thenReturn(Collections.emptyList());

            List<TransactionResponse> result = adminService.detectSuspiciousActivity();

            assertThat(result).isEmpty();
        }
    }

    // ==================== DASHBOARD STATS TESTS ====================

    @Nested
    @DisplayName("Dashboard Stats Tests")
    class DashboardStatsTests {

        @Test
        @DisplayName("Should return correct dashboard statistics")
        void getDashboardStats_ReturnsCorrectStats() {
            when(userRepository.count()).thenReturn(100L);
            when(transactionRepository.count()).thenReturn(5000L);
            when(transactionRepository.countByAmountGreaterThanEqualAndCreatedAtGreaterThanEqualAndStatus(any(), any(), any()))
                    .thenReturn(3L);

            AdminService.DashboardStats stats = adminService.getDashboardStats();

            assertThat(stats.totalUsers()).isEqualTo(100);
            assertThat(stats.totalTransactions()).isEqualTo(5000);
            assertThat(stats.suspiciousTransactions()).isEqualTo(3);
        }

        @Test
        @DisplayName("Should return zero stats for empty system")
        void getDashboardStats_EmptySystem() {
            when(userRepository.count()).thenReturn(0L);
            when(transactionRepository.count()).thenReturn(0L);

            AdminService.DashboardStats stats = adminService.getDashboardStats();

            assertThat(stats.totalUsers()).isZero();
            assertThat(stats.totalTransactions()).isZero();
            assertThat(stats.suspiciousTransactions()).isZero();
        }
    }

    // ==================== TOGGLE USER STATUS TESTS ====================

    @Nested
    @DisplayName("Toggle User Status Tests")
    class ToggleUserStatusTests {

        @Test
        @DisplayName("Should toggle active status from true to false")
        void toggleUserStatus_DeactivatesUser() {
            when(userRepository.findById(2L)).thenReturn(java.util.Optional.of(normalUser));
            when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

            UserResponse response = adminService.toggleUserStatus(2L);

            assertThat(response.getIsActive()).isFalse();
            verify(userRepository).save(any(User.class));
        }

        @Test
        @DisplayName("Should toggle active status from false to true")
        void toggleUserStatus_ActivatesUser() {
            normalUser.setIsActive(false);
            when(userRepository.findById(2L)).thenReturn(java.util.Optional.of(normalUser));
            when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

            UserResponse response = adminService.toggleUserStatus(2L);

            assertThat(response.getIsActive()).isTrue();
            verify(userRepository).save(any(User.class));
        }

        @Test
        @DisplayName("Should throw exception when user not found")
        void toggleUserStatus_UserNotFound_ThrowsException() {
            when(userRepository.findById(99L)).thenReturn(java.util.Optional.empty());

            assertThatThrownBy(() -> adminService.toggleUserStatus(99L))
                    .isInstanceOf(com.fintech.wallet.exception.ResourceNotFoundException.class)
                    .hasMessageContaining("User not found");
        }
    }
}
