package com.banking.security;

import com.banking.entity.BankAccount;
import com.banking.entity.Transaction;
import com.banking.repository.BankAccountRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.Objects;

@Service
public class OwnershipAuthorizationService {

    private final BankAccountRepository accountRepository;

    public OwnershipAuthorizationService(BankAccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    public void ensureUserAccess(Long targetUserId) {
        if (isAdmin()) {
            return;
        }

        Long currentUserId = currentUserId();
        if (targetUserId != null && Objects.equals(targetUserId, currentUserId)) {
            return;
        }

        throw new AccessDeniedException("Access denied");
    }

    public void ensureAccountAccess(BankAccount account) {
        Long ownerId = account.getUser() == null ? null : account.getUser().getId();
        ensureUserAccess(ownerId);
    }

    public void ensureAccountAccess(Long accountNumber) {
        if (isAdmin()) {
            return;
        }

        accountRepository.findById(accountNumber).ifPresent(this::ensureAccountAccess);
    }

    public void ensureTransactionAccess(Transaction transaction) {
        if (isAdmin()) {
            return;
        }

        Long currentUserId = currentUserId();
        if (currentUserId != null
                && (ownsAccount(transaction.getFromAccount(), currentUserId)
                || ownsAccount(transaction.getToAccount(), currentUserId))) {
            return;
        }

        throw new AccessDeniedException("Access denied");
    }

    private boolean ownsAccount(BankAccount account, Long userId) {
        return account != null
                && account.getUser() != null
                && Objects.equals(account.getUser().getId(), userId);
    }

    private Long currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }

        Object details = authentication.getDetails();
        return details instanceof Number number ? number.longValue() : null;
    }

    private boolean isAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null
                && authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch("ROLE_ADMIN"::equals);
    }
}
