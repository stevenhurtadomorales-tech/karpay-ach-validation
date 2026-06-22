package com.karpay.ach.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "Payload del webhook enviado por ACH para notificar el resultado")
public class AchWebhookRequest {

    @NotBlank(message = "La referencia ACH es requerida")
    @Schema(description = "Referencia única de la transacción ACH", example = "ACH123456")
    private String reference;

    @NotBlank(message = "El estado es requerido")
    @Schema(description = "Estado reportado por ACH: APPROVED o REJECTED", example = "APPROVED")
    private String status;

    @Schema(description = "Mensaje descriptivo adicional", example = "Cuenta verificada exitosamente")
    private String message;
}
