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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    interface MonthlyTotalProjection {
        Integer getMonthNum();
        BigDecimal getTotalAmount();
    }

    Optional<Transaction> findByIdempotencyKey(String idempotencyKey);

    @EntityGraph(attributePaths = {"sourceWallet", "sourceWallet.user", "destinationWallet", "destinationWallet.user"})
    Optional<Transaction> findByTransactionRef(String transactionRef);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Transaction t WHERE t.id = :id")
    Optional<Transaction> findByIdForPaymentUpdate(@Param("id") Long id);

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
            @Param("startDate") Instant startDate,
            @Param("endDate") Instant endDate,
            Pageable pageable
    );

    @Query("""
        SELECT COUNT(t) FROM Transaction t
        WHERE (t.sourceWallet.id = :walletId OR t.destinationWallet.id = :walletId)
        AND t.createdAt >= :since
        AND t.status = :status
        """)
    long countByWalletIdAndTimeSince(
            @Param("walletId") Long walletId,
            @Param("since") Instant since,
            @Param("status") TransactionStatus status
    );

    @EntityGraph(attributePaths = {"sourceWallet", "destinationWallet"})
    @Query("""
        SELECT t FROM Transaction t
        WHERE t.amount >= :minAmount
        AND t.createdAt >= :since
        AND t.status = 'COMPLETED'
        ORDER BY t.amount DESC, t.createdAt DESC
        """)
    Page<Transaction> findHighValueTransactions(
            @Param("minAmount") BigDecimal minAmount,
            @Param("since") Instant since,
            Pageable pageable
    );

    long countByAmountGreaterThanEqualAndCreatedAtGreaterThanEqualAndStatus(
            BigDecimal amount, Instant since, TransactionStatus status);

    @Query(value = """
        SELECT EXTRACT(MONTH FROM created_at AT TIME ZONE 'UTC')::INT AS monthNum,
               COALESCE(SUM(amount), 0) AS totalAmount
        FROM transactions
        WHERE (source_wallet_id = :walletId OR destination_wallet_id = :walletId)
          AND status = 'COMPLETED'
          AND created_at >= :startDate
          AND created_at < :endDate
        GROUP BY 1
        """, nativeQuery = true)
    List<MonthlyTotalProjection> sumCompletedAmountByMonth(
            @Param("walletId") Long walletId,
            @Param("startDate") Instant startDate,
            @Param("endDate") Instant endDate
    );
}
