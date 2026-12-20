package com.fintech.wallet.listener;

import com.fintech.wallet.dto.event.TransactionEvent;
import com.fintech.wallet.event.TransactionCompletedEvent;
import com.fintech.wallet.model.Transaction;
import com.fintech.wallet.service.LoyaltyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;

@Component
@RequiredArgsConstructor
@Slf4j
public class TransactionEventListener {

    private final LoyaltyService loyaltyService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleTransactionCompleted(TransactionCompletedEvent event) {
        Transaction txn = event.getTransaction();
        TransactionEvent payload = TransactionEvent.builder()
                .transactionRef(txn.getTransactionRef())
                .type(txn.getType())
                .status(txn.getStatus())
                .amount(txn.getAmount())
                .currency(txn.getCurrency())
                .sourceWalletNumber(txn.getSourceWallet() != null ? txn.getSourceWallet().getWalletNumber() : null)
                .destinationWalletNumber(txn.getDestinationWallet() != null ? txn.getDestinationWallet().getWalletNumber() : null)
                .description(txn.getDescription())
                .timestamp(txn.getCreatedAt() != null ? txn.getCreatedAt() : Instant.now())
                .build();

        try {
            loyaltyService.rewardPointsForTransaction(payload);
        } catch (RuntimeException error) {
            log.error("Failed to award loyalty points for committed transaction {}", txn.getTransactionRef(), error);
        }
    }
}
