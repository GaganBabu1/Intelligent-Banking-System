package com.banking;

import com.banking.dto.CreateAccountRequest;
import com.banking.dto.AccountStatusUpdateRequest;
import com.banking.entity.BankAccount;
import com.banking.exception.InvalidAmountException;
import com.banking.repository.BankAccountRepository;
import com.banking.repository.UserRepository;
import com.banking.security.OwnershipAuthorizationService;
import com.banking.services.AccountService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.any;
import static org.assertj.core.api.Assertions.assertThat;

class AccountServiceTests {

    private BankAccountRepository accountRepository;
    private UserRepository userRepository;
    private AccountService service;

    @BeforeEach
    void setUp() {
        accountRepository = mock(BankAccountRepository.class);
        userRepository = mock(UserRepository.class);
        service = new AccountService(
                accountRepository,
                userRepository,
                new OwnershipAuthorizationService(accountRepository)
        );
    }

    @Test
    void rejectsNonFiniteInitialBalancesBeforeLoadingUser() {
        for (double balance : new double[]{
                Double.NaN,
                Double.POSITIVE_INFINITY,
                Double.NEGATIVE_INFINITY
        }) {
            CreateAccountRequest request = new CreateAccountRequest();
            request.setAccountHolderName("Test Account");
            request.setBalance(balance);

            assertThatThrownBy(() -> service.createAccount(request, 101L))
                    .isInstanceOf(InvalidAmountException.class);
        }

        verifyNoInteractions(accountRepository, userRepository);
    }

    @Test
    void updatesActiveAccountStatusAndClearsFreezeMetadataWhenReactivated() {
        BankAccount account = new BankAccount();
        account.setAccountNumber(123L);
        account.setAccountHolderName("Test Account");
        account.setBalance(100.0);
        when(accountRepository.findById(123L)).thenReturn(java.util.Optional.of(account));
        when(accountRepository.save(any(BankAccount.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var frozen = service.updateAccountStatus(123L, AccountStatusUpdateRequest.Status.FROZEN);

        assertThat(frozen.getAccountStatus()).isEqualTo("FROZEN");
        assertThat(account.getFreezeDate()).isNotNull();
        assertThat(account.getFreezeReason()).isEqualTo("Account frozen by admin");

        var active = service.updateAccountStatus(123L, AccountStatusUpdateRequest.Status.ACTIVE);

        assertThat(active.getAccountStatus()).isEqualTo("ACTIVE");
        assertThat(account.getFreezeDate()).isNull();
        assertThat(account.getFreezeReason()).isNull();
        verify(accountRepository, org.mockito.Mockito.times(2)).save(account);
    }

    @Test
    void doesNotAllowClosedAccountStatusToBeChanged() {
        BankAccount account = new BankAccount();
        account.setAccountNumber(123L);
        account.setAccountStatus(BankAccount.AccountStatus.CLOSED);
        when(accountRepository.findById(123L)).thenReturn(java.util.Optional.of(account));

        assertThatThrownBy(() -> service.updateAccountStatus(
                123L,
                AccountStatusUpdateRequest.Status.ACTIVE
        )).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);

        verify(accountRepository, org.mockito.Mockito.never()).save(any(BankAccount.class));
    }
}
