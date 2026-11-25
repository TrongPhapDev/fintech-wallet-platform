package com.fintech.wallet.listener;

import com.fintech.wallet.config.KafkaConfig;
import com.fintech.wallet.dto.event.TransactionEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Component;
import lombok.RequiredArgsConstructor;
import com.fintech.wallet.service.LoyaltyService;

@Component
@Slf4j
@RequiredArgsConstructor
public class KafkaTransactionListener {

    private final LoyaltyService loyaltyService;

    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 2000)
    )
    @KafkaListener(topics = KafkaConfig.TOPIC_TRANSACTION_EVENTS, groupId = "fintech-wallet-group")
    public void consumeTransactionEvent(TransactionEvent event) {
        log.info("🔔 [NOTIFICATION SERVICE] Async event received from Kafka! Ref: {}", event.getTransactionRef());
        log.info("   -> Type: {}, Status: {}, Amount: {} {}", 
                event.getType(), event.getStatus(), event.getAmount(), event.getCurrency());
        
        if (event.getSourceWalletNumber() != null) {
            log.info("   -> Debited source wallet: {}", event.getSourceWalletNumber());
        }
        if (event.getDestinationWalletNumber() != null) {
            log.info("   -> Credited destination wallet: {}", event.getDestinationWalletNumber());
        }
        log.info("   -> Description: \"{}\" | Time: {}", event.getDescription(), event.getTimestamp());

        // Simulate processing failure if description contains "fail" or "error"
        if (event.getDescription() != null && (event.getDescription().toLowerCase().contains("fail") 
                || event.getDescription().toLowerCase().contains("error"))) {
            log.warn("⚠️ [NOTIFICATION SERVICE] Simulated processing failure for ref: {}", event.getTransactionRef());
            throw new RuntimeException("Simulated processing failure for testing retry mechanism");
        }

        // Here we simulate downstream operations like:
        // - Sending SMS / push notifications / emails to users
        // - Triggering external fraud detection analysis
        log.info("🔔 [NOTIFICATION SERVICE] Downstream processing complete for ref: {}", event.getTransactionRef());

        // Reward points asynchronously from event handler
        if (event.getStatus() == com.fintech.wallet.enums.TransactionStatus.COMPLETED) {
            String walletToReward = event.getType() == com.fintech.wallet.enums.TransactionType.DEPOSIT 
                    ? event.getDestinationWalletNumber() 
                    : event.getSourceWalletNumber();
            if (walletToReward != null) {
                loyaltyService.rewardPointsForTransaction(walletToReward, event.getAmount());
            }
        }
    }

    @DltHandler
    public void handleDlt(TransactionEvent event, @Header(KafkaHeaders.RECEIVED_TOPIC) String topic) {
        log.error("❌ [NOTIFICATION SERVICE] Event sent to DLT (Dead Letter Topic): {} for txn ref: {}", 
                topic, event.getTransactionRef());
    }
}
