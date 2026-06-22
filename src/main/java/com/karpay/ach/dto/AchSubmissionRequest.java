package com.karpay.ach.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Cuerpo del request que envía karpay-ach-processor al endpoint interno
 * PUT /internal/validations/{id}/submission cuando el ACH acepta (o rechaza) la solicitud.
 *
 * status: PROCESSING → ACH aceptó, achReference disponible
 *         FAILED     → ACH no disponible o error irrecuperable
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AchSubmissionRequest {
    private String achReference;
    private String status;
    private String errorMessage;
}
