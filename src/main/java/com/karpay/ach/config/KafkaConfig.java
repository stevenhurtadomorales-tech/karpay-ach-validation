package com.karpay.ach.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.support.converter.RecordMessageConverter;
import org.springframework.kafka.support.converter.StringJsonMessageConverter;

@Configuration
public class KafkaConfig {

    // Publicado por este servicio → consumido por karpay-ach-processor
    public static final String TOPIC_VALIDATION_CREATED = "ach.validation.created";

    @Bean
    public NewTopic validationCreatedTopic() {
        return TopicBuilder.name(TOPIC_VALIDATION_CREATED)
                .partitions(3)
                .replicas(1)
                .build();
    }

    /**
     * StringJsonMessageConverter permite deserializar el payload JSON al tipo
     * del parámetro @Payload del listener sin depender de type headers.
     * Esencial para comunicación cross-service donde los paquetes Java difieren.
     */
    @Bean
    public RecordMessageConverter converter() {
        return new StringJsonMessageConverter();
    }
}
