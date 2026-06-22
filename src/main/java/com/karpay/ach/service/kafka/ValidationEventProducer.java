package com.karpay.ach.service.kafka;

import com.karpay.ach.config.KafkaConfig;
import com.karpay.ach.dto.ValidationEvent;
import com.karpay.ach.entity.Validation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;

@Service
@RequiredArgsConstructor
@Slf4j
public class ValidationEventProducer {

    private final KafkaTemplate<String, ValidationEvent> kafkaTemplate;

    public void publishValidationCreated(Validation validation) {
        ValidationEvent event = ValidationEvent.builder()
                .validationId(validation.getId())
                .accountId(validation.getBankAccount().getId())
                .bankCode(validation.getBankAccount().getBankCode())
                .accountType(validation.getBankAccount().getAccountType().name())
                .accountNumber(validation.getBankAccount().getAccountNumber())
                .customerDocument(validation.getBankAccount().getCustomer().getDocumentNumber())
                .eventType("VALIDATION_CREATED")
                .build();

        CompletableFuture<SendResult<String, ValidationEvent>> future =
                kafkaTemplate.send(KafkaConfig.TOPIC_VALIDATION_CREATED,
                        validation.getId().toString(), event);

        future.whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("Failed to publish validation event for id {}: {}", validation.getId(), ex.getMessage());
            } else {
                log.debug("Published validation event {} to partition {}",
                        validation.getId(), result.getRecordMetadata().partition());
            }
        });
    }
}
