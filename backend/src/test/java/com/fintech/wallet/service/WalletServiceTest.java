package com.fintech.wallet.service;

import com.fintech.wallet.dto.response.WalletPerformanceResponse;
import com.fintech.wallet.dto.response.WalletResponse;
import com.fintech.wallet.exception.DuplicateResourceException;
import com.fintech.wallet.exception.ResourceNotFoundException;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WalletServiceTest {

    @Mock
    private WalletRepository walletRepository;
    @Mock
    private UserRepository userRepository;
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
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
    }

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
                w.setCreatedAt(Instant.now());
                w.setUpdatedAt(Instant.now());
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

    @Nested
    @DisplayName("Get Wallet Tests")
    class GetWalletTests {

        @Test
        @DisplayName("Should return authoritative DB balance for user wallet")
        void getWallet_Success() {
            when(walletRepository.findByUserId(1L)).thenReturn(Optional.of(testWallet));

            WalletResponse response = walletService.getWalletByUserId(1L);

            assertThat(response).isNotNull();
            assertThat(response.getWalletNumber()).isEqualTo("WLT-ABCD1234");
            assertThat(response.getBalance()).isEqualByComparingTo(new BigDecimal("5000.0000"));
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

    @Nested
    @DisplayName("Wallet Performance Tests")
    class PerformanceTests {

        @Test
        @DisplayName("Should return zero totals when no transactions")
        void getPerformance_NoTransactions() {
            when(walletRepository.findByUserId(1L)).thenReturn(Optional.of(testWallet));
            when(transactionRepository.sumCompletedAmountByMonth(eq(10L), any(), any()))
                    .thenReturn(Collections.emptyList());

            List<WalletPerformanceResponse> result = walletService.getWalletPerformance(1L);

            assertThat(result).isNotEmpty();
            assertThat(result.get(0).getName()).isEqualTo("Jan");
            assertThat(result.get(0).getCurrentYear()).isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(result.get(0).getLastYear()).isEqualByComparingTo(BigDecimal.ZERO);
        }

        @Test
        @DisplayName("Should aggregate monthly transaction amounts for current and previous year")
        void getPerformance_WithTransactions() {
            TransactionRepository.MonthlyTotalProjection janCurrent = new TransactionRepository.MonthlyTotalProjection() {
                @Override public Integer getMonthNum() { return 1; }
                @Override public BigDecimal getTotalAmount() { return new BigDecimal("5000.00"); }
            };
            TransactionRepository.MonthlyTotalProjection janLast = new TransactionRepository.MonthlyTotalProjection() {
                @Override public Integer getMonthNum() { return 1; }
                @Override public BigDecimal getTotalAmount() { return new BigDecimal("1200.00"); }
            };

            when(walletRepository.findByUserId(1L)).thenReturn(Optional.of(testWallet));
            when(transactionRepository.sumCompletedAmountByMonth(eq(10L), any(), any()))
                    .thenReturn(List.of(janCurrent))
                    .thenReturn(List.of(janLast));

            List<WalletPerformanceResponse> result = walletService.getWalletPerformance(1L);

            WalletPerformanceResponse jan = result.get(0);
            assertThat(jan.getName()).isEqualTo("Jan");
            assertThat(jan.getCurrentYear()).isEqualByComparingTo(new BigDecimal("5000.00"));
            assertThat(jan.getLastYear()).isEqualByComparingTo(new BigDecimal("1200.00"));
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
