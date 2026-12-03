package com.banking.dto;

import java.util.List;
import java.time.LocalDateTime;

public record TransactionAnomalyResponse(
        Long transactionId,
        String transactionReference,
        Long accountNumber,
        String priority,
        String accountReference,
        Double amount,
        LocalDateTime createdAt,
        int riskScore,
        String reason,
        List<String> factors,
        String resolutionStatus,
        String reviewedBy,
        LocalDateTime reviewedAt
) {
    public TransactionAnomalyResponse(
            String priority,
            String accountReference,
            int riskScore,
            String reason,
            List<String> factors
    ) {
        this(null, null, null, priority, accountReference, null, null, riskScore,
                reason, factors, "PENDING_REVIEW", null, null);
    }
}