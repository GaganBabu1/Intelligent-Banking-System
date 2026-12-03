package com.banking.services;

import com.banking.dto.ApiErrorResponse;
import com.banking.dto.BankAccountResponse;
import com.banking.entity.IdempotencyRecord;
import com.banking.repository.IdempotencyRecordRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.util.function.Supplier;

@Service
public class IdempotencyService {

    private final IdempotencyRecordRepository repository;
    private final JsonMapper jsonMapper;
    private final TransactionTemplate newTransaction;

    public IdempotencyService(
            IdempotencyRecordRepository repository,
            JsonMapper jsonMapper,
            PlatformTransactionManager transactionManager
    ) {
        this.repository = repository;
        this.jsonMapper = jsonMapper;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public ResponseEntity<?> execute(
            String key,
            Long userId,
            String endpoint,
            Supplier<BankAccountResponse> operation
    ) {
        if (key == null) {
            return ResponseEntity.ok(operation.get());
        }
        if (key.isBlank() || key.length() > 128) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Idempotency-Key must be between 1 and 128 characters"
            );
        }

        var existing = repository.findByIdempotencyKeyAndUserIdAndEndpoint(key, userId, endpoint);
        if (existing.isPresent()) {
            return replayOrConflict(existing.get());
        }

        IdempotencyRecord record = new IdempotencyRecord();
        record.setIdempotencyKey(key);
        record.setUserId(userId);
        record.setEndpoint(endpoint);
        try {
            newTransaction.executeWithoutResult(status -> repository.saveAndFlush(record));
        } catch (DataIntegrityViolationException exception) {
            return repository.findByIdempotencyKeyAndUserIdAndEndpoint(key, userId, endpoint)
                    .map(this::replayOrConflict)
                    .orElseThrow(() -> exception);
        }

        BankAccountResponse response;
        try {
            response = operation.get();
        } catch (RuntimeException exception) {
            newTransaction.executeWithoutResult(status -> repository.delete(record));
            throw exception;
        }

        try {
            String responseBody = jsonMapper.writeValueAsString(response);
            newTransaction.executeWithoutResult(status -> {
                record.setResponseStatus(HttpStatus.OK.value());
                record.setResponseBody(responseBody);
                record.setCompleted(true);
                repository.save(record);
            });
        } catch (JacksonException exception) {
            throw new IllegalStateException("Could not store idempotent response", exception);
        }
        return ResponseEntity.ok(response);
    }

    private ResponseEntity<?> replayOrConflict(IdempotencyRecord record) {
        if (!record.isCompleted()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new ApiErrorResponse("A request with this Idempotency-Key is still processing."));
        }
        try {
            BankAccountResponse response = jsonMapper.readValue(
                    record.getResponseBody(),
                    BankAccountResponse.class
            );
            return ResponseEntity.status(record.getResponseStatus()).body(response);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Could not read stored idempotent response", exception);
        }
    }
}
