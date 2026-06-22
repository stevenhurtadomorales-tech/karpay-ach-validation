package com.karpay.ach.service;

import com.karpay.ach.entity.AuditLog;
import com.karpay.ach.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    /**
     * Registra en audit_logs de forma asíncrona para no impactar la latencia
     * del flujo principal. Se usa REQUIRES_NEW para persistir incluso si la
     * transacción padre hace rollback.
     */
    @Async
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void log(String entityType, Long entityId, String action,
                    String oldValue, String newValue, String performedBy) {
        AuditLog entry = AuditLog.builder()
                .entityType(entityType)
                .entityId(entityId)
                .action(action)
                .oldValue(oldValue)
                .newValue(newValue)
                .performedBy(performedBy)
                .build();
        auditLogRepository.save(entry);
    }
}
