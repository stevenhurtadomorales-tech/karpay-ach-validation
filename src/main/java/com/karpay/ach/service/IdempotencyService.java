package com.karpay.ach.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Gestiona la idempotencia de las solicitudes de validación usando Redis.
 *
 * Estrategia:
 *  - Clave: SHA-256 de (document:bankCode:accountNumber)
 *  - Valor: ID de la validación existente
 *  - TTL:   configurable (default 120s)
 *
 * Esto garantiza que solicitudes idénticas dentro de la ventana de TTL
 * devuelvan la misma validación sin crear duplicados.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class IdempotencyService {

    private static final String PREFIX_VALIDATION = "idempotency:ach:";
    private static final String PREFIX_WEBHOOK    = "webhook:ach:";

    private final RedisTemplate<String, String> redisTemplate;

    @Value("${idempotency.ttl-seconds:120}")
    private long ttlSeconds;

    public String generateKey(String customerDocument, String bankCode, String accountNumber) {
        String raw = customerDocument + ":" + bankCode + ":" + accountNumber;
        return PREFIX_VALIDATION + sha256(raw);
    }

    public Optional<Long> getExistingValidationId(String idempotencyKey) {
        String value = redisTemplate.opsForValue().get(idempotencyKey);
        if (value != null) {
            log.debug("Idempotency hit for key {}", idempotencyKey);
            return Optional.of(Long.parseLong(value));
        }
        return Optional.empty();
    }

    public void storeValidationId(String idempotencyKey, Long validationId) {
        redisTemplate.opsForValue().set(idempotencyKey, validationId.toString(), Duration.ofSeconds(ttlSeconds));
        log.debug("Stored idempotency key {} -> {}", idempotencyKey, validationId);
    }

    // --- Webhook idempotency ---

    public boolean isWebhookAlreadyProcessed(String achReference) {
        String key = PREFIX_WEBHOOK + achReference;
        return Boolean.TRUE.equals(redisTemplate.hasKey(key));
    }

    public void markWebhookProcessed(String achReference) {
        String key = PREFIX_WEBHOOK + achReference;
        // TTL de 5 minutos es suficiente para detectar re-entregas ACH
        redisTemplate.opsForValue().set(key, "processed", Duration.ofMinutes(5));
    }

    private String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
