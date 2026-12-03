package com.banking.controller;

import com.banking.dto.BankAccountResponse;
import com.banking.dto.AccountStatusUpdateRequest;
import com.banking.dto.CaseBriefResponse;
import com.banking.dto.UserDTO;
import com.banking.dto.TransactionDTO;
import com.banking.services.AdminService;
import com.banking.dto.TransactionAnomalyResponse;
import com.banking.services.AnomalyDetectionService;
import com.banking.services.GroqCaseBriefService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/admin")
@CrossOrigin(origins = {
        "http://localhost:5173",
        "http://localhost:3000"
})
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminService adminService;
    private final AnomalyDetectionService anomalyDetectionService;
    private final GroqCaseBriefService groqCaseBriefService;

    public AdminController(
        AdminService adminService,
        AnomalyDetectionService anomalyDetectionService,
        GroqCaseBriefService groqCaseBriefService
) {
    this.adminService = adminService;
    this.anomalyDetectionService = anomalyDetectionService;
    this.groqCaseBriefService = groqCaseBriefService;
}

    @GetMapping("/users")
    public ResponseEntity<List<UserDTO>> getAllUsers() {
        return ResponseEntity.ok(adminService.getAllUsers());
    }

    @GetMapping("/accounts")
    public ResponseEntity<Page<BankAccountResponse>> getAllAccounts(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(
                adminService.getAllAccounts(page, size)
        );
    }

    @GetMapping("/transactions")
    public ResponseEntity<Page<TransactionDTO>> getAllTransactions(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(adminService.getAllTransactions(page, size));
    }

    @GetMapping("/statistics")
    public ResponseEntity<Map<String, Object>> getStatistics() {
        return ResponseEntity.ok(
                adminService.getSystemStatistics()
        );
    }

    @PostMapping("/users/{userId}/disable")
    public ResponseEntity<Void> disableUser(
            @PathVariable Long userId
    ) {
        adminService.disableUser(userId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/users/{userId}/lock")
    public ResponseEntity<Void> lockUser(
            @PathVariable Long userId
    ) {
        adminService.lockUser(userId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/accounts/{accountNumber}/freeze")
    public ResponseEntity<BankAccountResponse> freezeAccount(
            @PathVariable Long accountNumber,
            @RequestBody(required = false)
            Map<String, String> request
    ) {
        String reason = request == null
                ? "Account frozen by admin"
                : request.getOrDefault(
                        "reason",
                        "Account frozen by admin"
                );

        return ResponseEntity.ok(
                adminService.freezeAccount(accountNumber, reason)
        );
    }

    @PostMapping("/accounts/{accountNumber}/unfreeze")
    public ResponseEntity<BankAccountResponse> unfreezeAccount(
            @PathVariable Long accountNumber
    ) {
        return ResponseEntity.ok(
                adminService.unfreezeAccount(accountNumber)
        );
    }

    @PatchMapping("/accounts/{id}/status")
    public ResponseEntity<BankAccountResponse> updateAccountStatus(
            @PathVariable Long id,
            @Valid @RequestBody AccountStatusUpdateRequest request
    ) {
        return ResponseEntity.ok(
                adminService.updateAccountStatus(id, request.status())
        );
    }

    @PostMapping("/accounts/{accountNumber}/close")
    public ResponseEntity<BankAccountResponse> closeAccount(
            @PathVariable Long accountNumber
    ) {
        return ResponseEntity.ok(
                adminService.closeAccount(accountNumber)
        );
    }

    @PostMapping("/reset-daily-limits")
    public ResponseEntity<Void> resetDailyLimits() {
        adminService.resetDailyTransferLimit();
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/insights/anomaly-queue")
public ResponseEntity<List<TransactionAnomalyResponse>> getAnomalyQueue() {
    return ResponseEntity.ok(
            anomalyDetectionService.getAttentionQueue()
    );
}

@PostMapping("/anomalies/{id}/approve")
public ResponseEntity<TransactionAnomalyResponse> approveAnomaly(
        @PathVariable Long id,
        org.springframework.security.core.Authentication authentication
) {
    return ResponseEntity.ok(
            anomalyDetectionService.approve(id, authentication.getName())
    );
}

@PostMapping("/anomalies/{id}/freeze")
public ResponseEntity<TransactionAnomalyResponse> freezeAnomaly(
        @PathVariable Long id,
        org.springframework.security.core.Authentication authentication
) {
    return ResponseEntity.ok(
            anomalyDetectionService.freeze(id, authentication.getName())
    );
}

@PostMapping("/anomalies/{id}/case-brief")
public ResponseEntity<CaseBriefResponse> getCaseBrief(@PathVariable Long id) {
    TransactionAnomalyResponse anomaly = anomalyDetectionService.getAnomaly(id);
    if (!"HIGH".equals(anomaly.priority())) {
        throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Case briefs are only available for HIGH priority anomalies"
        );
    }
    return ResponseEntity.ok(groqCaseBriefService.generate(
            anomaly,
            anomalyDetectionService.getRecentTransactionsForAnomaly(id)
    ));
}
}