package com.banking.services;

import com.banking.dto.TransactionAnomalyResponse;
import com.banking.entity.BankAccount;
import com.banking.entity.Transaction;
import com.banking.exception.ClosedAccountFreezeException;
import com.banking.repository.BankAccountRepository;
import com.banking.repository.TransactionRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

@Service
public class AnomalyDetectionService {

    private final TransactionRepository transactionRepository;
    private final BankAccountRepository accountRepository;

    public AnomalyDetectionService(
            TransactionRepository transactionRepository,
            BankAccountRepository accountRepository
    ) {
        this.transactionRepository = transactionRepository;
        this.accountRepository = accountRepository;
    }

    @Transactional(readOnly = true)
    public List<TransactionAnomalyResponse> getAttentionQueue() {
        List<Transaction> transactions = loadRecentTransactions();
        double averageOutgoing = averageOutgoingAmount(transactions);

        return transactions.stream()
                .map(transaction -> score(transaction, averageOutgoing, transactions))
                .filter(Objects::nonNull)
                .sorted(Comparator.comparingInt(TransactionAnomalyResponse::riskScore).reversed())
                .limit(20)
                .toList();
    }

    @Transactional(readOnly = true)
    public TransactionAnomalyResponse getAnomaly(Long transactionId) {
        List<Transaction> transactions = loadRecentTransactions();
        double averageOutgoing = averageOutgoingAmount(transactions);
        Transaction transaction = transactions.stream()
                .filter(item -> transactionId.equals(item.getId()))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Anomaly not found"
                ));

        TransactionAnomalyResponse anomaly = score(transaction, averageOutgoing, transactions);
        if (anomaly == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Anomaly not found");
        }
        return anomaly;
    }

    @Transactional(readOnly = true)
    public List<Transaction> getRecentTransactionsForAnomaly(Long transactionId) {
        TransactionAnomalyResponse anomaly = getAnomaly(transactionId);
        return transactionRepository.findRecentTransactionsByAccount(
                anomaly.accountNumber(),
                PageRequest.of(0, 5, Sort.by(Sort.Direction.DESC, "createdAt"))
        );
    }

    @Transactional
    public TransactionAnomalyResponse approve(Long transactionId, String reviewerEmail) {
        return review(transactionId, reviewerEmail, Transaction.ResolutionStatus.APPROVED, false);
    }

    @Transactional
    public TransactionAnomalyResponse freeze(Long transactionId, String reviewerEmail) {
        return review(transactionId, reviewerEmail, Transaction.ResolutionStatus.FROZEN, true);
    }

    private TransactionAnomalyResponse review(
            Long transactionId,
            String reviewerEmail,
            Transaction.ResolutionStatus resolutionStatus,
            boolean freezeAccount
    ) {
        TransactionAnomalyResponse anomaly = getAnomaly(transactionId);
        Transaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Anomaly not found"
                ));
        if (transaction.getResolutionStatus() != Transaction.ResolutionStatus.PENDING_REVIEW) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Anomaly has already been reviewed"
            );
        }

        BankAccount account = freezeAccount ? transaction.getFromAccount() : null;
        if (freezeAccount && account == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Anomaly account not found");
        }
        if (freezeAccount && account.getAccountStatus() == BankAccount.AccountStatus.CLOSED) {
            throw new ClosedAccountFreezeException();
        }

        LocalDateTime reviewedAt = LocalDateTime.now();
        transaction.setResolutionStatus(resolutionStatus);
        transaction.setReviewedBy(reviewerEmail);
        transaction.setReviewedAt(reviewedAt);

        if (freezeAccount) {
            account.setAccountStatus(BankAccount.AccountStatus.FROZEN);
            account.setFreezeDate(reviewedAt);
            account.setFreezeReason("Frozen during anomaly review");
            account.setUpdatedAt(reviewedAt);
            accountRepository.save(account);
        }

        transactionRepository.save(transaction);
        return new TransactionAnomalyResponse(
                anomaly.transactionId(),
                anomaly.transactionReference(),
                anomaly.accountNumber(),
                anomaly.priority(),
                anomaly.accountReference(),
                anomaly.amount(),
                anomaly.createdAt(),
                anomaly.riskScore(),
                anomaly.reason(),
                anomaly.factors(),
                resolutionStatus.name(),
                reviewerEmail,
                reviewedAt
        );
    }

    private List<Transaction> loadRecentTransactions() {
        return transactionRepository.findAll(
                PageRequest.of(0, 100, Sort.by(Sort.Direction.DESC, "createdAt"))
        ).getContent();
    }

    private double averageOutgoingAmount(List<Transaction> transactions) {
        return transactions.stream()
                .filter(this::isOutgoing)
                .mapToDouble(transaction -> valueOrZero(transaction.getAmount()))
                .average()
                .orElse(0.0);
    }

    private TransactionAnomalyResponse score(
            Transaction transaction,
            double averageOutgoing,
            List<Transaction> allTransactions
    ) {
        if (!isOutgoing(transaction) || transaction.getFromAccount() == null) {
            return null;
        }

        BankAccount account = transaction.getFromAccount();
        double amount = valueOrZero(transaction.getAmount());
        int risk = 0;
        List<String> factors = new java.util.ArrayList<>();

        if (averageOutgoing > 0 && amount >= averageOutgoing * 2) {
            risk += 40;
            factors.add("Transaction amount is at least 2x the outgoing average");
        } else if (averageOutgoing > 0 && amount >= averageOutgoing * 1.5) {
            risk += 25;
            factors.add("Transaction amount is above the outgoing average");
        }

        long recentOutgoing = allTransactions.stream()
                .filter(this::isOutgoing)
                .filter(other -> other.getFromAccount() != null
                        && other.getFromAccount().getAccountNumber().equals(account.getAccountNumber()))
                .filter(other -> other.getCreatedAt() != null && transaction.getCreatedAt() != null
                        && Math.abs(Duration.between(other.getCreatedAt(), transaction.getCreatedAt()).toMinutes()) <= 60)
                .count();
        if (recentOutgoing >= 3) {
            risk += 30;
            factors.add("Multiple outgoing transactions occurred within one hour");
        }

        double balance = valueOrZero(account.getBalance());
        if (balance > 0 && amount / balance >= 0.5) {
            risk += 20;
            factors.add("Transaction is at least 50% of the account balance");
        }

        double limitUsage = percentage(account.getDailyTransferUsed(), account.getDailyTransferLimit());
        if (limitUsage >= 80) {
            risk += 20;
            factors.add("Account used at least 80% of its daily transfer limit");
        }

        if (risk == 0) {
            return null;
        }
        risk = Math.min(100, risk);
        String priority = risk >= 70 ? "HIGH" : risk >= 40 ? "MEDIUM" : "LOW";
        return new TransactionAnomalyResponse(
                transaction.getId(),
                transaction.getTransactionRef(),
                account.getAccountNumber(),
                priority,
                maskAccount(account.getAccountNumber()),
                transaction.getAmount(),
                transaction.getCreatedAt(),
                risk,
                "Transaction requires administrator review",
                factors,
                transaction.getResolutionStatus().name(),
                transaction.getReviewedBy(),
                transaction.getReviewedAt()
        );
    }

    private boolean isOutgoing(Transaction transaction) {
        return transaction.getType() == Transaction.TransactionType.WITHDRAW
                || transaction.getType() == Transaction.TransactionType.TRANSFER_OUT;
    }

    private double percentage(Double value, Double limit) {
        if (limit == null || limit <= 0) {
            return 100.0;
        }
        return valueOrZero(value) / limit * 100;
    }

    private double valueOrZero(Double value) {
        return value == null ? 0.0 : value;
    }

    private String maskAccount(Long accountNumber) {
        String value = String.valueOf(accountNumber);
        return "****" + value.substring(Math.max(0, value.length() - 4));
    }
}
