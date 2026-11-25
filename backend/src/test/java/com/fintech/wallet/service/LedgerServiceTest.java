package com.fintech.wallet.service;

import com.fintech.wallet.enums.EntryType;
import com.fintech.wallet.enums.ClearingAccount;
import com.fintech.wallet.enums.TransactionStatus;
import com.fintech.wallet.enums.TransactionType;
import com.fintech.wallet.model.LedgerEntry;
import com.fintech.wallet.model.Transaction;
import com.fintech.wallet.model.User;
import com.fintech.wallet.model.Wallet;
import com.fintech.wallet.repository.LedgerEntryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Unit tests for LedgerService — verifies double-entry accounting correctness.
 *
 * Tests cover:
 * - Transfer entries: DEBIT on source + CREDIT on destination
 * - Deposit entries: CREDIT on destination
 * - Withdrawal entries: DEBIT on source
 * - Bill payment entries: DEBIT on source
 * - Balance snapshots: correct balanceAfter values
 */
@ExtendWith(MockitoExtension.class)
class LedgerServiceTest {

    @Mock
    private LedgerEntryRepository ledgerEntryRepository;

    @InjectMocks
    private LedgerService ledgerService;

    @Captor
    private ArgumentCaptor<List<LedgerEntry>> entriesCaptor;


    private Wallet sourceWallet;
    private Wallet destWallet;
    private Transaction transferTxn;

    @BeforeEach
    void setUp() {
        User sourceUser = User.builder().id(1L).email("source@test.com").fullName("Source").passwordHash("h").build();
        User destUser = User.builder().id(2L).email("dest@test.com").fullName("Dest").passwordHash("h").build();

        sourceWallet = Wallet.builder()
                .id(10L).user(sourceUser).walletNumber("WLT-SOURCE")
                .balance(new BigDecimal("8000.0000")).currency("USD").version(0L)
                .build();

        destWallet = Wallet.builder()
                .id(20L).user(destUser).walletNumber("WLT-DEST")
                .balance(new BigDecimal("7000.0000")).currency("USD").version(0L)
                .build();

        transferTxn = Transaction.builder()
                .id(100L)
                .transactionRef("TXN-LEDGER-TEST")
                .idempotencyKey("ledger-key-001")
                .sourceWallet(sourceWallet)
                .destinationWallet(destWallet)
                .type(TransactionType.TRANSFER)
                .status(TransactionStatus.COMPLETED)
                .amount(new BigDecimal("2000.00"))
                .currency("USD")
                .build();
    }

    // ==================== TRANSFER LEDGER TESTS ====================

    @Nested
    @DisplayName("Transfer Double-Entry Tests")
    class TransferEntryTests {

        @Test
        @DisplayName("Should create DEBIT + CREDIT entries for transfer")
        void createTransferEntries_CreatesDebitAndCredit() {
            ledgerService.createTransferEntries(transferTxn, sourceWallet, destWallet);

            verify(ledgerEntryRepository).saveAll(entriesCaptor.capture());
            List<LedgerEntry> entries = entriesCaptor.getValue();

            assertThat(entries).hasSize(2);

            // First entry: DEBIT on source
            LedgerEntry debit = entries.get(0);
            assertThat(debit.getEntryType()).isEqualTo(EntryType.DEBIT);
            assertThat(debit.getWallet()).isEqualTo(sourceWallet);
            assertThat(debit.getAmount()).isEqualByComparingTo(new BigDecimal("2000.00"));
            assertThat(debit.getBalanceAfter()).isEqualByComparingTo(new BigDecimal("8000.0000"));

            // Second entry: CREDIT on destination
            LedgerEntry credit = entries.get(1);
            assertThat(credit.getEntryType()).isEqualTo(EntryType.CREDIT);
            assertThat(credit.getWallet()).isEqualTo(destWallet);
            assertThat(credit.getAmount()).isEqualByComparingTo(new BigDecimal("2000.00"));
            assertThat(credit.getBalanceAfter()).isEqualByComparingTo(new BigDecimal("7000.0000"));
        }

        @Test
        @DisplayName("DEBIT and CREDIT amounts should be equal (conservation of money)")
        void createTransferEntries_ConservationOfMoney() {
            ledgerService.createTransferEntries(transferTxn, sourceWallet, destWallet);

            verify(ledgerEntryRepository).saveAll(entriesCaptor.capture());
            List<LedgerEntry> entries = entriesCaptor.getValue();

            BigDecimal debitAmount = entries.stream()
                    .filter(e -> e.getEntryType() == EntryType.DEBIT)
                    .map(LedgerEntry::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            BigDecimal creditAmount = entries.stream()
                    .filter(e -> e.getEntryType() == EntryType.CREDIT)
                    .map(LedgerEntry::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            assertThat(debitAmount).isEqualByComparingTo(creditAmount);
        }

        @Test
        @DisplayName("Both entries should reference the same transaction")
        void createTransferEntries_SameTransaction() {
            ledgerService.createTransferEntries(transferTxn, sourceWallet, destWallet);

            verify(ledgerEntryRepository).saveAll(entriesCaptor.capture());
            List<LedgerEntry> entries = entriesCaptor.getValue();

            entries.forEach(entry -> assertThat(entry.getTransaction()).isEqualTo(transferTxn));
        }
    }

    // ==================== DEPOSIT LEDGER TESTS ====================

    @Nested
    @DisplayName("Deposit Ledger Tests")
    class DepositEntryTests {

        @Test
        @DisplayName("Should credit the wallet and debit deposit clearing")
        void createDepositEntry_CreatesCredit() {
            Transaction depositTxn = Transaction.builder()
                    .id(101L).transactionRef("TXN-DEP")
                    .idempotencyKey("dep-ledger-001")
                    .destinationWallet(destWallet)
                    .type(TransactionType.DEPOSIT)
                    .status(TransactionStatus.COMPLETED)
                    .amount(new BigDecimal("3000.00"))
                    .currency("USD")
                    .build();

            ledgerService.createDepositEntry(depositTxn, destWallet);

            LedgerEntry entry = capturePair(depositTxn, ClearingAccount.DEPOSIT_CLEARING, EntryType.DEBIT);

            assertThat(entry.getEntryType()).isEqualTo(EntryType.CREDIT);
            assertThat(entry.getWallet()).isEqualTo(destWallet);
            assertThat(entry.getAmount()).isEqualByComparingTo(new BigDecimal("3000.00"));
            assertThat(entry.getBalanceAfter()).isEqualByComparingTo(destWallet.getBalance());
            assertThat(entry.getTransaction()).isEqualTo(depositTxn);
        }

        @Test
        void createDepositEntry_UsesSeparateDemoClearing() {
            Transaction depositTxn = Transaction.builder().type(TransactionType.DEPOSIT)
                    .payosSimulated(true).amount(BigDecimal.TEN).build();

            ledgerService.createDepositEntry(depositTxn, destWallet);

            capturePair(depositTxn, ClearingAccount.DEMO_DEPOSIT_CLEARING, EntryType.DEBIT);
        }
    }

    // ==================== WITHDRAWAL LEDGER TESTS ====================

    @Nested
    @DisplayName("Withdrawal Ledger Tests")
    class WithdrawalEntryTests {

        @Test
        @DisplayName("Should debit the wallet and credit withdrawal clearing")
        void createWithdrawalEntry_CreatesDebit() {
            Transaction withdrawTxn = Transaction.builder()
                    .id(102L).transactionRef("TXN-WD")
                    .idempotencyKey("wd-ledger-001")
                    .sourceWallet(sourceWallet)
                    .type(TransactionType.WITHDRAWAL)
                    .status(TransactionStatus.COMPLETED)
                    .amount(new BigDecimal("1500.00"))
                    .currency("USD")
                    .build();

            ledgerService.createWithdrawalEntry(withdrawTxn, sourceWallet);

            LedgerEntry entry = capturePair(withdrawTxn, ClearingAccount.WITHDRAWAL_CLEARING, EntryType.CREDIT);

            assertThat(entry.getEntryType()).isEqualTo(EntryType.DEBIT);
            assertThat(entry.getWallet()).isEqualTo(sourceWallet);
            assertThat(entry.getAmount()).isEqualByComparingTo(new BigDecimal("1500.00"));
            assertThat(entry.getBalanceAfter()).isEqualByComparingTo(sourceWallet.getBalance());
        }
    }

    // ==================== BILL PAYMENT LEDGER TESTS ====================

    @Nested
    @DisplayName("Bill Payment Ledger Tests")
    class BillPaymentEntryTests {

        @Test
        @DisplayName("Should debit the wallet and credit demo bill payment clearing")
        void createBillPaymentEntry_CreatesDebit() {
            Transaction billTxn = Transaction.builder()
                    .id(103L).transactionRef("TXN-BILL")
                    .idempotencyKey("bill-ledger-001")
                    .sourceWallet(sourceWallet)
                    .type(TransactionType.BILL_PAYMENT)
                    .status(TransactionStatus.COMPLETED)
                    .amount(new BigDecimal("200.00"))
                    .currency("USD")
                    .build();

            ledgerService.createBillPaymentEntry(billTxn, sourceWallet);

            LedgerEntry entry = capturePair(billTxn, ClearingAccount.DEMO_BILL_PAYMENT_CLEARING, EntryType.CREDIT);

            assertThat(entry.getEntryType()).isEqualTo(EntryType.DEBIT);
            assertThat(entry.getAmount()).isEqualByComparingTo(new BigDecimal("200.00"));
            assertThat(entry.getTransaction()).isEqualTo(billTxn);
        }
    }

    private LedgerEntry capturePair(Transaction transaction, ClearingAccount account, EntryType clearingSide) {
        verify(ledgerEntryRepository).saveAll(entriesCaptor.capture());
        List<LedgerEntry> entries = entriesCaptor.getValue();
        assertThat(entries).hasSize(2);
        LedgerEntry customer = entries.get(0);
        LedgerEntry clearing = entries.get(1);
        assertThat(customer.getClearingAccount()).isNull();
        assertThat(customer.getEntryType()).isNotEqualTo(clearingSide);
        assertThat(clearing.getEntryType()).isEqualTo(clearingSide);
        assertThat(clearing.getClearingAccount()).isEqualTo(account);
        assertThat(clearing.getTransaction()).isSameAs(transaction);
        assertThat(clearing.getAmount()).isEqualByComparingTo(customer.getAmount());
        assertThat(clearing.getWallet()).isNull();
        assertThat(clearing.getBalanceAfter()).isNull();
        return customer;
    }
}
