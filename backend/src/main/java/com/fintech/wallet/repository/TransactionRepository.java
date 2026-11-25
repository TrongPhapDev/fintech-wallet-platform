package com.fintech.wallet.repository;

import com.fintech.wallet.enums.TransactionStatus;
import com.fintech.wallet.enums.TransactionType;
import com.fintech.wallet.model.Transaction;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    Optional<Transaction> findByIdempotencyKey(String idempotencyKey);

    Optional<Transaction> findByTransactionRef(String transactionRef);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Transaction t WHERE t.id = :id")
    Optional<Transaction> findByIdForPaymentUpdate(@Param("id") Long id);

    /**
     * Get all transactions for a wallet (as source OR destination), ordered by date.
     */
    @EntityGraph(attributePaths = {"sourceWallet", "destinationWallet"})
    @Query("""
        SELECT t FROM Transaction t
        WHERE t.sourceWallet.id = :walletId OR t.destinationWallet.id = :walletId
        ORDER BY t.createdAt DESC, t.id DESC
        """)
    Page<Transaction> findByWalletId(@Param("walletId") Long walletId, Pageable pageable);

    @EntityGraph(attributePaths = {"sourceWallet", "destinationWallet"})
    @Query("""
        SELECT t FROM Transaction t
        LEFT JOIN t.sourceWallet source LEFT JOIN t.destinationWallet destination
        WHERE (t.sourceWalletId = :walletId OR t.destinationWalletId = :walletId)
        AND (:type IS NULL OR t.type = :type)
        AND (:search = '' OR LOCATE(:search, LOWER(t.transactionRef)) > 0
             OR LOCATE(:search, LOWER(COALESCE(t.description, ''))) > 0
             OR LOCATE(:search, LOWER(COALESCE(source.walletNumber, ''))) > 0
             OR LOCATE(:search, LOWER(COALESCE(destination.walletNumber, ''))) > 0)
        ORDER BY t.createdAt DESC, t.id DESC
        """)
    Page<Transaction> searchByWalletId(@Param("walletId") Long walletId,
            @Param("type") TransactionType type, @Param("search") String search, Pageable pageable);

    /**
     * Admin: get all transactions with optional filters.
     */
    Page<Transaction> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @EntityGraph(attributePaths = {"sourceWallet", "destinationWallet"})
    @Query("""
        SELECT t FROM Transaction t
        WHERE (:type IS NULL OR t.type = :type)
        AND (:status IS NULL OR t.status = :status)
        AND (CAST(:startDate AS timestamp) IS NULL OR t.createdAt >= :startDate)
        AND (CAST(:endDate AS timestamp) IS NULL OR t.createdAt <= :endDate)
        ORDER BY t.createdAt DESC, t.id DESC
        """)
    Page<Transaction> filterTransactions(
            @Param("type") TransactionType type,
            @Param("status") TransactionStatus status,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate,
            Pageable pageable
    );

    /**
     * Suspicious activity detection: count transactions by a wallet in a time window.
     */
    @Query("""
        SELECT COUNT(t) FROM Transaction t
        WHERE (t.sourceWallet.id = :walletId OR t.destinationWallet.id = :walletId)
        AND t.createdAt >= :since
        AND t.status = :status
        """)
    long countByWalletIdAndTimeSince(
            @Param("walletId") Long walletId,
            @Param("since") LocalDateTime since,
            @Param("status") TransactionStatus status
    );

    /**
     * Suspicious activity: find high-value transactions.
     */
    @EntityGraph(attributePaths = {"sourceWallet", "destinationWallet"})
    @Query("""
        SELECT t FROM Transaction t
        WHERE t.amount >= :minAmount
        AND t.createdAt >= :since
        AND t.status = 'COMPLETED'
        ORDER BY t.amount DESC
        """)
    List<Transaction> findHighValueTransactions(
            @Param("minAmount") java.math.BigDecimal minAmount,
            @Param("since") LocalDateTime since
    );

    long countByAmountGreaterThanEqualAndCreatedAtGreaterThanEqualAndStatus(
            java.math.BigDecimal amount, LocalDateTime since, TransactionStatus status);

    @Query("""
        SELECT t FROM Transaction t
        WHERE (t.sourceWallet.id = :walletId OR t.destinationWallet.id = :walletId)
        AND t.status = 'COMPLETED'
        AND t.createdAt >= :startDate
        AND t.createdAt <= :endDate
        """)
    List<Transaction> findCompletedTransactionsInPeriod(
            @Param("walletId") Long walletId,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate
    );
}
