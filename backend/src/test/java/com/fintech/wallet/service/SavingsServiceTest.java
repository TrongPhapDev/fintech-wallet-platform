package com.fintech.wallet.service;

import com.fintech.wallet.enums.TransactionStatus;
import com.fintech.wallet.enums.TransactionType;
import com.fintech.wallet.lock.RedisDistributedLockManager;
import com.fintech.wallet.model.SavingsPocket;
import com.fintech.wallet.model.Transaction;
import com.fintech.wallet.model.User;
import com.fintech.wallet.model.Wallet;
import com.fintech.wallet.repository.SavingsPocketRepository;
import com.fintech.wallet.repository.TransactionRepository;
import com.fintech.wallet.repository.WalletRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SavingsServiceTest {

    @Mock private SavingsPocketRepository savingsPocketRepository;
    @Mock private WalletRepository walletRepository;
    @Mock private TransactionRepository transactionRepository;
    @Mock private LedgerService ledgerService;
    @Mock private WalletService walletService;
    @Mock private RedisDistributedLockManager lockManager;

    @InjectMocks private SavingsService savingsService;

    private Wallet wallet;
    private SavingsPocket pocket;

    @BeforeEach
    void setUp() {
        User user = User.builder().id(7L).email("sav@test.com").fullName("Saver").build();
        wallet = Wallet.builder().id(70L).user(user).walletNumber("WLT-SAV7")
                .currency("USD").balance(new BigDecimal("500.0000")).build();
        pocket = SavingsPocket.builder().id(700L).user(user)
                .balance(new BigDecimal("200.0000")).interestRate(new BigDecimal("6.00")).build();
    }

    @Test
    void depositToSavingsRecordsTransactionAndDoubleEntryLedger() {
        when(walletRepository.findByUserIdForUpdate(7L)).thenReturn(Optional.of(wallet));
        when(savingsPocketRepository.findByUserIdForUpdate(7L)).thenReturn(Optional.of(pocket));
        when(walletRepository.save(any(Wallet.class))).thenAnswer(i -> i.getArgument(0));
        when(savingsPocketRepository.save(any(SavingsPocket.class))).thenAnswer(i -> i.getArgument(0));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(i -> i.getArgument(0));

        SavingsPocket updated = savingsService.depositToSavings(7L, new BigDecimal("100.00"));

        assertThat(wallet.getBalance()).isEqualByComparingTo(new BigDecimal("400.0000"));
        assertThat(updated.getBalance()).isEqualByComparingTo(new BigDecimal("300.0000"));

        ArgumentCaptor<Transaction> txnCaptor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository).save(txnCaptor.capture());
        Transaction savedTxn = txnCaptor.getValue();
        assertThat(savedTxn.getType()).isEqualTo(TransactionType.SAVINGS_DEPOSIT);
        assertThat(savedTxn.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(savedTxn.getSourceWallet()).isSameAs(wallet);
        assertThat(savedTxn.getDestinationWallet()).isNull();

        verify(ledgerService).createSavingsDepositEntry(savedTxn, wallet);
        verify(walletService).invalidateBalanceCacheAfterCommit(70L);
    }

    @Test
    void withdrawFromSavingsRecordsTransactionAndDoubleEntryLedger() {
        when(walletRepository.findByUserIdForUpdate(7L)).thenReturn(Optional.of(wallet));
        when(savingsPocketRepository.findByUserIdForUpdate(7L)).thenReturn(Optional.of(pocket));
        when(walletRepository.save(any(Wallet.class))).thenAnswer(i -> i.getArgument(0));
        when(savingsPocketRepository.save(any(SavingsPocket.class))).thenAnswer(i -> i.getArgument(0));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(i -> i.getArgument(0));

        SavingsPocket updated = savingsService.withdrawFromSavings(7L, new BigDecimal("50.00"));

        assertThat(wallet.getBalance()).isEqualByComparingTo(new BigDecimal("550.0000"));
        assertThat(updated.getBalance()).isEqualByComparingTo(new BigDecimal("150.0000"));

        ArgumentCaptor<Transaction> txnCaptor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository).save(txnCaptor.capture());
        Transaction savedTxn = txnCaptor.getValue();
        assertThat(savedTxn.getType()).isEqualTo(TransactionType.SAVINGS_WITHDRAWAL);
        assertThat(savedTxn.getDestinationWallet()).isSameAs(wallet);
        assertThat(savedTxn.getSourceWallet()).isNull();

        verify(ledgerService).createSavingsWithdrawalEntry(savedTxn, wallet);
        verify(walletService).invalidateBalanceCacheAfterCommit(70L);
    }
}
