package com.karpay.ach.service;

import com.karpay.ach.dto.CreateValidationRequest;
import com.karpay.ach.dto.ValidationResponse;
import com.karpay.ach.entity.BankAccount;
import com.karpay.ach.entity.Customer;
import com.karpay.ach.entity.Validation;
import com.karpay.ach.entity.enums.AccountStatus;
import com.karpay.ach.entity.enums.AccountType;
import com.karpay.ach.entity.enums.DocumentType;
import com.karpay.ach.entity.enums.ValidationStatus;
import com.karpay.ach.exception.DuplicateValidationException;
import com.karpay.ach.repository.BankAccountRepository;
import com.karpay.ach.repository.CustomerRepository;
import com.karpay.ach.repository.ValidationRepository;
import com.karpay.ach.service.kafka.ValidationEventProducer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("ValidationService Tests")
class ValidationServiceTest {

    @Mock private ValidationRepository validationRepository;
    @Mock private BankAccountRepository bankAccountRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private IdempotencyService idempotencyService;
    @Mock private AuditService auditService;
    @Mock private ValidationEventProducer eventProducer;

    @InjectMocks
    private ValidationService validationService;

    private CreateValidationRequest request;
    private Customer customer;
    private BankAccount bankAccount;

    @BeforeEach
    void setUp() {
        request = new CreateValidationRequest();
        request.setCustomerDocument("12345678");
        request.setBankCode("007");
        request.setAccountType(AccountType.SAVINGS);
        request.setAccountNumber("1234567890");

        customer = Customer.builder()
                .id(1L)
                .documentType(DocumentType.CC)
                .documentNumber("12345678")
                .name("Test Customer")
                .email("test@karpay.com")
                .build();

        bankAccount = BankAccount.builder()
                .id(1L)
                .customer(customer)
                .bankCode("007")
                .accountType(AccountType.SAVINGS)
                .accountNumber("1234567890")
                .status(AccountStatus.PENDING_VALIDATION)
                .build();
    }

    @Test
    @DisplayName("Debe crear validación exitosamente cuando no existe duplicado")
    void createValidation_success() {
        Validation savedValidation = Validation.builder()
                .id(100L)
                .bankAccount(bankAccount)
                .requestId(UUID.randomUUID().toString())
                .status(ValidationStatus.PENDING)
                .createdAt(OffsetDateTime.now())
                .build();

        when(idempotencyService.generateKey(anyString(), anyString(), anyString()))
                .thenReturn("idempotency:ach:abc123");
        when(idempotencyService.getExistingValidationId(anyString()))
                .thenReturn(Optional.empty());
        when(customerRepository.findByDocumentNumber("12345678"))
                .thenReturn(Optional.of(customer));
        when(bankAccountRepository.findByBankCodeAndAccountNumber("007", "1234567890"))
                .thenReturn(Optional.of(bankAccount));
        when(validationRepository.findActiveValidationForAccount(1L))
                .thenReturn(Optional.empty());
        when(validationRepository.save(any(Validation.class)))
                .thenReturn(savedValidation);

        ValidationResponse response = validationService.createValidation(request);

        assertThat(response.getValidationId()).isEqualTo("100");
        assertThat(response.getStatus()).isEqualTo("PENDING");
        verify(eventProducer).publishValidationCreated(savedValidation);
        verify(idempotencyService).storeValidationId(anyString(), eq(100L));
    }

    @Test
    @DisplayName("Debe retornar validación existente cuando Redis detecta duplicado")
    void createValidation_idempotentRedisHit() {
        Validation existingValidation = Validation.builder()
                .id(50L)
                .bankAccount(bankAccount)
                .requestId("existing-uuid")
                .status(ValidationStatus.PROCESSING)
                .createdAt(OffsetDateTime.now())
                .build();

        when(idempotencyService.generateKey(anyString(), anyString(), anyString()))
                .thenReturn("idempotency:ach:abc123");
        when(idempotencyService.getExistingValidationId(anyString()))
                .thenReturn(Optional.of(50L));
        when(validationRepository.findById(50L))
                .thenReturn(Optional.of(existingValidation));

        ValidationResponse response = validationService.createValidation(request);

        assertThat(response.getValidationId()).isEqualTo("50");
        verify(validationRepository, never()).save(any());
        verify(eventProducer, never()).publishValidationCreated(any());
    }

    @Test
    @DisplayName("Debe lanzar DuplicateValidationException cuando hay validación activa en BD")
    void createValidation_duplicateActiveInDb_throwsException() {
        Validation activeValidation = Validation.builder()
                .id(75L)
                .bankAccount(bankAccount)
                .requestId("active-uuid")
                .status(ValidationStatus.PENDING)
                .build();

        when(idempotencyService.generateKey(anyString(), anyString(), anyString()))
                .thenReturn("idempotency:ach:abc123");
        when(idempotencyService.getExistingValidationId(anyString()))
                .thenReturn(Optional.empty());
        when(customerRepository.findByDocumentNumber(anyString()))
                .thenReturn(Optional.of(customer));
        when(bankAccountRepository.findByBankCodeAndAccountNumber(anyString(), anyString()))
                .thenReturn(Optional.of(bankAccount));
        when(validationRepository.findActiveValidationForAccount(1L))
                .thenReturn(Optional.of(activeValidation));

        assertThatThrownBy(() -> validationService.createValidation(request))
                .isInstanceOf(DuplicateValidationException.class)
                .hasMessageContaining("75");
    }

    @Test
    @DisplayName("Debe actualizar estado cuando llega webhook de ACH")
    void processWebhookUpdate_success() {
        Validation validation = Validation.builder()
                .id(100L)
                .bankAccount(bankAccount)
                .requestId("uuid-1")
                .status(ValidationStatus.PROCESSING)
                .achReference("ACH123456")
                .build();

        when(validationRepository.findByAchReference("ACH123456"))
                .thenReturn(Optional.of(validation));
        when(validationRepository.save(any())).thenReturn(validation);

        validationService.processWebhookUpdate("ACH123456", ValidationStatus.APPROVED, "WEBHOOK");

        verify(bankAccountRepository).updateStatus(1L, AccountStatus.VALIDATED);
        verify(auditService).log(eq("VALIDATION"), eq(100L), eq("STATUS_UPDATED"),
                eq("PROCESSING"), eq("APPROVED"), eq("WEBHOOK"));
    }

    @Test
    @DisplayName("Debe ser idempotente cuando el estado ya es el nuevo estado")
    void processWebhookUpdate_sameStatus_noUpdate() {
        Validation validation = Validation.builder()
                .id(100L)
                .bankAccount(bankAccount)
                .requestId("uuid-1")
                .status(ValidationStatus.APPROVED)
                .achReference("ACH123456")
                .build();

        when(validationRepository.findByAchReference("ACH123456"))
                .thenReturn(Optional.of(validation));

        validationService.processWebhookUpdate("ACH123456", ValidationStatus.APPROVED, "WEBHOOK");

        verify(validationRepository, never()).save(any());
        verify(bankAccountRepository, never()).updateStatus(any(), any());
    }
}
