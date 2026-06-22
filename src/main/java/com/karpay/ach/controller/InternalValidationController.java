package com.karpay.ach.controller;

import com.karpay.ach.dto.AchSubmissionRequest;
import com.karpay.ach.service.ValidationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/validations")
@RequiredArgsConstructor
@Slf4j
public class InternalValidationController {

    private final ValidationService validationService;

    /**
     * Recibe el resultado de karpay-ach-processor tras enviar la solicitud al ACH externo.
     *
     * NOTA: Este endpoint es de uso interno entre microservicios. En producción debe estar
     * protegido a nivel de red (VPC, service mesh) o con un header X-Internal-Api-Key.
     *
     * status=PROCESSING → el ACH aceptó la solicitud y asignó la referencia
     * status=FAILED     → el ACH no estuvo disponible (circuit breaker abierto)
     */
    @PutMapping("/{id}/submission")
    public ResponseEntity<Void> updateAchSubmission(
            @PathVariable Long id,
            @RequestBody AchSubmissionRequest request) {

        log.info("Internal: ACH submission result for validation {}: status={} reference={}",
                id, request.getStatus(), request.getAchReference());

        validationService.processAchSubmission(id, request);
        return ResponseEntity.noContent().build();
    }
}
