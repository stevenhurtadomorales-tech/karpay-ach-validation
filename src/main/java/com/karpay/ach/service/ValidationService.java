package com.karpay.ach.service;

import com.karpay.ach.dto.AchSubmissionRequest;
import com.karpay.ach.dto.CreateValidationRequest;
import com.karpay.ach.dto.ValidationResponse;
import com.karpay.ach.entity.BankAccount;
import com.karpay.ach.entity.Customer;
import com.karpay.ach.entity.Validation;
import com.karpay.ach.entity.enums.AccountStatus;
import com.karpay.ach.entity.enums.DocumentType;
import com.karpay.ach.entity.enums.ValidationStatus;
import com.karpay.ach.exception.DuplicateValidationException;
import com.karpay.ach.exception.ValidationNotFoundException;
import com.karpay.ach.repository.BankAccountRepository;
import com.karpay.ach.repository.CustomerRepository;
import com.karpay.ach.repository.ValidationRepository;
import com.karpay.ach.service.kafka.ValidationEventProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ValidationService {

    private final ValidationRepository validationRepository;
    private final BankAccountRepository bankAccountRepository;
    private final CustomerRepository customerRepository;
    private final IdempotencyService idempotencyService;
    private final AuditService auditService;
    private final ValidationEventProducer eventProducer;

    /**
     * Crea una nueva validación ACH para una cuenta bancaria.
     *
     * Flujo de idempotencia (dos capas):
     *  1. Redis: detecta requests repetidos dentro del TTL (120s por defecto)
     *  2. Base de datos: unique constraint en request_id + validación activa por cuenta
     */
    @Transactional
    public ValidationResponse createValidation(CreateValidationRequest request) {
        // --- Capa 1: Redis idempotency ---
        String idempotencyKey = idempotencyService.generateKey(
                request.getCustomerDocument(),
                request.getBankCode(),
                request.getAccountNumber()
        );

        Optional<Long> cached = idempotencyService.getExistingValidationId(idempotencyKey);
        if (cached.isPresent()) {
            log.info("Idempotent request: returning existing validation {}", cached.get());
            return getValidation(cached.get());
        }

        // --- Buscar o crear customer ---
        Customer customer = customerRepository
                .findByDocumentNumber(request.getCustomerDocument())
                .orElseGet(() -> customerRepository.save(Customer.builder()
                        .documentType(DocumentType.CC)
                        .documentNumber(request.getCustomerDocument())
                        .name("Pendiente verificación KYC")
                        .email("noreply@karpay.com")
                        .build()));

        // --- Buscar o crear bank account ---
        BankAccount bankAccount = bankAccountRepository
                .findByBankCodeAndAccountNumber(request.getBankCode(), request.getAccountNumber())
                .orElseGet(() -> bankAccountRepository.save(BankAccount.builder()
                        .customer(customer)
                        .bankCode(request.getBankCode())
                        .accountType(request.getAccountType())
                        .accountNumber(request.getAccountNumber())
                        .status(AccountStatus.PENDING_VALIDATION)
                        .build()));

        // --- Capa 2: DB idempotency — evitar validaciones activas duplicadas ---
        Optional<Validation> activeValidation =
                validationRepository.findActiveValidationForAccount(bankAccount.getId());

        if (activeValidation.isPresent()) {
            Long existingId = activeValidation.get().getId();
            idempotencyService.storeValidationId(idempotencyKey, existingId);
            log.warn("Active validation {} already exists for account {}", existingId, bankAccount.getId());
            throw new DuplicateValidationException(
                    "Ya existe una validación activa para esta cuenta. ID: " + existingId,
                    existingId
            );
        }

        // --- Crear validación ---
        Validation validation = validationRepository.save(Validation.builder()
                .bankAccount(bankAccount)
                .requestId(UUID.randomUUID().toString())
                .status(ValidationStatus.PENDING)
                .build());

        // --- Cachear en Redis para futuros requests idénticos ---
        idempotencyService.storeValidationId(idempotencyKey, validation.getId());

        // --- Publicar evento Kafka → consumer llama a ACH ---
        eventProducer.publishValidationCreated(validation);

        auditService.log("VALIDATION", validation.getId(), "CREATED",
                null, ValidationStatus.PENDING.name(), "API");

        log.info("Validation {} created for account {}", validation.getId(), bankAccount.getId());
        return toResponse(validation);
    }

    @Transactional(readOnly = true)
    public ValidationResponse getValidation(Long id) {
        Validation validation = validationRepository.findById(id)
                .orElseThrow(() -> new ValidationNotFoundException("Validación no encontrada: " + id));
        return toResponse(validation);
    }

    /**
     * Actualiza el estado de una validación cuando ACH responde via webhook.
     * Garantiza idempotencia: si ya está en el estado final, ignora la actualización.
     */
    @Transactional
    public void processWebhookUpdate(String achReference, ValidationStatus newStatus, String performedBy) {
        Validation validation = validationRepository.findByAchReference(achReference)
                .orElseThrow(() -> new ValidationNotFoundException(
                        "No se encontró validación con referencia ACH: " + achReference));

        if (validation.getStatus() == newStatus) {
            log.info("Validation {} already in status {}, skipping", validation.getId(), newStatus);
            return;
        }

        ValidationStatus oldStatus = validation.getStatus();
        validation.setStatus(newStatus);
        validation.setUpdatedAt(OffsetDateTime.now());
        validationRepository.save(validation);

        // Actualizar estado de la cuenta bancaria
        if (newStatus == ValidationStatus.APPROVED) {
            bankAccountRepository.updateStatus(validation.getBankAccount().getId(), AccountStatus.VALIDATED);
        } else if (newStatus == ValidationStatus.REJECTED) {
            bankAccountRepository.updateStatus(validation.getBankAccount().getId(), AccountStatus.REJECTED);
        }

        auditService.log("VALIDATION", validation.getId(), "STATUS_UPDATED",
                oldStatus.name(), newStatus.name(), performedBy);

        log.info("Validation {} updated: {} → {}", validation.getId(), oldStatus, newStatus);
    }

    /**
     * Actualiza el estado de una validación cuando karpay-ach-processor confirma
     * que la solicitud fue recibida (o rechazada) por el sistema ACH externo.
     */
    @Transactional
    public void processAchSubmission(Long validationId, AchSubmissionRequest request) {
        Validation validation = validationRepository.findById(validationId)
                .orElseThrow(() -> new ValidationNotFoundException(
                        "Validación no encontrada al procesar resultado ACH: " + validationId));

        ValidationStatus oldStatus = validation.getStatus();

        if ("PROCESSING".equals(request.getStatus())) {
            validation.setAchReference(request.getAchReference());
            validation.setStatus(ValidationStatus.PROCESSING);
            bankAccountRepository.updateStatus(validation.getBankAccount().getId(), AccountStatus.VALIDATING);
            auditService.log("VALIDATION", validation.getId(), "ACH_SUBMITTED",
                    oldStatus.name(), ValidationStatus.PROCESSING.name(), "ACH_PROCESSOR");
        } else if ("FAILED".equals(request.getStatus())) {
            validation.setStatus(ValidationStatus.FAILED);
            auditService.log("VALIDATION", validation.getId(), "ACH_FAILED",
                    oldStatus.name(), "FAILED: " + request.getErrorMessage(), "ACH_PROCESSOR");
            log.warn("Validation {} marked FAILED — ACH processor error: {}",
                    validation.getId(), request.getErrorMessage());
        }

        validation.setUpdatedAt(OffsetDateTime.now());
        validationRepository.save(validation);

        log.info("Validation {} updated via ACH submission: {} → {}",
                validation.getId(), oldStatus, validation.getStatus());
    }

    private ValidationResponse toResponse(Validation v) {
        return ValidationResponse.builder()
                .validationId(v.getId().toString())
                .status(v.getStatus().name())
                .requestId(v.getRequestId())
                .achReference(v.getAchReference())
                .createdAt(v.getCreatedAt())
                .updatedAt(v.getUpdatedAt())
                .build();
    }
}
