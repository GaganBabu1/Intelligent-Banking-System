package com.banking;

import com.banking.dto.CreateAccountRequest;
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
}
