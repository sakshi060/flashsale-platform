package com.sakshi.flashsale.outbox;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

import tools.jackson.core.JacksonException;

@Configuration
public class KafkaConfig {

    // Created at startup if missing. 3 partitions: up to 3 consumers in a group can share the work.
    @Bean
    public NewTopic orderPlacedTopic() {
        return TopicBuilder.name(KafkaTopics.ORDER_PLACED).partitions(3).replicas(1).build();
    }

    // Same partition count, so a failed record can keep its partition number in the DLT
    @Bean
    public NewTopic orderPlacedDeadLetterTopic() {
        return TopicBuilder.name(KafkaTopics.ORDER_PLACED_DLT).partitions(3).replicas(1).build();
    }

    // Boot plugs this into every @KafkaListener: 3 retries 1 s apart, then park the record in the DLT
    @Bean
    public DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafkaTemplate) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate,
                (record, exception) -> new TopicPartition(KafkaTopics.ORDER_PLACED_DLT, record.partition()));
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 3));
        handler.addNotRetryableExceptions(JacksonException.class);     // broken JSON won't fix itself: DLT at once
        return handler;
    }
}