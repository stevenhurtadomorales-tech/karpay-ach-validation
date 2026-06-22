package com.karpay.ach.repository;

import com.karpay.ach.entity.BankAccount;
import com.karpay.ach.entity.enums.AccountStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface BankAccountRepository extends JpaRepository<BankAccount, Long> {

    Optional<BankAccount> findByBankCodeAndAccountNumber(String bankCode, String accountNumber);

    @Modifying
    @Query("UPDATE BankAccount b SET b.status = :status WHERE b.id = :id")
    void updateStatus(@Param("id") Long id, @Param("status") AccountStatus status);
}
