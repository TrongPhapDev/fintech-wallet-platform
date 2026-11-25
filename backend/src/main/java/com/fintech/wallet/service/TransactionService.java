package com.fintech.wallet.service;

import com.fintech.wallet.dto.request.TransferRequest;
import com.fintech.wallet.dto.request.WithdrawRequest;
import com.fintech.wallet.dto.request.BillPaymentRequest;
import com.fintech.wallet.dto.response.TransactionResponse;
import com.fintech.wallet.enums.TransactionStatus;
import com.fintech.wallet.enums.TransactionType;
import com.fintech.wallet.enums.UserRole;
import com.fintech.wallet.exception.BadRequestException;
import com.fintech.wallet.exception.InsufficientBalanceException;
import com.fintech.wallet.exception.DuplicateResourceException;
import com.fintech.wallet.exception.ResourceNotFoundException;
import com.fintech.wallet.model.Transaction;
import com.fintech.wallet.model.Wallet;
import com.fintech.wallet.repository.TransactionRepository;
import com.fintech.wallet.repository.WalletRepository;
import com.fintech.wallet.event.TransactionCompletedEvent;
import com.fintech.wallet.lock.DistributedLock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

/**
 * Transaction Service — the heart of the fintech wallet system.
 *
 * Implements:
 * - ACID transactions (Spring @Transactional)
 * - Idempotency via unique idempotency keys
 * - Pessimistic locking to prevent race conditions
 * - Double-entry ledger via LedgerService
 * - Redis cache invalidation after balance changes
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final WalletRepository walletRepository;
    private final LedgerService ledgerService;
    private final WalletService walletService;
    private final ApplicationEventPublisher eventPublisher;

    // ==================== WITHDRAW ====================

    /**
     * Withdraw money from the authenticated user's wallet.
     *
     * Additional validation: checks sufficient balance before deducting.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    @DistributedLock(keys = {"'lock:wallet:' + #userId"})
    public TransactionResponse withdraw(Long userId, WithdrawRequest request) {
        // 2. FIND & LOCK wallet
        Wallet tempWallet = walletRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet", "userId", userId));
        Wallet wallet = walletRepository.findByIdForUpdate(tempWallet.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Wallet", "id", tempWallet.getId()));

        String description = Objects.requireNonNullElse(request.getDescription(), "Withdrawal");
        var replay = replay(userId, request.getIdempotencyKey(), TransactionType.WITHDRAWAL,
                request.getAmount(), null, description);
        if (replay != null) return replay;

        // 3. VALIDATE sufficient balance
        if (wallet.getBalance().compareTo(request.getAmount()) < 0) {
            throw new InsufficientBalanceException(
                    String.format("Insufficient balance. Available: %s, Requested: %s",
                            wallet.getBalance().toPlainString(), request.getAmount().toPlainString())
            );
        }

        // 4. UPDATE balance
        wallet.setBalance(wallet.getBalance().subtract(request.getAmount()));
        walletRepository.save(wallet);

        // 5. CREATE transaction
        Transaction txn = Transaction.builder()
                .transactionRef("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase())
                .idempotencyKey(request.getIdempotencyKey())
                .sourceWallet(wallet)
                .type(TransactionType.WITHDRAWAL)
                .status(TransactionStatus.COMPLETED)
                .amount(request.getAmount())
                .currency(wallet.getCurrency())
                .description(description)
                .build();
        txn = transactionRepository.save(txn);

        // 6. CREATE ledger entry
        ledgerService.createWithdrawalEntry(txn, wallet);

        // 7. INVALIDATE cache
        walletService.invalidateBalanceCacheAfterCommit(wallet.getId());

        log.info("Withdrawal completed: {} {} from wallet {} (ref: {})",
                request.getAmount(), wallet.getCurrency(), wallet.getWalletNumber(), txn.getTransactionRef());

        eventPublisher.publishEvent(new TransactionCompletedEvent(this, txn));

        return TransactionResponse.fromEntity(txn);
    }

    // ==================== TRANSFER ====================

    /**
     * Transfer money between two wallets.
     *
     * This is the most critical operation — implements:
     * - Idempotency (duplicate detection)
     * - Pessimistic locking (SELECT FOR UPDATE)
     * - Consistent lock ordering (by wallet ID) to prevent deadlocks
     * - Double-entry ledger (DEBIT source + CREDIT destination)
     * - Balance validation
     * - Redis cache invalidation
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    @DistributedLock(keys = {"'lock:wallet:' + #userId", "'lock:wallet:number:' + #request.destinationWalletNumber"})
    public TransactionResponse transfer(Long userId, TransferRequest request) {
        // 2. FIND source wallet ID (belongs to authenticated user)
        Long sourceId = walletRepository.findIdByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet", "userId", userId));

        // 3. FIND destination wallet ID by wallet number
        Long destId = walletRepository.findIdByWalletNumber(request.getDestinationWalletNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Wallet", "walletNumber", request.getDestinationWalletNumber()));

        // 4. VALIDATE: cannot transfer to self
        if (sourceId.equals(destId)) {
            throw new BadRequestException("Cannot transfer to your own wallet");
        }

        // 5. LOCK wallets in consistent order (by ID ascending) to prevent deadlocks
        //    If source.id < dest.id → lock source first, then dest
        //    If source.id > dest.id → lock dest first, then source
        Wallet sourceWallet, destWallet;
        if (sourceId < destId) {
            sourceWallet = walletRepository.findByIdForUpdate(sourceId)
                    .orElseThrow(() -> new ResourceNotFoundException("Wallet", "id", sourceId));
            destWallet = walletRepository.findByIdForUpdate(destId)
                    .orElseThrow(() -> new ResourceNotFoundException("Wallet", "id", destId));
        } else {
            destWallet = walletRepository.findByIdForUpdate(destId)
                    .orElseThrow(() -> new ResourceNotFoundException("Wallet", "id", destId));
            sourceWallet = walletRepository.findByIdForUpdate(sourceId)
                    .orElseThrow(() -> new ResourceNotFoundException("Wallet", "id", sourceId));
        }

        String description = Objects.requireNonNullElse(request.getDescription(), "Transfer");
        var replay = replay(userId, request.getIdempotencyKey(), TransactionType.TRANSFER,
                request.getAmount(), destWallet.getWalletNumber(), description);
        if (replay != null) return replay;

        if (destWallet.getUser().getRole() != UserRole.USER || !Boolean.TRUE.equals(destWallet.getUser().getIsActive())
                || !Boolean.TRUE.equals(destWallet.getIsActive())) {
            throw new ResourceNotFoundException("Wallet", "walletNumber", request.getDestinationWalletNumber());
        }

        if (!Objects.equals(sourceWallet.getCurrency(), destWallet.getCurrency())) {
            throw new BadRequestException("The two wallets use different currencies.");
        }

        // 6. VALIDATE sufficient balance
        if (sourceWallet.getBalance().compareTo(request.getAmount()) < 0) {
            throw new InsufficientBalanceException(
                    String.format("Insufficient balance. Available: %s, Requested: %s",
                            sourceWallet.getBalance().toPlainString(), request.getAmount().toPlainString())
            );
        }

        // 7. UPDATE balances atomically
        sourceWallet.setBalance(sourceWallet.getBalance().subtract(request.getAmount()));
        destWallet.setBalance(destWallet.getBalance().add(request.getAmount()));
        walletRepository.save(sourceWallet);
        walletRepository.save(destWallet);

        // 8. CREATE transaction record
        Transaction txn = Transaction.builder()
                .transactionRef("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase())
                .idempotencyKey(request.getIdempotencyKey())
                .sourceWallet(sourceWallet)
                .destinationWallet(destWallet)
                .type(TransactionType.TRANSFER)
                .status(TransactionStatus.COMPLETED)
                .amount(request.getAmount())
                .currency(sourceWallet.getCurrency())
                .description(description)
                .build();
        txn = transactionRepository.save(txn);

        // 9. CREATE double-entry ledger entries
        ledgerService.createTransferEntries(txn, sourceWallet, destWallet);

        // 10. INVALIDATE Redis cache for both wallets
        walletService.invalidateBalanceCacheAfterCommit(sourceWallet.getId());
        walletService.invalidateBalanceCacheAfterCommit(destWallet.getId());

        log.info("Transfer completed: {} {} from wallet {} to wallet {} (ref: {})",
                request.getAmount(), sourceWallet.getCurrency(),
                sourceWallet.getWalletNumber(), destWallet.getWalletNumber(),
                txn.getTransactionRef());

        eventPublisher.publishEvent(new TransactionCompletedEvent(this, txn));

        return TransactionResponse.fromEntity(txn);
    }

    // ==================== BILL PAYMENT ====================

    /**
     * Pay utility bill from the authenticated user's wallet.
     * Deducts balance and writes ledger.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    @DistributedLock(keys = {"'lock:wallet:' + #userId"})
    public TransactionResponse payBill(Long userId, BillPaymentRequest request) {
        // 2. FIND & LOCK wallet
        Wallet tempWallet = walletRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet", "userId", userId));
        Wallet wallet = walletRepository.findByIdForUpdate(tempWallet.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Wallet", "id", tempWallet.getId()));

        String description = request.getBillType() + " Bill Payment";
        var replay = replay(userId, request.getIdempotencyKey(), TransactionType.BILL_PAYMENT,
                request.getAmount(), null, description);
        if (replay != null) return replay;

        // 3. VALIDATE sufficient balance
        if (wallet.getBalance().compareTo(request.getAmount()) < 0) {
            throw new InsufficientBalanceException(
                    String.format("Insufficient balance. Available: %s, Requested: %s",
                            wallet.getBalance().toPlainString(), request.getAmount().toPlainString())
            );
        }

        // 4. UPDATE balance
        wallet.setBalance(wallet.getBalance().subtract(request.getAmount()));
        walletRepository.save(wallet);

        // 5. CREATE transaction
        Transaction txn = Transaction.builder()
                .transactionRef("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase())
                .idempotencyKey(request.getIdempotencyKey())
                .sourceWallet(wallet)
                .type(TransactionType.BILL_PAYMENT)
                .status(TransactionStatus.COMPLETED)
                .amount(request.getAmount())
                .currency(wallet.getCurrency())
                .description(description)
                .build();
        txn = transactionRepository.save(txn);

        // 6. CREATE ledger entry
        ledgerService.createBillPaymentEntry(txn, wallet);

        // 7. INVALIDATE cache
        walletService.invalidateBalanceCacheAfterCommit(wallet.getId());

        log.info("Bill payment completed: {} {} for {} (ref: {})",
                request.getAmount(), wallet.getCurrency(), request.getBillType(), txn.getTransactionRef());

        eventPublisher.publishEvent(new TransactionCompletedEvent(this, txn));

        return TransactionResponse.fromEntity(txn);
    }

    // ==================== HISTORY ====================

    /**
     * Get paginated transaction history for a user's wallet.
     */
    @Transactional(readOnly = true)
    public Page<TransactionResponse> getTransactionHistory(Long userId, Pageable pageable) {
        return getTransactionHistory(userId, pageable, null, "");
    }

    @Transactional(readOnly = true)
    public Page<TransactionResponse> getTransactionHistory(
            Long userId, Pageable pageable, TransactionType type, String search
    ) {
        Wallet wallet = walletRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet", "userId", userId));

        String query = search.strip().toLowerCase(java.util.Locale.ROOT);
        Page<Transaction> history = type == null && query.isEmpty()
                ? transactionRepository.findByWalletId(wallet.getId(), pageable)
                : transactionRepository.searchByWalletId(wallet.getId(), type, query, pageable);
        return history.map(TransactionResponse::fromEntity);
    }

    /**
     * Get a specific transaction by reference number.
     */
    @Transactional(readOnly = true)
    public TransactionResponse getTransactionByRef(Long userId, String transactionRef) {
        Transaction txn = transactionRepository.findByTransactionRef(transactionRef)
                .filter(t -> belongsTo(t.getSourceWallet(), userId) || belongsTo(t.getDestinationWallet(), userId))
                .orElseThrow(() -> new ResourceNotFoundException("Transaction", "ref", transactionRef));
        return TransactionResponse.fromEntity(txn);
    }

    private TransactionResponse replay(Long userId, String key, TransactionType type,
                                       BigDecimal amount, String destination, String description) {
        var existing = transactionRepository.findByIdempotencyKey(key);
        if (existing.isEmpty()) return null;

        Transaction transaction = existing.get();
        if (!belongsTo(transaction.getSourceWallet(), userId)
                || transaction.getType() != type
                || transaction.getAmount().compareTo(amount) != 0
                || !Objects.equals(transaction.getDescription(), description)
                || !Objects.equals(destination, transaction.getDestinationWallet() == null
                        ? null : transaction.getDestinationWallet().getWalletNumber())) {
            throw new DuplicateResourceException("This request has already been used for a different payment.");
        }
        return TransactionResponse.fromEntity(transaction);
    }

    private boolean belongsTo(Wallet wallet, Long userId) {
        return wallet != null && Objects.equals(wallet.getUser().getId(), userId);
    }
}
