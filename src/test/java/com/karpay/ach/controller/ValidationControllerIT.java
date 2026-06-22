package com.karpay.ach.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.karpay.ach.dto.CreateValidationRequest;
import com.karpay.ach.dto.ValidationResponse;
import com.karpay.ach.entity.enums.AccountType;
import com.karpay.ach.entity.enums.ValidationStatus;
import com.karpay.ach.exception.DuplicateValidationException;
import com.karpay.ach.exception.ValidationNotFoundException;
import com.karpay.ach.service.ValidationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ValidationController.class)
@DisplayName("ValidationController Integration Tests")
class ValidationControllerIT {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockBean private ValidationService validationService;

    private CreateValidationRequest validRequest() {
        CreateValidationRequest req = new CreateValidationRequest();
        req.setCustomerDocument("12345678");
        req.setBankCode("007");
        req.setAccountType(AccountType.SAVINGS);
        req.setAccountNumber("1234567890");
        return req;
    }

    @Test
    @WithMockUser(roles = "FINTECH")
    @DisplayName("POST /api/v1/validations retorna 201 cuando la solicitud es válida")
    void createValidation_returns201() throws Exception {
        ValidationResponse response = ValidationResponse.builder()
                .validationId("123")
                .status(ValidationStatus.PENDING.name())
                .requestId("uuid-1")
                .createdAt(OffsetDateTime.now())
                .build();

        when(validationService.createValidation(any())).thenReturn(response);

        mockMvc.perform(post("/api/v1/validations")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.validationId").value("123"))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    @WithMockUser(roles = "FINTECH")
    @DisplayName("POST /api/v1/validations retorna 400 cuando el documento es inválido")
    void createValidation_invalidDocument_returns400() throws Exception {
        CreateValidationRequest req = validRequest();
        req.setCustomerDocument("abc"); // non-numeric

        mockMvc.perform(post("/api/v1/validations")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors").isArray());
    }

    @Test
    @WithMockUser(roles = "FINTECH")
    @DisplayName("POST /api/v1/validations retorna 409 cuando ya existe validación activa")
    void createValidation_duplicate_returns409() throws Exception {
        when(validationService.createValidation(any()))
                .thenThrow(new DuplicateValidationException("Validación activa existente. ID: 50", 50L));

        mockMvc.perform(post("/api/v1/validations")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isConflict());
    }

    @Test
    @WithMockUser(roles = "AUDITOR")
    @DisplayName("GET /api/v1/validations/{id} retorna 200 con datos de validación")
    void getValidation_returns200() throws Exception {
        ValidationResponse response = ValidationResponse.builder()
                .validationId("123")
                .status(ValidationStatus.APPROVED.name())
                .achReference("ACH123456")
                .createdAt(OffsetDateTime.now())
                .build();

        when(validationService.getValidation(123L)).thenReturn(response);

        mockMvc.perform(get("/api/v1/validations/123"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.validationId").value("123"))
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.achReference").value("ACH123456"));
    }

    @Test
    @WithMockUser(roles = "AUDITOR")
    @DisplayName("GET /api/v1/validations/{id} retorna 404 cuando no existe")
    void getValidation_notFound_returns404() throws Exception {
        when(validationService.getValidation(999L))
                .thenThrow(new ValidationNotFoundException("Validación no encontrada: 999"));

        mockMvc.perform(get("/api/v1/validations/999"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("POST /api/v1/validations retorna 401 sin autenticación")
    void createValidation_unauthenticated_returns401() throws Exception {
        mockMvc.perform(post("/api/v1/validations")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "AUDITOR")
    @DisplayName("POST /api/v1/validations retorna 403 para rol AUDITOR")
    void createValidation_auditorRole_returns403() throws Exception {
        mockMvc.perform(post("/api/v1/validations")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isForbidden());
    }
}
