package com.karpay.ach.repository;

import com.karpay.ach.entity.Fintech;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FintechRepository extends JpaRepository<Fintech, Long> {
}
