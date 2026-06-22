package com.karpay.ach.controller;

import com.karpay.ach.dto.AchWebhookRequest;
import com.karpay.ach.entity.enums.ValidationStatus;
import com.karpay.ach.exception.ValidationNotFoundException;
import com.karpay.ach.service.IdempotencyService;
import com.karpay.ach.service.ValidationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/webhooks")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Webhooks", description = "Endpoints para recepción de notificaciones asíncronas de ACH")
public class WebhookController {

    private final ValidationService validationService;
    private final IdempotencyService idempotencyService;

    /**
     * Recibe notificaciones asíncronas de ACH con el resultado final de la validación.
     *
     * Garantías de idempotencia:
     *  1. Redis: detecta re-entregas dentro de 5 minutos
     *  2. Servicio: no actualiza si ya está en el estado final
     */
    @PostMapping("/ach")
    @Operation(
        summary = "Webhook ACH",
        description = "Notificación de resultado de validación enviada por la red ACH. Idempotente."
    )
    public ResponseEntity<Map<String, String>> handleAchWebhook(
            @Valid @RequestBody AchWebhookRequest request) {

        log.info("Received ACH webhook: reference={} status={}", request.getReference(), request.getStatus());

        // Capa 1: idempotencia Redis — evitar doble procesamiento
        if (idempotencyService.isWebhookAlreadyProcessed(request.getReference())) {
            log.info("Webhook already processed for reference {}", request.getReference());
            return ResponseEntity.ok(Map.of(
                    "message", "Evento ya procesado",
                    "reference", request.getReference()
            ));
        }

        // Capa 2: mapear status ACH → ValidationStatus interno
        ValidationStatus newStatus = mapAchStatus(request.getStatus());

        try {
            validationService.processWebhookUpdate(request.getReference(), newStatus, "ACH_WEBHOOK");
            idempotencyService.markWebhookProcessed(request.getReference());

            return ResponseEntity.ok(Map.of(
                    "message", "Webhook procesado exitosamente",
                    "reference", request.getReference(),
                    "newStatus", newStatus.name()
            ));
        } catch (ValidationNotFoundException e) {
            log.warn("Webhook received for unknown reference: {}", request.getReference());
            // Retornamos 200 para que ACH no reintente indefinidamente
            return ResponseEntity.ok(Map.of(
                    "message", "Referencia no encontrada, evento ignorado",
                    "reference", request.getReference()
            ));
        }
    }

    private ValidationStatus mapAchStatus(String achStatus) {
        return switch (achStatus.toUpperCase()) {
            case "APPROVED", "VALIDATED", "SUCCESS" -> ValidationStatus.APPROVED;
            case "REJECTED", "FAILED", "ERROR"       -> ValidationStatus.REJECTED;
            default -> {
                log.warn("Unknown ACH status '{}', mapping to FAILED", achStatus);
                yield ValidationStatus.FAILED;
            }
        };
    }
}
