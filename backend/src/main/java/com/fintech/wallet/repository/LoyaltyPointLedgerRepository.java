package com.fintech.wallet.repository;

import com.fintech.wallet.model.LoyaltyPointLedger;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface LoyaltyPointLedgerRepository extends JpaRepository<LoyaltyPointLedger, Long> {

    boolean existsByTransactionRef(String transactionRef);

    @Modifying
    @Query(value = """
        INSERT INTO loyalty_point_ledger (user_id, transaction_ref, points_delta, reason, created_at)
        VALUES (:userId, :transactionRef, :pointsDelta, :reason, CURRENT_TIMESTAMP)
        ON CONFLICT (transaction_ref) DO NOTHING
        """, nativeQuery = true)
    int insertIfAbsent(
            @Param("userId") Long userId,
            @Param("transactionRef") String transactionRef,
            @Param("pointsDelta") long pointsDelta,
            @Param("reason") String reason
    );
}
