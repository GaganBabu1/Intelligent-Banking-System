package com.banking.dto;

public record LedgerInsightsResponse(
        double totalInflow,
        double totalOutflow,
        String topTransferRecipient,
        double dailyLimitUsagePercent,
        int transactionsAnalyzed,
        String insight,
        boolean aiGenerated
) {
}
