package com.banking.dto;

import jakarta.validation.constraints.NotNull;

public record AccountStatusUpdateRequest(@NotNull Status status) {
    public enum Status {
        ACTIVE, FROZEN
    }
}
