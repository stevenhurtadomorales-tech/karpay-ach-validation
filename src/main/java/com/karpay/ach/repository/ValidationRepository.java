package com.karpay.ach.repository;

import com.karpay.ach.entity.Validation;
import com.karpay.ach.entity.enums.ValidationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ValidationRepository extends JpaRepository<Validation, Long> {

    Optional<Validation> findByRequestId(String requestId);

    Optional<Validation> findByAchReference(String achReference);

    /**
     * Busca la validación activa (PENDING o PROCESSING) para una cuenta.
     * Usado para evitar validaciones duplicadas en base de datos.
     */
    @Query("""
        SELECT v FROM Validation v
        WHERE v.bankAccount.id = :accountId
          AND v.status IN ('PENDING', 'PROCESSING')
        ORDER BY v.createdAt DESC
        LIMIT 1
        """)
    Optional<Validation> findActiveValidationForAccount(@Param("accountId") Long accountId);

    boolean existsByAchReferenceAndStatus(String achReference, ValidationStatus status);
}
