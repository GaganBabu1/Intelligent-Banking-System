package com.banking.services;

import com.banking.dto.BankAccountResponse;
import com.banking.dto.AccountStatusUpdateRequest;
import com.banking.dto.CreateAccountRequest;
import com.banking.entity.BankAccount;
import com.banking.entity.User;
import com.banking.repository.BankAccountRepository;
import com.banking.repository.UserRepository;
import com.banking.exception.AccountNotFoundException;
import com.banking.exception.InvalidAmountException;
import com.banking.security.OwnershipAuthorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional
public class AccountService {

    private final BankAccountRepository accountRepository;
    private final UserRepository userRepository;
    private final OwnershipAuthorizationService ownershipAuthorizationService;

    public AccountService(
            BankAccountRepository accountRepository,
            UserRepository userRepository,
            OwnershipAuthorizationService ownershipAuthorizationService
    ) {
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.ownershipAuthorizationService = ownershipAuthorizationService;
    }

    public BankAccountResponse createAccount(
            CreateAccountRequest request,
            Long userId
    ) {
        if (!Double.isFinite(request.getBalance()) || request.getBalance() <= 0) {
            throw new InvalidAmountException("Initial balance must be positive and finite");
        }
        ownershipAuthorizationService.ensureUserAccess(userId);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        BankAccount account = new BankAccount();
        account.setUser(user);
        account.setAccountHolderName(request.getAccountHolderName());
        account.setBalance(request.getBalance());
        account.setDailyTransferLimit(100000.0);
        account.setDailyTransferUsed(0.0);
        account.setAccountStatus(BankAccount.AccountStatus.ACTIVE);

        LocalDateTime now = LocalDateTime.now();
        account.setCreatedAt(now);
        account.setUpdatedAt(now);

        return toResponse(accountRepository.save(account));
    }

    @Transactional(readOnly = true)
    public BankAccountResponse getAccount(Long accountNumber) {
        BankAccount account = accountRepository.findById(accountNumber)
                .orElseThrow(() ->
                        new IllegalArgumentException("Account not found: " + accountNumber)
                );
        ownershipAuthorizationService.ensureAccountAccess(account);

        return toResponse(account);
    }

    @Transactional(readOnly = true)
    public List<BankAccountResponse> getUserAccounts(Long userId) {
        ownershipAuthorizationService.ensureUserAccess(userId);
        return accountRepository.findByUserId(userId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private BankAccountResponse toResponse(BankAccount account) {
        return new BankAccountResponse(
                account.getAccountNumber(),
                account.getUser() != null ? account.getUser().getId() : null,
                account.getAccountHolderName(),
                account.getBalance(),
                account.getDailyTransferLimit(),
                account.getDailyTransferUsed(),
                account.getAccountStatus().toString(),
                account.getCreatedAt(),
                account.getUpdatedAt(),
                account.getFreezeDate(),
                account.getFreezeReason()
        );
    }

    public BankAccountResponse freezeAccount(
        Long accountNumber,
        String reason
) {
    BankAccount account = accountRepository.findById(accountNumber)
            .orElseThrow(() ->
                    new AccountNotFoundException(accountNumber)
            );

    account.setAccountStatus(BankAccount.AccountStatus.FROZEN);
    account.setFreezeDate(LocalDateTime.now());
    account.setFreezeReason(
            reason == null || reason.isBlank()
                    ? "Account frozen by admin"
                    : reason
    );
    account.setUpdatedAt(LocalDateTime.now());

    return toResponse(accountRepository.save(account));
}

public BankAccountResponse unfreezeAccount(Long accountNumber) {
    BankAccount account = accountRepository.findById(accountNumber)
            .orElseThrow(() ->
                    new AccountNotFoundException(accountNumber)
            );

    account.setAccountStatus(BankAccount.AccountStatus.ACTIVE);
    account.setFreezeDate(null);
    account.setFreezeReason(null);
    account.setUpdatedAt(LocalDateTime.now());

    return toResponse(accountRepository.save(account));
}

public BankAccountResponse updateAccountStatus(
        Long accountNumber,
        AccountStatusUpdateRequest.Status status
) {
    BankAccount account = accountRepository.findById(accountNumber)
            .orElseThrow(() -> new AccountNotFoundException(accountNumber));
    if (account.getAccountStatus() == BankAccount.AccountStatus.CLOSED) {
        throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Closed accounts cannot be frozen or reactivated"
        );
    }

    LocalDateTime now = LocalDateTime.now();
    if (status == AccountStatusUpdateRequest.Status.FROZEN) {
        account.setAccountStatus(BankAccount.AccountStatus.FROZEN);
        account.setFreezeDate(now);
        account.setFreezeReason("Account frozen by admin");
    } else {
        account.setAccountStatus(BankAccount.AccountStatus.ACTIVE);
        account.setFreezeDate(null);
        account.setFreezeReason(null);
    }
    account.setUpdatedAt(now);
    return toResponse(accountRepository.save(account));
}

public BankAccountResponse closeAccount(Long accountNumber) {
    BankAccount account = accountRepository.findById(accountNumber)
            .orElseThrow(() ->
                    new AccountNotFoundException(accountNumber)
            );

    if (account.getBalance() > 0) {
        throw new IllegalStateException(
                "Cannot close an account with a remaining balance"
        );
    }

    account.setAccountStatus(BankAccount.AccountStatus.CLOSED);
    account.setUpdatedAt(LocalDateTime.now());

    return toResponse(accountRepository.save(account));
}

public void resetDailyTransferLimit() {
    List<BankAccount> accounts = accountRepository.findAll();

    accounts.forEach(account -> {
        account.setDailyTransferUsed(0.0);
        account.setUpdatedAt(LocalDateTime.now());
    });

    accountRepository.saveAll(accounts);
}
}