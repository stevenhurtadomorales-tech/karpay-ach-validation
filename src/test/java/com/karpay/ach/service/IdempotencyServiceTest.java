package com.karpay.ach.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("IdempotencyService Tests")
class IdempotencyServiceTest {

    @Mock private RedisTemplate<String, String> redisTemplate;
    @Mock private ValueOperations<String, String> valueOps;

    @InjectMocks
    private IdempotencyService idempotencyService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(idempotencyService, "ttlSeconds", 120L);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
    }

    @Test
    @DisplayName("generateKey debe producir el mismo hash para los mismos parámetros")
    void generateKey_deterministic() {
        String key1 = idempotencyService.generateKey("12345678", "007", "1234567890");
        String key2 = idempotencyService.generateKey("12345678", "007", "1234567890");
        assertThat(key1).isEqualTo(key2).startsWith("idempotency:ach:");
    }

    @Test
    @DisplayName("generateKey debe producir claves distintas para parámetros distintos")
    void generateKey_different_params_different_keys() {
        String key1 = idempotencyService.generateKey("12345678", "007", "1234567890");
        String key2 = idempotencyService.generateKey("87654321", "007", "1234567890");
        assertThat(key1).isNotEqualTo(key2);
    }

    @Test
    @DisplayName("getExistingValidationId retorna empty cuando clave no existe en Redis")
    void getExistingValidationId_notFound() {
        when(valueOps.get(anyString())).thenReturn(null);
        Optional<Long> result = idempotencyService.getExistingValidationId("some-key");
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("getExistingValidationId retorna el ID cuando la clave existe")
    void getExistingValidationId_found() {
        when(valueOps.get(anyString())).thenReturn("42");
        Optional<Long> result = idempotencyService.getExistingValidationId("some-key");
        assertThat(result).isPresent().hasValue(42L);
    }

    @Test
    @DisplayName("isWebhookAlreadyProcessed retorna false cuando la clave no existe")
    void isWebhookAlreadyProcessed_false() {
        when(redisTemplate.hasKey(anyString())).thenReturn(false);
        assertThat(idempotencyService.isWebhookAlreadyProcessed("ACH123")).isFalse();
    }

    @Test
    @DisplayName("markWebhookProcessed almacena la clave con TTL")
    void markWebhookProcessed_stores() {
        idempotencyService.markWebhookProcessed("ACH123");
        verify(valueOps).set(eq("webhook:ach:ACH123"), eq("processed"), any());
    }
}
