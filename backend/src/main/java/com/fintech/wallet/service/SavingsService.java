package com.fintech.wallet.service;

import com.fintech.wallet.model.SavingsPocket;
import com.fintech.wallet.model.Wallet;
import com.fintech.wallet.repository.SavingsPocketRepository;
import com.fintech.wallet.repository.WalletRepository;
import com.fintech.wallet.exception.InsufficientBalanceException;
import com.fintech.wallet.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class SavingsService {

    private final SavingsPocketRepository savingsPocketRepository;
    private final WalletRepository walletRepository;
    private final WalletService walletService;

    @Value("${app.demo.enabled:false}")
    private boolean demoEnabled;

    /**
     * Get or initialize savings pocket for a user.
     */
    @Transactional
    public SavingsPocket getSavingsPocket(Long userId) {
        return savingsPocketRepository.findByUserId(userId).orElseGet(() -> {
            Wallet wallet = lockWallet(userId);
            return loadOrCreateLockedPocket(wallet);
        });
    }

    private Wallet lockWallet(Long userId) {
        Long walletId = walletRepository.findIdByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet", "userId", userId));
        return walletRepository.findByIdForUpdate(walletId)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet", "id", walletId));
    }

    private SavingsPocket loadOrCreateLockedPocket(Wallet wallet) {
        return savingsPocketRepository.findByUserIdForUpdate(wallet.getUser().getId())
                .orElseGet(() -> savingsPocketRepository.save(SavingsPocket.builder()
                        .user(wallet.getUser())
                        .balance(BigDecimal.ZERO)
                        .interestRate(new BigDecimal("6.00"))
                        .createdAt(LocalDateTime.now())
                        .updatedAt(LocalDateTime.now())
                        .build()));
    }

    /**
     * Move funds from Main Wallet to Savings Pocket.
     */
    @Transactional
    public SavingsPocket depositToSavings(Long userId, BigDecimal amount) {
        // 1. Find & Lock main wallet
        Wallet wallet = lockWallet(userId);

        // 2. Validate balance
        if (wallet.getBalance().compareTo(amount) < 0) {
            throw new InsufficientBalanceException(
                    String.format("Insufficient main wallet balance. Available: %s, Requested: %s",
                            wallet.getBalance().toPlainString(), amount.toPlainString())
            );
        }

        // 3. Find/Create Savings Pocket
        SavingsPocket pocket = loadOrCreateLockedPocket(wallet);

        // 4. Update balances
        wallet.setBalance(wallet.getBalance().subtract(amount));
        pocket.setBalance(pocket.getBalance().add(amount));
        pocket.setUpdatedAt(LocalDateTime.now());

        walletRepository.save(wallet);
        SavingsPocket savedPocket = savingsPocketRepository.save(pocket);

        // 5. Invalidate main wallet cache
        walletService.invalidateBalanceCacheAfterCommit(wallet.getId());

        log.info("💰 [SAVINGS] Deposited {} to savings pocket for user {}", amount, userId);
        return savedPocket;
    }

    /**
     * Move funds from Savings Pocket back to Main Wallet.
     */
    @Transactional
    public SavingsPocket withdrawFromSavings(Long userId, BigDecimal amount) {
        // Lock the main wallet first for every savings update.
        Wallet wallet = lockWallet(userId);
        SavingsPocket pocket = loadOrCreateLockedPocket(wallet);

        // 2. Validate savings balance
        if (pocket.getBalance().compareTo(amount) < 0) {
            throw new InsufficientBalanceException(
                    String.format("Insufficient savings balance. Available: %s, Requested: %s",
                            pocket.getBalance().toPlainString(), amount.toPlainString())
            );
        }

        // 4. Update balances
        pocket.setBalance(pocket.getBalance().subtract(amount));
        wallet.setBalance(wallet.getBalance().add(amount));
        pocket.setUpdatedAt(LocalDateTime.now());

        savingsPocketRepository.save(pocket);
        walletRepository.save(wallet);

        // 5. Invalidate main wallet cache
        walletService.invalidateBalanceCacheAfterCommit(wallet.getId());

        log.info("💰 [SAVINGS] Withdrew {} from savings pocket to main wallet for user {}", amount, userId);
        return pocket;
    }

    /**
     * Background task to calculate interest for all savings pockets.
     * Runs every 1 minute.
     * To make it look interactive in demos, we reward 0.01% (0.0001) per minute.
     */
    @Scheduled(fixedRate = 60000)
    @Transactional
    public void calculateInterest() {
        if (demoEnabled) {
            savingsPocketRepository.creditDemoInterest();
        }
    }
}
