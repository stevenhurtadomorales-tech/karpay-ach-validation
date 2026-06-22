package com.karpay.ach.controller;

import com.karpay.ach.dto.CreateValidationRequest;
import com.karpay.ach.dto.ValidationResponse;
import com.karpay.ach.service.ValidationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/validations")
@RequiredArgsConstructor
@Tag(name = "Validaciones", description = "Gestión de validaciones de cuentas bancarias ACH")
public class ValidationController {

    private final ValidationService validationService;

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'FINTECH')")
    @Operation(
        summary = "Crear validación ACH",
        description = "Inicia el proceso de validación de una cuenta bancaria. Idempotente dentro de 2 minutos.",
        responses = {
            @ApiResponse(responseCode = "201", description = "Validación creada exitosamente"),
            @ApiResponse(responseCode = "400", description = "Parámetros inválidos"),
            @ApiResponse(responseCode = "409", description = "Validación activa ya existe para esta cuenta"),
            @ApiResponse(responseCode = "401", description = "No autenticado"),
            @ApiResponse(responseCode = "403", description = "Sin permisos")
        }
    )
    public ResponseEntity<ValidationResponse> createValidation(
            @Valid @RequestBody CreateValidationRequest request) {
        ValidationResponse response = validationService.createValidation(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'FINTECH', 'AUDITOR')")
    @Operation(
        summary = "Consultar estado de validación",
        responses = {
            @ApiResponse(responseCode = "200", description = "Validación encontrada"),
            @ApiResponse(responseCode = "404", description = "Validación no encontrada"),
            @ApiResponse(responseCode = "401", description = "No autenticado")
        }
    )
    public ResponseEntity<ValidationResponse> getValidation(@PathVariable Long id) {
        return ResponseEntity.ok(validationService.getValidation(id));
    }
}
