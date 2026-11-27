package com.fintech.wallet.repository;

import com.fintech.wallet.model.SavingsPocket;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface SavingsPocketRepository extends JpaRepository<SavingsPocket, Long> {
    Optional<SavingsPocket> findByUserId(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM SavingsPocket s WHERE s.id = :id")
    Optional<SavingsPocket> findByIdForUpdate(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM SavingsPocket s WHERE s.user.id = :userId")
    Optional<SavingsPocket> findByUserIdForUpdate(@org.springframework.data.repository.query.Param("userId") Long userId);

    @Modifying
    @Query(value = """
        UPDATE savings_pockets
        SET balance = balance + round(balance * 0.0001, 4), updated_at = CURRENT_TIMESTAMP
        WHERE id IN (
            SELECT id FROM savings_pockets
            WHERE round(balance * 0.0001, 4) > 0
              AND updated_at < CURRENT_TIMESTAMP - INTERVAL '55 seconds'
            ORDER BY id
            LIMIT :batchSize
            FOR UPDATE SKIP LOCKED
        )
        """, nativeQuery = true)
    int creditDemoInterestBatch(@org.springframework.data.repository.query.Param("batchSize") int batchSize);
}
