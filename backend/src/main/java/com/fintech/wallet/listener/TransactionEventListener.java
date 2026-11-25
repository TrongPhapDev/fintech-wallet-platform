package com.fintech.wallet.listener;

import com.fintech.wallet.config.KafkaConfig;
import com.fintech.wallet.dto.event.TransactionEvent;
import com.fintech.wallet.event.TransactionCompletedEvent;
import com.fintech.wallet.model.Transaction;
import com.fintech.wallet.service.LoyaltyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
@Slf4j
public class TransactionEventListener {

    private final KafkaTemplate<String, TransactionEvent> kafkaTemplate;
    private final LoyaltyService loyaltyService;

    @Value("${app.kafka.enabled:true}")
    private boolean kafkaEnabled;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleTransactionCompletedEvent(TransactionCompletedEvent event) {
        Transaction txn = event.getTransaction();
        TransactionEvent kafkaEvent = TransactionEvent.builder()
                .transactionRef(txn.getTransactionRef())
                .type(txn.getType())
                .status(txn.getStatus())
                .amount(txn.getAmount())
                .currency(txn.getCurrency())
                .sourceWalletNumber(txn.getSourceWallet() != null ? txn.getSourceWallet().getWalletNumber() : null)
                .destinationWalletNumber(txn.getDestinationWallet() != null ? txn.getDestinationWallet().getWalletNumber() : null)
                .description(txn.getDescription())
                .timestamp(txn.getCreatedAt() != null ? txn.getCreatedAt() : LocalDateTime.now())
                .build();

        if (!kafkaEnabled) {
            try {
                loyaltyService.rewardPointsForTransaction(kafkaEvent);
            } catch (RuntimeException error) {
                log.error("Failed to award loyalty points for committed transaction {}", txn.getTransactionRef(), error);
            }
            return;
        }

        try {
            kafkaTemplate.send(
                    KafkaConfig.TOPIC_TRANSACTION_EVENTS,
                    txn.getTransactionRef(),
                    kafkaEvent
            );
            log.info("Successfully published transaction event to Kafka for ref: {}", txn.getTransactionRef());
        } catch (Exception e) {
            log.error("Failed to publish transaction event to Kafka for ref: {}", txn.getTransactionRef(), e);
        }
    }
}
