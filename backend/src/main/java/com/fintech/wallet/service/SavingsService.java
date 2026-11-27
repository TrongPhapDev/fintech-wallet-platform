package com.fintech.wallet.service;

import com.fintech.wallet.enums.TransactionStatus;
import com.fintech.wallet.enums.TransactionType;
import com.fintech.wallet.exception.InsufficientBalanceException;
import com.fintech.wallet.exception.ResourceNotFoundException;
import com.fintech.wallet.lock.RedisDistributedLockManager;
import com.fintech.wallet.model.SavingsPocket;
import com.fintech.wallet.model.Transaction;
import com.fintech.wallet.model.Wallet;
import com.fintech.wallet.repository.SavingsPocketRepository;
import com.fintech.wallet.repository.TransactionRepository;
import com.fintech.wallet.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class SavingsService {

    private static final String INTEREST_JOB_LOCK_KEY = "lock:job:savings-interest";
    private static final int INTEREST_BATCH_SIZE = 500;

    private final SavingsPocketRepository savingsPocketRepository;
    private final WalletRepository walletRepository;
    private final TransactionRepository transactionRepository;
    private final LedgerService ledgerService;
    private final WalletService walletService;
    private final RedisDistributedLockManager lockManager;

    @Value("${app.demo.enabled:false}")
    private boolean demoEnabled;

    @Transactional
    public SavingsPocket getSavingsPocket(Long userId) {
        return savingsPocketRepository.findByUserId(userId).orElseGet(() -> {
            Wallet wallet = lockWallet(userId);
            return loadOrCreateLockedPocket(wallet);
        });
    }

    private Wallet lockWallet(Long userId) {
        return walletRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet", "userId", userId));
    }

    private SavingsPocket loadOrCreateLockedPocket(Wallet wallet) {
        return savingsPocketRepository.findByUserIdForUpdate(wallet.getUser().getId())
                .orElseGet(() -> savingsPocketRepository.save(SavingsPocket.builder()
                        .user(wallet.getUser())
                        .balance(BigDecimal.ZERO)
                        .interestRate(new BigDecimal("6.00"))
                        .createdAt(Instant.now())
                        .updatedAt(Instant.now())
                        .build()));
    }

    @Transactional
    public SavingsPocket depositToSavings(Long userId, BigDecimal amount) {

        Wallet wallet = lockWallet(userId);

        if (wallet.getBalance().compareTo(amount) < 0) {
            throw new InsufficientBalanceException(
                    String.format("Insufficient main wallet balance. Available: %s, Requested: %s",
                            wallet.getBalance().toPlainString(), amount.toPlainString())
            );
        }

        SavingsPocket pocket = loadOrCreateLockedPocket(wallet);

        Instant now = Instant.now();
        wallet.setBalance(wallet.getBalance().subtract(amount));
        pocket.setBalance(pocket.getBalance().add(amount));
        pocket.setUpdatedAt(now);

        walletRepository.save(wallet);
        SavingsPocket savedPocket = savingsPocketRepository.save(pocket);

        Transaction txn = transactionRepository.save(Transaction.builder()
                .transactionRef("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase())
                .idempotencyKey("sav-dep:" + userId + ":" + UUID.randomUUID())
                .sourceWallet(wallet)
                .type(TransactionType.SAVINGS_DEPOSIT)
                .status(TransactionStatus.COMPLETED)
                .amount(amount)
                .currency(wallet.getCurrency())
                .description("Transfer to Savings Pocket")
                .completedAt(now)
                .build());
        ledgerService.createSavingsDepositEntry(txn, wallet);

        walletService.invalidateBalanceCacheAfterCommit(wallet.getId());

        log.info("Deposited {} to savings pocket for user {} (ref: {})", amount, userId, txn.getTransactionRef());
        return savedPocket;
    }

    @Transactional
    public SavingsPocket withdrawFromSavings(Long userId, BigDecimal amount) {

        Wallet wallet = lockWallet(userId);
        SavingsPocket pocket = loadOrCreateLockedPocket(wallet);

        if (pocket.getBalance().compareTo(amount) < 0) {
            throw new InsufficientBalanceException(
                    String.format("Insufficient savings balance. Available: %s, Requested: %s",
                            pocket.getBalance().toPlainString(), amount.toPlainString())
            );
        }

        Instant now = Instant.now();
        pocket.setBalance(pocket.getBalance().subtract(amount));
        wallet.setBalance(wallet.getBalance().add(amount));
        pocket.setUpdatedAt(now);

        savingsPocketRepository.save(pocket);
        walletRepository.save(wallet);

        Transaction txn = transactionRepository.save(Transaction.builder()
                .transactionRef("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase())
                .idempotencyKey("sav-wd:" + userId + ":" + UUID.randomUUID())
                .destinationWallet(wallet)
                .type(TransactionType.SAVINGS_WITHDRAWAL)
                .status(TransactionStatus.COMPLETED)
                .amount(amount)
                .currency(wallet.getCurrency())
                .description("Withdraw from Savings Pocket")
                .completedAt(now)
                .build());
        ledgerService.createSavingsWithdrawalEntry(txn, wallet);

        walletService.invalidateBalanceCacheAfterCommit(wallet.getId());

        log.info("Withdrew {} from savings pocket to main wallet for user {} (ref: {})",
                amount, userId, txn.getTransactionRef());
        return pocket;
    }

    @Scheduled(fixedRate = 60000)
    @Transactional
    public void calculateInterest() {
        if (!demoEnabled) {
            return;
        }
        String ownerToken = UUID.randomUUID().toString();
        if (!lockManager.acquireLock(INTEREST_JOB_LOCK_KEY, ownerToken, Duration.ofSeconds(50))) {
            return;
        }
        try {
            int updated;
            do {
                updated = savingsPocketRepository.creditDemoInterestBatch(INTEREST_BATCH_SIZE);
            } while (updated == INTEREST_BATCH_SIZE);
        } finally {
            lockManager.releaseLock(INTEREST_JOB_LOCK_KEY, ownerToken);
        }
    }
}
