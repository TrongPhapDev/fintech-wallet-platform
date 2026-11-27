package com.fintech.wallet.service;

import com.fintech.wallet.dto.event.TransactionEvent;
import com.fintech.wallet.enums.TransactionStatus;
import com.fintech.wallet.enums.TransactionType;
import com.fintech.wallet.model.LoyaltyPoints;
import com.fintech.wallet.repository.LoyaltyPointLedgerRepository;
import com.fintech.wallet.repository.LoyaltyPointsRepository;
import com.fintech.wallet.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
@Slf4j
public class LoyaltyService {

    private final LoyaltyPointsRepository loyaltyPointsRepository;
    private final LoyaltyPointLedgerRepository loyaltyPointLedgerRepository;
    private final WalletRepository walletRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void rewardPointsForTransaction(TransactionEvent event) {
        if (event.getStatus() != TransactionStatus.COMPLETED || event.getTransactionRef() == null) {
            return;
        }
        if (event.getType() == TransactionType.SAVINGS_DEPOSIT
                || event.getType() == TransactionType.SAVINGS_WITHDRAWAL) {
            return;
        }
        String walletNumber = event.getType() == TransactionType.DEPOSIT
                ? event.getDestinationWalletNumber()
                : event.getSourceWalletNumber();
        BigDecimal amount = event.getAmount();
        if (walletNumber == null || amount == null) {
            return;
        }

        walletRepository.findUserIdByWalletNumber(walletNumber).ifPresent(userId -> {
            long pointsToReward = Math.max(1L, amount.longValue());

            int inserted = loyaltyPointLedgerRepository.insertIfAbsent(
                    userId,
                    event.getTransactionRef(),
                    pointsToReward,
                    event.getType().name()
            );
            if (inserted == 0) {
                log.debug("[LOYALTY SERVICE] Duplicate reward ignored for ref={}", event.getTransactionRef());
                return;
            }

            loyaltyPointsRepository.incrementPoints(userId, pointsToReward);
            log.info("[LOYALTY SERVICE] Rewarded {} points to userId={} (wallet={}, ref={})",
                    pointsToReward, userId, walletNumber, event.getTransactionRef());
        });
    }

    @Transactional(readOnly = true)
    public Long getPointsByUserId(Long userId) {
        return loyaltyPointsRepository.findByUserId(userId)
                .map(LoyaltyPoints::getPoints)
                .orElse(0L);
    }
}
