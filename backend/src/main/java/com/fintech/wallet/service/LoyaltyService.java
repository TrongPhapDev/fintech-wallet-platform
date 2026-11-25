package com.fintech.wallet.service;

import com.fintech.wallet.model.LoyaltyPoints;
import com.fintech.wallet.repository.LoyaltyPointsRepository;
import com.fintech.wallet.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class LoyaltyService {

    private final LoyaltyPointsRepository loyaltyPointsRepository;
    private final WalletRepository walletRepository;

    /**
     * Rewards 1% of transaction amount in points.
     */
    @Transactional
    public void rewardPointsForTransaction(String walletNumber, BigDecimal amount) {
        if (walletNumber == null || amount == null) return;

        walletRepository.findByWalletNumber(walletNumber).ifPresent(wallet -> {
            long pointsToReward = amount.longValue();
            if (pointsToReward <= 0) {
                pointsToReward = 1; // Reward at least 1 point
            }

            LoyaltyPoints loyalty = loyaltyPointsRepository.findByUserId(wallet.getUser().getId())
                    .orElseGet(() -> LoyaltyPoints.builder()
                            .user(wallet.getUser())
                            .points(0L)
                            .build());

            loyalty.setPoints(loyalty.getPoints() + pointsToReward);
            loyalty.setUpdatedAt(LocalDateTime.now());
            loyaltyPointsRepository.save(loyalty);

            log.info("🏆 [LOYALTY SERVICE] Rewarded {} points to {} (wallet={})",
                    pointsToReward, wallet.getUser().getFullName(), walletNumber);
        });
    }

    @Transactional(readOnly = true)
    public Long getPointsByUserId(Long userId) {
        return loyaltyPointsRepository.findByUserId(userId)
                .map(LoyaltyPoints::getPoints)
                .orElse(0L);
    }
}
