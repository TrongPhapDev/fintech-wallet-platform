package com.fintech.wallet.listener;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintech.wallet.config.KafkaConfig;
import com.fintech.wallet.dto.event.TransactionEvent;
import com.fintech.wallet.model.OutboxEvent;
import com.fintech.wallet.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(name = "app.kafka.enabled", matchIfMissing = true)
public class OutboxPublisher {

    private static final int BATCH_SIZE = 100;
    private static final int MAX_RETRIES = 5;

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, TransactionEvent> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @Scheduled(fixedDelay = 2000)
    @Transactional
    public void publishPendingEvents() {
        List<OutboxEvent> pending = outboxEventRepository.claimPendingBatch(BATCH_SIZE);
        for (OutboxEvent outbox : pending) {
            try {
                TransactionEvent event = objectMapper.readValue(outbox.getPayload(), TransactionEvent.class);
                kafkaTemplate.send(KafkaConfig.TOPIC_TRANSACTION_EVENTS, outbox.getAggregateId(), event)
                        .get(5, TimeUnit.SECONDS);
                outbox.setStatus("PUBLISHED");
                outbox.setPublishedAt(Instant.now());
            } catch (Exception e) {
                int attempts = outbox.getRetryCount() + 1;
                outbox.setRetryCount(attempts);
                if (attempts >= MAX_RETRIES) {
                    outbox.setStatus("FAILED");
                }
                log.error("Failed to publish outbox event {} (attempt {}/{}): {}",
                        outbox.getId(), attempts, MAX_RETRIES, e.getMessage());
            }
            outboxEventRepository.save(outbox);
        }
    }
}
