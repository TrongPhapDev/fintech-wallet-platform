package com.fintech.wallet.repository;

import com.fintech.wallet.model.LoyaltyPoints;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface LoyaltyPointsRepository extends JpaRepository<LoyaltyPoints, Long> {
    Optional<LoyaltyPoints> findByUserId(Long userId);

    @Modifying
    @Query(value = """
        INSERT INTO loyalty_points (user_id, points, updated_at)
        VALUES (:userId, :delta, CURRENT_TIMESTAMP)
        ON CONFLICT (user_id)
        DO UPDATE SET points = loyalty_points.points + EXCLUDED.points,
                      updated_at = CURRENT_TIMESTAMP
        """, nativeQuery = true)
    void incrementPoints(@Param("userId") Long userId, @Param("delta") long delta);
}
