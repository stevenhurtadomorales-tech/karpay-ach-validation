package com.karpay.ach.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Respuesta con el estado de la validación")
public class ValidationResponse {

    @Schema(description = "Identificador de la validación", example = "123")
    private String validationId;

    @Schema(description = "Estado actual", example = "PENDING")
    private String status;

    @Schema(description = "ID de request (idempotency key)", example = "uuid-v4")
    private String requestId;

    @Schema(description = "Referencia ACH asignada por la red", example = "ACH123456")
    private String achReference;

    @Schema(description = "Fecha de creación")
    private OffsetDateTime createdAt;

    @Schema(description = "Fecha de última actualización")
    private OffsetDateTime updatedAt;
}
