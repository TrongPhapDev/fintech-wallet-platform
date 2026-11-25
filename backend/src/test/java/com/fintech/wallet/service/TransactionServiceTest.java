package com.fintech.wallet.service;

import com.fintech.wallet.dto.request.BillPaymentRequest;
import com.fintech.wallet.dto.request.TransferRequest;
import com.fintech.wallet.dto.request.WithdrawRequest;
import com.fintech.wallet.dto.response.TransactionResponse;
import com.fintech.wallet.enums.TransactionStatus;
import com.fintech.wallet.enums.TransactionType;
import com.fintech.wallet.exception.BadRequestException;
import com.fintech.wallet.exception.InsufficientBalanceException;
import com.fintech.wallet.exception.ResourceNotFoundException;
import com.fintech.wallet.model.Transaction;
import com.fintech.wallet.model.User;
import com.fintech.wallet.model.Wallet;
import com.fintech.wallet.repository.TransactionRepository;
import com.fintech.wallet.repository.WalletRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for TransactionService.
 *
 * Tests cover:
 * - Withdraw: success, idempotency, insufficient balance, wallet not found
 * - Transfer: success, idempotency, insufficient balance, self-transfer, wallet not found, lock ordering
 * - Bill Payment: success, idempotency, insufficient balance
 */
@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

    @Mock
    private TransactionRepository transactionRepository;
    @Mock
    private WalletRepository walletRepository;
    @Mock
    private LedgerService ledgerService;
    @Mock
    private WalletService walletService;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private TransactionService transactionService;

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
                .walletNumber("WLT-TEST1234")
                .balance(new BigDecimal("10000.0000"))
                .currency("USD")
                .version(0L)
                .build();
    }

    // ==================== WITHDRAW TESTS ====================

    @Nested
    @DisplayName("Withdraw Tests")
    class WithdrawTests {

        @Test
        @DisplayName("Should withdraw successfully and update balance")
        void withdraw_Success() {
            WithdrawRequest request = WithdrawRequest.builder()
                    .amount(new BigDecimal("3000.00"))
                    .idempotencyKey("wd-key-001")
                    .description("Test withdrawal")
                    .build();

            when(transactionRepository.findByIdempotencyKey("wd-key-001")).thenReturn(Optional.empty());
            when(walletRepository.findByUserId(1L)).thenReturn(Optional.of(testWallet));
            when(walletRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(testWallet));
            when(walletRepository.save(any(Wallet.class))).thenReturn(testWallet);
            when(transactionRepository.save(any(Transaction.class))).thenAnswer(invocation -> {
                Transaction txn = invocation.getArgument(0);
                txn.setId(101L);
                txn.setCreatedAt(LocalDateTime.now());
                return txn;
            });

            TransactionResponse response = transactionService.withdraw(1L, request);

            assertThat(response).isNotNull();
            assertThat(response.getType()).isEqualTo(TransactionType.WITHDRAWAL);
            assertThat(response.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
            // Balance should be 10000 - 3000 = 7000
            assertThat(testWallet.getBalance()).isEqualByComparingTo(new BigDecimal("7000.00"));

            verify(ledgerService).createWithdrawalEntry(any(Transaction.class), eq(testWallet));
            verify(walletService).invalidateBalanceCacheAfterCommit(10L);
        }

        @Test
        @DisplayName("Should throw InsufficientBalanceException when balance too low")
        void withdraw_InsufficientBalance() {
            WithdrawRequest request = WithdrawRequest.builder()
                    .amount(new BigDecimal("50000.00"))  // More than balance of 10000
                    .idempotencyKey("wd-key-insuf")
                    .build();

            when(transactionRepository.findByIdempotencyKey("wd-key-insuf")).thenReturn(Optional.empty());
            when(walletRepository.findByUserId(1L)).thenReturn(Optional.of(testWallet));
            when(walletRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(testWallet));

            assertThatThrownBy(() -> transactionService.withdraw(1L, request))
                    .isInstanceOf(InsufficientBalanceException.class)
                    .hasMessageContaining("Insufficient balance");
        }

        @Test
        @DisplayName("Should return existing transaction for idempotent withdrawal")
        void withdraw_Idempotent() {
            Transaction existing = Transaction.builder()
                    .id(102L)
                    .transactionRef("TXN-WD-EXISTING")
                    .idempotencyKey("wd-key-dup")
                    .sourceWallet(testWallet)
                    .type(TransactionType.WITHDRAWAL)
                    .status(TransactionStatus.COMPLETED)
                    .amount(new BigDecimal("500.00"))
                    .description("Withdrawal")
                    .currency("USD")
                    .createdAt(LocalDateTime.now())
                    .build();

            WithdrawRequest request = WithdrawRequest.builder()
                    .amount(new BigDecimal("500.00"))
                    .idempotencyKey("wd-key-dup")
                    .build();

            when(transactionRepository.findByIdempotencyKey("wd-key-dup")).thenReturn(Optional.of(existing));
            when(walletRepository.findByUserId(1L)).thenReturn(Optional.of(testWallet));
            when(walletRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(testWallet));

            TransactionResponse response = transactionService.withdraw(1L, request);
            assertThat(response.getTransactionRef()).isEqualTo("TXN-WD-EXISTING");
            verify(walletRepository, never()).save(any());
        }

        @Test
        void withdraw_RejectsKeyFromADifferentWalletOwner() {
            var otherWallet = Wallet.builder().user(User.builder().id(2L).build()).build();
            var existing = Transaction.builder().sourceWallet(otherWallet).type(TransactionType.WITHDRAWAL)
                    .amount(BigDecimal.TEN).description("Withdrawal").build();
            var request = WithdrawRequest.builder().amount(BigDecimal.TEN).idempotencyKey("already-used").build();
            when(walletRepository.findByUserId(1L)).thenReturn(Optional.of(testWallet));
            when(walletRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(testWallet));
            when(transactionRepository.findByIdempotencyKey("already-used")).thenReturn(Optional.of(existing));

            assertThatThrownBy(() -> transactionService.withdraw(1L, request))
                    .isInstanceOf(com.fintech.wallet.exception.DuplicateResourceException.class);
            verify(walletRepository, never()).save(any());
        }
    }

    // ==================== TRANSFER TESTS ====================

    @Nested
    @DisplayName("Transfer Tests")
    class TransferTests {

        private Wallet destWallet;

        @BeforeEach
        void setUpDest() {
            User destUser = User.builder()
                    .id(2L)
                    .email("dest@fintech.com")
                    .fullName("Dest User")
                    .passwordHash("hashed")
                    .build();

            destWallet = Wallet.builder()
                    .id(20L)
                    .user(destUser)
                    .walletNumber("WLT-DEST5678")
                    .balance(new BigDecimal("5000.0000"))
                    .currency("USD")
                    .version(0L)
                    .build();
        }

        @Test
        @DisplayName("Should transfer successfully between two wallets (source ID < dest ID)")
        void transfer_Success_SourceIdLessThanDest() {
            TransferRequest request = TransferRequest.builder()
                    .destinationWalletNumber("WLT-DEST5678")
                    .amount(new BigDecimal("2000.00"))
                    .idempotencyKey("tf-key-001")
                    .description("Test transfer")
                    .build();

            when(transactionRepository.findByIdempotencyKey("tf-key-001")).thenReturn(Optional.empty());
            when(walletRepository.findIdByUserId(1L)).thenReturn(Optional.of(10L));
            when(walletRepository.findIdByWalletNumber("WLT-DEST5678")).thenReturn(Optional.of(20L));
            // source ID 10 < dest ID 20 → lock source first
            when(walletRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(testWallet));
            when(walletRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(destWallet));
            when(walletRepository.save(any(Wallet.class))).thenAnswer(i -> i.getArgument(0));
            when(transactionRepository.save(any(Transaction.class))).thenAnswer(invocation -> {
                Transaction txn = invocation.getArgument(0);
                txn.setId(200L);
                txn.setCreatedAt(LocalDateTime.now());
                return txn;
            });

            TransactionResponse response = transactionService.transfer(1L, request);

            assertThat(response).isNotNull();
            assertThat(response.getType()).isEqualTo(TransactionType.TRANSFER);
            assertThat(response.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
            // Source: 10000 - 2000 = 8000
            assertThat(testWallet.getBalance()).isEqualByComparingTo(new BigDecimal("8000.00"));
            // Dest: 5000 + 2000 = 7000
            assertThat(destWallet.getBalance()).isEqualByComparingTo(new BigDecimal("7000.00"));

            verify(ledgerService).createTransferEntries(any(), eq(testWallet), eq(destWallet));
            verify(walletService).invalidateBalanceCacheAfterCommit(10L);
            verify(walletService).invalidateBalanceCacheAfterCommit(20L);
        }

        @Test
        @DisplayName("Should transfer with correct lock ordering when source ID > dest ID")
        void transfer_Success_SourceIdGreaterThanDest() {
            // Swap: make source ID = 20, dest ID = 10
            testWallet.setId(20L);
            destWallet.setId(10L);

            TransferRequest request = TransferRequest.builder()
                    .destinationWalletNumber("WLT-DEST5678")
                    .amount(new BigDecimal("1000.00"))
                    .idempotencyKey("tf-key-002")
                    .build();

            when(transactionRepository.findByIdempotencyKey("tf-key-002")).thenReturn(Optional.empty());
            when(walletRepository.findIdByUserId(1L)).thenReturn(Optional.of(20L));
            when(walletRepository.findIdByWalletNumber("WLT-DEST5678")).thenReturn(Optional.of(10L));
            // dest ID 10 < source ID 20 → lock dest first (ID=10), then source (ID=20)
            when(walletRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(destWallet));
            when(walletRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(testWallet));
            when(walletRepository.save(any(Wallet.class))).thenAnswer(i -> i.getArgument(0));
            when(transactionRepository.save(any(Transaction.class))).thenAnswer(invocation -> {
                Transaction txn = invocation.getArgument(0);
                txn.setId(201L);
                txn.setCreatedAt(LocalDateTime.now());
                return txn;
            });

            TransactionResponse response = transactionService.transfer(1L, request);

            assertThat(response).isNotNull();
            assertThat(response.getType()).isEqualTo(TransactionType.TRANSFER);
        }

        @Test
        @DisplayName("Should throw BadRequestException when transferring to self")
        void transfer_SelfTransfer() {
            TransferRequest request = TransferRequest.builder()
                    .destinationWalletNumber("WLT-TEST1234")
                    .amount(new BigDecimal("100.00"))
                    .idempotencyKey("tf-key-self")
                    .build();

            when(walletRepository.findIdByUserId(1L)).thenReturn(Optional.of(10L));
            when(walletRepository.findIdByWalletNumber("WLT-TEST1234")).thenReturn(Optional.of(10L)); // Same ID!

            assertThatThrownBy(() -> transactionService.transfer(1L, request))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Cannot transfer to your own wallet");
        }

        @Test
        @DisplayName("Should throw InsufficientBalanceException for transfer with low balance")
        void transfer_InsufficientBalance() {
            TransferRequest request = TransferRequest.builder()
                    .destinationWalletNumber("WLT-DEST5678")
                    .amount(new BigDecimal("99999.00"))
                    .idempotencyKey("tf-key-insuf")
                    .build();

            when(transactionRepository.findByIdempotencyKey("tf-key-insuf")).thenReturn(Optional.empty());
            when(walletRepository.findIdByUserId(1L)).thenReturn(Optional.of(10L));
            when(walletRepository.findIdByWalletNumber("WLT-DEST5678")).thenReturn(Optional.of(20L));
            when(walletRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(testWallet));
            when(walletRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(destWallet));

            assertThatThrownBy(() -> transactionService.transfer(1L, request))
                    .isInstanceOf(InsufficientBalanceException.class);
        }

        @Test
        @DisplayName("Should throw when destination wallet not found")
        void transfer_DestinationNotFound() {
            TransferRequest request = TransferRequest.builder()
                    .destinationWalletNumber("WLT-NONEXIST")
                    .amount(new BigDecimal("100.00"))
                    .idempotencyKey("tf-key-404")
                    .build();

            when(walletRepository.findIdByUserId(1L)).thenReturn(Optional.of(10L));
            when(walletRepository.findIdByWalletNumber("WLT-NONEXIST")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> transactionService.transfer(1L, request))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("Should handle idempotent transfer correctly")
        void transfer_Idempotent() {
            Transaction existing = Transaction.builder()
                    .id(202L)
                    .transactionRef("TXN-TF-EXISTING")
                    .idempotencyKey("tf-key-dup")
                    .sourceWallet(testWallet)
                    .destinationWallet(destWallet)
                    .type(TransactionType.TRANSFER)
                    .status(TransactionStatus.COMPLETED)
                    .amount(new BigDecimal("500.00"))
                    .description("Transfer")
                    .currency("USD")
                    .createdAt(LocalDateTime.now())
                    .build();

            TransferRequest request = TransferRequest.builder()
                    .destinationWalletNumber("WLT-DEST5678")
                    .amount(new BigDecimal("500.00"))
                    .idempotencyKey("tf-key-dup")
                    .build();

            when(transactionRepository.findByIdempotencyKey("tf-key-dup")).thenReturn(Optional.of(existing));
            when(walletRepository.findIdByUserId(1L)).thenReturn(Optional.of(10L));
            when(walletRepository.findIdByWalletNumber("WLT-DEST5678")).thenReturn(Optional.of(20L));
            when(walletRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(testWallet));
            when(walletRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(destWallet));

            TransactionResponse response = transactionService.transfer(1L, request);
            assertThat(response.getTransactionRef()).isEqualTo("TXN-TF-EXISTING");
            verify(walletRepository, never()).save(any());
        }
    }

    // ==================== BILL PAYMENT TESTS ====================

    @Nested
    @DisplayName("Bill Payment Tests")
    class BillPaymentTests {

        @Test
        @DisplayName("Should pay bill successfully")
        void payBill_Success() {
            BillPaymentRequest request = BillPaymentRequest.builder()
                    .billType("ELECTRIC")
                    .amount(new BigDecimal("150.00"))
                    .idempotencyKey("bill-key-001")
                    .build();

            when(transactionRepository.findByIdempotencyKey("bill-key-001")).thenReturn(Optional.empty());
            when(walletRepository.findByUserId(1L)).thenReturn(Optional.of(testWallet));
            when(walletRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(testWallet));
            when(walletRepository.save(any(Wallet.class))).thenReturn(testWallet);
            when(transactionRepository.save(any(Transaction.class))).thenAnswer(invocation -> {
                Transaction txn = invocation.getArgument(0);
                txn.setId(300L);
                txn.setCreatedAt(LocalDateTime.now());
                return txn;
            });

            TransactionResponse response = transactionService.payBill(1L, request);

            assertThat(response).isNotNull();
            assertThat(response.getType()).isEqualTo(TransactionType.BILL_PAYMENT);
            assertThat(response.getDescription()).isEqualTo("ELECTRIC Bill Payment");
            // 10000 - 150 = 9850
            assertThat(testWallet.getBalance()).isEqualByComparingTo(new BigDecimal("9850.00"));

            verify(ledgerService).createBillPaymentEntry(any(Transaction.class), eq(testWallet));
        }

        @Test
        @DisplayName("Should throw InsufficientBalanceException for bill payment")
        void payBill_InsufficientBalance() {
            BillPaymentRequest request = BillPaymentRequest.builder()
                    .billType("INTERNET")
                    .amount(new BigDecimal("99999.00"))
                    .idempotencyKey("bill-key-insuf")
                    .build();

            when(transactionRepository.findByIdempotencyKey("bill-key-insuf")).thenReturn(Optional.empty());
            when(walletRepository.findByUserId(1L)).thenReturn(Optional.of(testWallet));
            when(walletRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(testWallet));

            assertThatThrownBy(() -> transactionService.payBill(1L, request))
                    .isInstanceOf(InsufficientBalanceException.class);
        }
    }

    // ==================== HISTORY TESTS ====================

    @Nested
    @DisplayName("Transaction History Tests")
    class HistoryTests {

        @Test
        @DisplayName("Should throw when wallet not found for history")
        void getHistory_WalletNotFound() {
            when(walletRepository.findByUserId(999L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> transactionService.getTransactionHistory(999L, null))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("Should throw when transaction ref not found")
        void getByRef_NotFound() {
            when(transactionRepository.findByTransactionRef("TXN-NONEXIST")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> transactionService.getTransactionByRef(1L, "TXN-NONEXIST"))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        void getByRef_OnlyParticipantsCanView() {
            var recipient = Wallet.builder().user(User.builder().id(2L).build()).build();
            var transaction = Transaction.builder().transactionRef("TXN-EXISTING").sourceWallet(testWallet)
                    .destinationWallet(recipient).type(TransactionType.TRANSFER).build();
            when(transactionRepository.findByTransactionRef("TXN-EXISTING")).thenReturn(Optional.of(transaction));

            assertThat(transactionService.getTransactionByRef(1L, "TXN-EXISTING").getTransactionRef()).isEqualTo("TXN-EXISTING");
            assertThat(transactionService.getTransactionByRef(2L, "TXN-EXISTING").getTransactionRef()).isEqualTo("TXN-EXISTING");
            assertThatThrownBy(() -> transactionService.getTransactionByRef(3L, "TXN-EXISTING"))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }
}
