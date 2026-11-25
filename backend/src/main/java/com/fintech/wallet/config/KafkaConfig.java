package com.fintech.wallet.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
@ConditionalOnProperty(name = "app.kafka.enabled", matchIfMissing = true)
public class KafkaConfig {

    public static final String TOPIC_TRANSACTION_EVENTS = "transaction-events";

    @Bean
    public NewTopic transactionEventsTopic() {
        return TopicBuilder.name(TOPIC_TRANSACTION_EVENTS)
                .partitions(3)
                .replicas(1)
                .build();
    }
}
