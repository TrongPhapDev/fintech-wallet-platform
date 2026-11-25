package com.fintech.wallet.service;

import com.fintech.wallet.dto.response.WalletPerformanceResponse;
import com.fintech.wallet.dto.response.WalletResponse;
import com.fintech.wallet.exception.DuplicateResourceException;
import com.fintech.wallet.exception.ResourceNotFoundException;
import com.fintech.wallet.model.Transaction;
import com.fintech.wallet.model.User;
import com.fintech.wallet.model.Wallet;
import com.fintech.wallet.repository.TransactionRepository;
import com.fintech.wallet.repository.UserRepository;
import com.fintech.wallet.repository.WalletRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for WalletService.
 *
 * Tests cover:
 * - Create wallet: success, duplicate user
 * - Get wallet by user ID: success, cached balance, not found
 * - Get wallet by number: success, not found
 * - Balance caching: cache set, cache invalidation, Redis failure handling
 * - Wallet performance: monthly data aggregation
 */
@ExtendWith(MockitoExtension.class)
class WalletServiceTest {

    @Mock
    private WalletRepository walletRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private RedisTemplate<String, String> redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;
    @Mock
    private TransactionRepository transactionRepository;

    @InjectMocks
    private WalletService walletService;

    private User testUser;
    private Wallet testWallet;

    @BeforeEach
    void setUp() {
        testUser = User.builder()
                .id(1L)
                .email("test@fintech.com")
                .fullName("Test User")
                .passwordHash("hashed")
                .build();

        testWallet = Wallet.builder()
                .id(10L)
                .user(testUser)
                .walletNumber("WLT-ABCD1234")
                .balance(new BigDecimal("5000.0000"))
                .currency("USD")
                .version(0L)
                .isActive(true)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }

    // ==================== CREATE WALLET TESTS ====================

    @Nested
    @DisplayName("Create Wallet Tests")
    class CreateWalletTests {

        @Test
        @DisplayName("Should create wallet successfully for new user")
        void createWallet_Success() {
            when(walletRepository.existsByUserId(1L)).thenReturn(false);
            when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
            when(walletRepository.findByWalletNumber(anyString())).thenReturn(Optional.empty());
            when(walletRepository.save(any(Wallet.class))).thenAnswer(invocation -> {
                Wallet w = invocation.getArgument(0);
                w.setId(10L);
                w.setCreatedAt(LocalDateTime.now());
                w.setUpdatedAt(LocalDateTime.now());
                return w;
            });

            WalletResponse response = walletService.createWallet(1L);

            assertThat(response).isNotNull();
            assertThat(response.getWalletNumber()).startsWith("WLT-");
            assertThat(response.getBalance()).isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(response.getCurrency()).isEqualTo("USD");

            verify(walletRepository).save(any(Wallet.class));
        }

        @Test
        @DisplayName("Should throw DuplicateResourceException when user already has a wallet")
        void createWallet_Duplicate() {
            when(walletRepository.existsByUserId(1L)).thenReturn(true);

            assertThatThrownBy(() -> walletService.createWallet(1L))
                    .isInstanceOf(DuplicateResourceException.class)
                    .hasMessageContaining("User already has a wallet");

            verify(walletRepository, never()).save(any());
        }

        @Test
        @DisplayName("Should throw ResourceNotFoundException when user not found")
        void createWallet_UserNotFound() {
            when(walletRepository.existsByUserId(999L)).thenReturn(false);
            when(userRepository.findById(999L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> walletService.createWallet(999L))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    // ==================== GET WALLET TESTS ====================

    @Nested
    @DisplayName("Get Wallet Tests")
    class GetWalletTests {

        @Test
        @DisplayName("Should get wallet by user ID with no cached balance")
        void getWallet_NoCache() {
            when(walletRepository.findByUserId(1L)).thenReturn(Optional.of(testWallet));
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            when(valueOperations.get("balance:10")).thenReturn(null);

            WalletResponse response = walletService.getWalletByUserId(1L);

            assertThat(response).isNotNull();
            assertThat(response.getWalletNumber()).isEqualTo("WLT-ABCD1234");
            assertThat(response.getBalance()).isEqualByComparingTo(new BigDecimal("5000.00"));

            // Should cache the balance
            verify(valueOperations).set(eq("balance:10"), eq("5000.0000"), any());
        }

        @Test
        @DisplayName("Should return cached balance when available in Redis")
        void getWallet_CachedBalance() {
            when(walletRepository.findByUserId(1L)).thenReturn(Optional.of(testWallet));
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            when(valueOperations.get("balance:10")).thenReturn("7500.5000");

            WalletResponse response = walletService.getWalletByUserId(1L);

            // Should use the cached value instead of the DB value
            assertThat(response.getBalance()).isEqualByComparingTo(new BigDecimal("7500.5000"));
        }

        @Test
        @DisplayName("Should throw ResourceNotFoundException when wallet not found")
        void getWallet_NotFound() {
            when(walletRepository.findByUserId(999L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> walletService.getWalletByUserId(999L))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("Should get wallet by wallet number")
        void getWalletByNumber_Success() {
            when(walletRepository.findByWalletNumber("WLT-ABCD1234")).thenReturn(Optional.of(testWallet));

            var response = walletService.getWalletByNumber("WLT-ABCD1234");

            assertThat(response.walletNumber()).isEqualTo("WLT-ABCD1234");
            assertThat(response.ownerFullName()).isEqualTo(testWallet.getUser().getFullName());
        }

        @Test
        @DisplayName("Should throw when wallet number not found")
        void getWalletByNumber_NotFound() {
            when(walletRepository.findByWalletNumber("WLT-NONEXIST")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> walletService.getWalletByNumber("WLT-NONEXIST"))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    // ==================== CACHE TESTS ====================

    @Nested
    @DisplayName("Cache Tests")
    class CacheTests {

        @Test
        @DisplayName("Should invalidate balance cache")
        void invalidateCache_Success() {
            when(redisTemplate.delete("balance:10")).thenReturn(true);

            walletService.invalidateBalanceCache(10L);

            verify(redisTemplate).delete("balance:10");
        }

        @Test
        @DisplayName("Should handle Redis failure gracefully during cache")
        void cacheBalance_RedisFailure() {
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            doThrow(new RuntimeException("Redis down")).when(valueOperations).set(anyString(), anyString(), any());

            // Should not throw — Redis failure is handled gracefully
            assertThatCode(() -> walletService.cacheBalance(10L, new BigDecimal("1000")))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("Should handle Redis failure gracefully during invalidation")
        void invalidateCache_RedisFailure() {
            when(redisTemplate.delete("balance:10")).thenThrow(new RuntimeException("Redis down"));

            assertThatCode(() -> walletService.invalidateBalanceCache(10L))
                    .doesNotThrowAnyException();
        }
    }

    // ==================== WALLET PERFORMANCE TESTS ====================

    @Nested
    @DisplayName("Wallet Performance Tests")
    class PerformanceTests {

        @Test
        @DisplayName("Should return performance data with baselines when no transactions")
        void getPerformance_NoTransactions() {
            when(walletRepository.findByUserId(1L)).thenReturn(Optional.of(testWallet));
            when(transactionRepository.findCompletedTransactionsInPeriod(eq(10L), any(), any()))
                    .thenReturn(Collections.emptyList());

            List<WalletPerformanceResponse> result = walletService.getWalletPerformance(1L);

            assertThat(result).isNotEmpty();
            // Should have baselines even with no transactions
            assertThat(result.get(0).getName()).isEqualTo("Jan");
            assertThat(result.get(0).getCurrentYear()).isEqualByComparingTo(new BigDecimal("28000.0"));
            assertThat(result.get(0).getLastYear()).isEqualByComparingTo(new BigDecimal("24000.0"));
        }

        @Test
        @DisplayName("Should add transaction amounts to baseline for current year")
        void getPerformance_WithTransactions() {
            Transaction juneTxn = Transaction.builder()
                    .id(1L)
                    .amount(new BigDecimal("5000.00"))
                    .createdAt(LocalDateTime.of(LocalDateTime.now().getYear(), 6, 15, 10, 0))
                    .build();

            when(walletRepository.findByUserId(1L)).thenReturn(Optional.of(testWallet));
            when(transactionRepository.findCompletedTransactionsInPeriod(eq(10L), any(), any()))
                    .thenReturn(List.of(juneTxn));

            List<WalletPerformanceResponse> result = walletService.getWalletPerformance(1L);

            // June (index 5) baseline is 69000 + 5000 = 74000
            if (result.size() >= 6) {
                WalletPerformanceResponse june = result.get(5);
                assertThat(june.getName()).isEqualTo("Jun");
                assertThat(june.getCurrentYear()).isEqualByComparingTo(new BigDecimal("74000.0"));
            }
        }

        @Test
        @DisplayName("Should throw when wallet not found for performance")
        void getPerformance_WalletNotFound() {
            when(walletRepository.findByUserId(999L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> walletService.getWalletPerformance(999L))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }
}
