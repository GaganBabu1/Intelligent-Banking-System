package com.banking.dto;

public record CaseBriefResponse(
        String summary,
        String recommendedAction,
        boolean fallback
) {
}
