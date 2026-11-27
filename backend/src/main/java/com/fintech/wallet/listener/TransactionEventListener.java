package com.fintech.wallet.listener;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintech.wallet.dto.event.TransactionEvent;
import com.fintech.wallet.event.TransactionCompletedEvent;
import com.fintech.wallet.model.OutboxEvent;
import com.fintech.wallet.model.Transaction;
import com.fintech.wallet.repository.OutboxEventRepository;
import com.fintech.wallet.service.LoyaltyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class TransactionEventListener {

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;
    private final LoyaltyService loyaltyService;

    @Value("${app.kafka.enabled:true}")
    private boolean kafkaEnabled;

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void persistOutboxBeforeCommit(TransactionCompletedEvent event) {
        if (!kafkaEnabled) {
            return;
        }
        Transaction txn = event.getTransaction();
        TransactionEvent payloadEvent = toPayload(txn);
        try {
            String json = objectMapper.writeValueAsString(payloadEvent);
            outboxEventRepository.save(OutboxEvent.builder()
                    .id(UUID.randomUUID())
                    .aggregateType("TRANSACTION")
                    .aggregateId(txn.getTransactionRef())
                    .eventType("TRANSACTION_COMPLETED")
                    .payload(json)
                    .status("PENDING")
                    .createdAt(Instant.now())
                    .build());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize TransactionEvent for outbox", e);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleDirectFallbackAfterCommit(TransactionCompletedEvent event) {
        if (kafkaEnabled) {
            return;
        }
        Transaction txn = event.getTransaction();
        try {
            loyaltyService.rewardPointsForTransaction(toPayload(txn));
        } catch (RuntimeException error) {
            log.error("Failed to award loyalty points for committed transaction {}", txn.getTransactionRef(), error);
        }
    }

    private TransactionEvent toPayload(Transaction txn) {
        return TransactionEvent.builder()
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
    }
}
