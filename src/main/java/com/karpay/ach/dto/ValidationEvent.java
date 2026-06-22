package com.karpay.ach.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ValidationEvent {
    private Long validationId;
    private Long accountId;
    private String bankCode;
    private String accountType;
    private String accountNumber;
    private String customerDocument;
    private String eventType;
}
