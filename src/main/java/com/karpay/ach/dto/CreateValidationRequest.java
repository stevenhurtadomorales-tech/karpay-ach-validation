package com.karpay.ach.dto;

import com.karpay.ach.entity.enums.AccountType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "Solicitud de validación de cuenta bancaria ACH")
public class CreateValidationRequest {

    @NotBlank(message = "El documento del cliente es requerido")
    @Size(min = 5, max = 20, message = "El documento debe tener entre 5 y 20 caracteres")
    @Pattern(regexp = "^[0-9]+$", message = "El documento solo debe contener números")
    @Schema(description = "Número de documento del cliente", example = "12345678")
    private String customerDocument;

    @NotBlank(message = "El código del banco es requerido")
    @Size(min = 3, max = 10, message = "El código del banco debe tener entre 3 y 10 caracteres")
    @Schema(description = "Código del banco", example = "007")
    private String bankCode;

    @NotNull(message = "El tipo de cuenta es requerido")
    @Schema(description = "Tipo de cuenta bancaria", example = "SAVINGS")
    private AccountType accountType;

    @NotBlank(message = "El número de cuenta es requerido")
    @Size(min = 5, max = 30, message = "El número de cuenta debe tener entre 5 y 30 caracteres")
    @Pattern(regexp = "^[0-9]+$", message = "El número de cuenta solo debe contener números")
    @Schema(description = "Número de cuenta bancaria", example = "1234567890")
    private String accountNumber;
}
