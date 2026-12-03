package com.banking;

import com.banking.dto.BankAccountResponse;
import com.banking.entity.BankAccount;
import com.banking.entity.Transaction;
import com.banking.entity.User;
import com.banking.exception.AccountNotFoundException;
import com.banking.exception.AccountFrozenException;
import com.banking.exception.InsufficientBalanceException;
import com.banking.exception.InvalidAmountException;
import com.banking.repository.BankAccountRepository;
import com.banking.repository.TransactionRepository;
import com.banking.repository.UserRepository;
import com.banking.security.OwnershipAuthorizationService;
import com.banking.services.TransactionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TransactionServiceTests {

    private static final Long ACCOUNT_NUMBER = 123456L;
    private static final Long RECEIVER_ACCOUNT_NUMBER = 654321L;
    private static final Long OWNER_USER_ID = 101L;
    private static final Long OTHER_USER_ID = 202L;

    private BankAccountRepository accountRepository;
    private TransactionRepository transactionRepository;
    private UserRepository userRepository;
    private PasswordEncoder passwordEncoder;
    private TransactionService service;

    @BeforeEach
    void setUp() {
        accountRepository = mock(BankAccountRepository.class);
        transactionRepository = mock(TransactionRepository.class);
        userRepository = mock(UserRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        service = new TransactionService(
                accountRepository,
                transactionRepository,
                new OwnershipAuthorizationService(accountRepository),
                userRepository,
                passwordEncoder
        );
        User authenticatedUser = new User();
        authenticatedUser.setEmail("owner@example.com");
        authenticatedUser.setPassword("encoded-password");
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.of(authenticatedUser));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(true);
        var authentication = new UsernamePasswordAuthenticationToken(
                "owner@example.com",
                null,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
        authentication.setDetails(OWNER_USER_ID);
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void depositsAmountAndSavesSuccessfulTransaction() {
        BankAccount account = activeAccount(100.0);
        when(accountRepository.findById(ACCOUNT_NUMBER)).thenReturn(Optional.of(account));
        when(accountRepository.save(any(BankAccount.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        BankAccountResponse response = service.deposit(ACCOUNT_NUMBER, 25.0);

        assertThat(account.getBalance()).isEqualTo(125.0);
        assertThat(response.getBalance()).isEqualTo(125.0);
        verify(accountRepository).save(account);

        ArgumentCaptor<Transaction> transactionCaptor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository).save(transactionCaptor.capture());
        Transaction transaction = transactionCaptor.getValue();
        assertThat(transaction.getType()).isEqualTo(Transaction.TransactionType.DEPOSIT);
        assertThat(transaction.getStatus()).isEqualTo(Transaction.TransactionStatus.SUCCESS);
        assertThat(transaction.getFromAccount()).isNull();
        assertThat(transaction.getToAccount()).isSameAs(account);
        assertThat(transaction.getAmount()).isEqualTo(25.0);
        assertThat(transaction.getBalanceBefore()).isEqualTo(100.0);
        assertThat(transaction.getBalanceAfter()).isEqualTo(125.0);
    }

    @Test
    void rejectsNullZeroAndNegativeAmountsWithoutLoadingOrSaving() {
        for (Double amount : new Double[]{null, 0.0, -1.0}) {
            assertThatThrownBy(() -> service.deposit(ACCOUNT_NUMBER, amount))
                    .isInstanceOf(InvalidAmountException.class);
        }

        verifyNoInteractions(accountRepository, transactionRepository);
    }

    @Test
    void rejectsNonFiniteAmountsForDepositsWithdrawalsAndTransfers() {
        for (Double amount : new Double[]{
                Double.NaN,
                Double.POSITIVE_INFINITY,
                Double.NEGATIVE_INFINITY
        }) {
            assertThatThrownBy(() -> service.deposit(ACCOUNT_NUMBER, amount))
                    .isInstanceOf(InvalidAmountException.class);
            assertThatThrownBy(() -> service.withdraw(ACCOUNT_NUMBER, amount))
                    .isInstanceOf(InvalidAmountException.class);
            assertThatThrownBy(() -> service.transfer(ACCOUNT_NUMBER, RECEIVER_ACCOUNT_NUMBER, amount))
                    .isInstanceOf(InvalidAmountException.class);
        }

        verifyNoInteractions(accountRepository, transactionRepository);
    }

    @Test
    void rejectsDepositWhenAccountDoesNotExist() {
        when(accountRepository.findById(ACCOUNT_NUMBER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deposit(ACCOUNT_NUMBER, 25.0))
                .isInstanceOf(AccountNotFoundException.class);

        verify(accountRepository, never()).save(any(BankAccount.class));
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void rejectsDepositToFrozenOrClosedAccount() {
        BankAccount frozenAccount = activeAccount(100.0);
        frozenAccount.setAccountStatus(BankAccount.AccountStatus.FROZEN);
        when(accountRepository.findById(ACCOUNT_NUMBER)).thenReturn(Optional.of(frozenAccount));

        assertThatThrownBy(() -> service.deposit(ACCOUNT_NUMBER, 25.0))
                .isInstanceOf(AccountFrozenException.class)
                .hasMessage("Account is frozen. Contact administrator.");

        BankAccount closedAccount = activeAccount(100.0);
        closedAccount.setAccountStatus(BankAccount.AccountStatus.CLOSED);
        when(accountRepository.findById(ACCOUNT_NUMBER)).thenReturn(Optional.of(closedAccount));

        assertThatThrownBy(() -> service.deposit(ACCOUNT_NUMBER, 25.0))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Account is not active");

        verify(accountRepository, never()).save(any(BankAccount.class));
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void rejectsDepositAndWithdrawalFromAnotherUsersAccount() {
        BankAccount account = activeAccount(ACCOUNT_NUMBER, 100.0, 100000.0, 0.0, OTHER_USER_ID);
        when(accountRepository.findById(ACCOUNT_NUMBER)).thenReturn(Optional.of(account));

        assertThatThrownBy(() -> service.deposit(ACCOUNT_NUMBER, 25.0))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.withdraw(ACCOUNT_NUMBER, 25.0))
                .isInstanceOf(AccessDeniedException.class);

        assertThat(account.getBalance()).isEqualTo(100.0);
        verify(accountRepository, never()).save(any(BankAccount.class));
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void withdrawsAmountAndSavesSuccessfulTransaction() {
        BankAccount account = activeAccount(100.0);
        when(accountRepository.findById(ACCOUNT_NUMBER)).thenReturn(Optional.of(account));
        when(accountRepository.save(any(BankAccount.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        BankAccountResponse response = service.withdraw(ACCOUNT_NUMBER, 25.0);

        assertThat(account.getBalance()).isEqualTo(75.0);
        assertThat(response.getBalance()).isEqualTo(75.0);
        verify(accountRepository).save(account);

        ArgumentCaptor<Transaction> transactionCaptor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository).save(transactionCaptor.capture());
        Transaction transaction = transactionCaptor.getValue();
        assertThat(transaction.getType()).isEqualTo(Transaction.TransactionType.WITHDRAW);
        assertThat(transaction.getStatus()).isEqualTo(Transaction.TransactionStatus.SUCCESS);
        assertThat(transaction.getFromAccount()).isSameAs(account);
        assertThat(transaction.getToAccount()).isNull();
        assertThat(transaction.getAmount()).isEqualTo(25.0);
        assertThat(transaction.getBalanceBefore()).isEqualTo(100.0);
        assertThat(transaction.getBalanceAfter()).isEqualTo(75.0);
    }

    @Test
    void allowsWithdrawalOfExactBalance() {
        BankAccount account = activeAccount(100.0);
        when(accountRepository.findById(ACCOUNT_NUMBER)).thenReturn(Optional.of(account));
        when(accountRepository.save(any(BankAccount.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        BankAccountResponse response = service.withdraw(ACCOUNT_NUMBER, 100.0);

        assertThat(account.getBalance()).isZero();
        assertThat(response.getBalance()).isZero();

        ArgumentCaptor<Transaction> transactionCaptor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository).save(transactionCaptor.capture());
        assertThat(transactionCaptor.getValue().getBalanceBefore()).isEqualTo(100.0);
        assertThat(transactionCaptor.getValue().getBalanceAfter()).isZero();
    }

    @Test
    void rejectsWithdrawalExceedingBalanceWithoutSaving() {
        BankAccount account = activeAccount(100.0);
        when(accountRepository.findById(ACCOUNT_NUMBER)).thenReturn(Optional.of(account));

        assertThatThrownBy(() -> service.withdraw(ACCOUNT_NUMBER, 101.0))
                .isInstanceOf(InsufficientBalanceException.class);

        assertThat(account.getBalance()).isEqualTo(100.0);
        verify(accountRepository, never()).save(any(BankAccount.class));
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void rejectsNullZeroAndNegativeWithdrawalAmountsWithoutLoadingOrSaving() {
        for (Double amount : new Double[]{null, 0.0, -1.0}) {
            assertThatThrownBy(() -> service.withdraw(ACCOUNT_NUMBER, amount))
                    .isInstanceOf(InvalidAmountException.class);
        }

        verifyNoInteractions(accountRepository, transactionRepository);
    }

    @Test
    void rejectsWithdrawalWhenAccountDoesNotExist() {
        when(accountRepository.findById(ACCOUNT_NUMBER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.withdraw(ACCOUNT_NUMBER, 25.0))
                .isInstanceOf(AccountNotFoundException.class);

        verify(accountRepository, never()).save(any(BankAccount.class));
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void rejectsWithdrawalFromFrozenOrClosedAccount() {
        BankAccount frozenAccount = activeAccount(100.0);
        frozenAccount.setAccountStatus(BankAccount.AccountStatus.FROZEN);
        when(accountRepository.findById(ACCOUNT_NUMBER)).thenReturn(Optional.of(frozenAccount));

        assertThatThrownBy(() -> service.withdraw(ACCOUNT_NUMBER, 25.0))
                .isInstanceOf(AccountFrozenException.class)
                .hasMessage("Account is frozen. Contact administrator.");

        BankAccount closedAccount = activeAccount(100.0);
        closedAccount.setAccountStatus(BankAccount.AccountStatus.CLOSED);
        when(accountRepository.findById(ACCOUNT_NUMBER)).thenReturn(Optional.of(closedAccount));

        assertThatThrownBy(() -> service.withdraw(ACCOUNT_NUMBER, 25.0))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Account is not active");

        verify(accountRepository, never()).save(any(BankAccount.class));
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void transfersFundsAndSavesOutgoingAndIncomingTransactions() {
        BankAccount sender = activeAccount(ACCOUNT_NUMBER, 100.0, 50.0, 20.0);
        BankAccount receiver = activeAccount(
                RECEIVER_ACCOUNT_NUMBER,
                50.0,
                100.0,
                0.0,
                OTHER_USER_ID
        );
        when(accountRepository.findById(ACCOUNT_NUMBER)).thenReturn(Optional.of(sender));
        when(accountRepository.findById(RECEIVER_ACCOUNT_NUMBER)).thenReturn(Optional.of(receiver));
        when(accountRepository.save(any(BankAccount.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        BankAccountResponse response = service.transfer(
                ACCOUNT_NUMBER,
                RECEIVER_ACCOUNT_NUMBER,
                30.0,
                "test-password"
        );

        assertThat(sender.getBalance()).isEqualTo(70.0);
        assertThat(sender.getDailyTransferUsed()).isEqualTo(50.0);
        assertThat(receiver.getBalance()).isEqualTo(80.0);
        assertThat(response.getBalance()).isEqualTo(70.0);
        verify(accountRepository, times(2)).save(any(BankAccount.class));

        ArgumentCaptor<Transaction> transactionCaptor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository, times(2)).save(transactionCaptor.capture());
        var transactions = transactionCaptor.getAllValues();

        Transaction outgoing = transactions.get(0);
        assertThat(outgoing.getType()).isEqualTo(Transaction.TransactionType.TRANSFER_OUT);
        assertThat(outgoing.getStatus()).isEqualTo(Transaction.TransactionStatus.SUCCESS);
        assertThat(outgoing.getFromAccount()).isSameAs(sender);
        assertThat(outgoing.getToAccount()).isSameAs(receiver);
        assertThat(outgoing.getAmount()).isEqualTo(30.0);
        assertThat(outgoing.getBalanceBefore()).isEqualTo(100.0);
        assertThat(outgoing.getBalanceAfter()).isEqualTo(70.0);

        Transaction incoming = transactions.get(1);
        assertThat(incoming.getType()).isEqualTo(Transaction.TransactionType.TRANSFER_IN);
        assertThat(incoming.getStatus()).isEqualTo(Transaction.TransactionStatus.SUCCESS);
        assertThat(incoming.getFromAccount()).isSameAs(sender);
        assertThat(incoming.getToAccount()).isSameAs(receiver);
        assertThat(incoming.getAmount()).isEqualTo(30.0);
        assertThat(incoming.getBalanceBefore()).isEqualTo(50.0);
        assertThat(incoming.getBalanceAfter()).isEqualTo(80.0);
    }

    @Test
    void rejectsTransferFromAnotherUsersAccount() {
        BankAccount sender = activeAccount(ACCOUNT_NUMBER, 100.0, 100.0, 0.0, OTHER_USER_ID);
        BankAccount receiver = activeAccount(RECEIVER_ACCOUNT_NUMBER, 50.0, 100.0, 0.0);
        when(accountRepository.findById(ACCOUNT_NUMBER)).thenReturn(Optional.of(sender));
        when(accountRepository.findById(RECEIVER_ACCOUNT_NUMBER)).thenReturn(Optional.of(receiver));

        assertThatThrownBy(() -> service.transfer(ACCOUNT_NUMBER, RECEIVER_ACCOUNT_NUMBER, 10.0))
                .isInstanceOf(AccessDeniedException.class);

        assertThat(sender.getBalance()).isEqualTo(100.0);
        assertThat(receiver.getBalance()).isEqualTo(50.0);
        verify(accountRepository, never()).save(any(BankAccount.class));
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void rejectsMissingOrIdenticalAccountNumbersWithoutLoadingAccounts() {
        assertThatThrownBy(() -> service.transfer(null, RECEIVER_ACCOUNT_NUMBER, 10.0))
                .isInstanceOf(InvalidAmountException.class);
        assertThatThrownBy(() -> service.transfer(ACCOUNT_NUMBER, null, 10.0))
                .isInstanceOf(InvalidAmountException.class);
        assertThatThrownBy(() -> service.transfer(ACCOUNT_NUMBER, ACCOUNT_NUMBER, 10.0))
                .isInstanceOf(InvalidAmountException.class);

        verifyNoInteractions(accountRepository, transactionRepository);
    }

    @Test
    void rejectsNullZeroAndNegativeTransferAmountsWithoutLoadingAccounts() {
        for (Double amount : new Double[]{null, 0.0, -1.0}) {
            assertThatThrownBy(() -> service.transfer(ACCOUNT_NUMBER, RECEIVER_ACCOUNT_NUMBER, amount))
                    .isInstanceOf(InvalidAmountException.class);
        }

        verifyNoInteractions(accountRepository, transactionRepository);
    }

    @Test
    void rejectsTransferWhenSenderDoesNotExist() {
        when(accountRepository.findById(ACCOUNT_NUMBER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.transfer(ACCOUNT_NUMBER, RECEIVER_ACCOUNT_NUMBER, 10.0))
                .isInstanceOf(AccountNotFoundException.class);

        verify(accountRepository, never()).save(any(BankAccount.class));
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void rejectsTransferWhenReceiverDoesNotExist() {
        when(accountRepository.findById(ACCOUNT_NUMBER))
                .thenReturn(Optional.of(activeAccount(ACCOUNT_NUMBER, 100.0, 100.0, 0.0)));
        when(accountRepository.findById(RECEIVER_ACCOUNT_NUMBER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.transfer(ACCOUNT_NUMBER, RECEIVER_ACCOUNT_NUMBER, 10.0))
                .isInstanceOf(AccountNotFoundException.class);

        verify(accountRepository, never()).save(any(BankAccount.class));
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void rejectsTransferWhenEitherAccountIsInactive() {
        BankAccount sender = activeAccount(ACCOUNT_NUMBER, 100.0, 100.0, 0.0);
        BankAccount receiver = activeAccount(RECEIVER_ACCOUNT_NUMBER, 50.0, 100.0, 0.0);
        when(accountRepository.findById(ACCOUNT_NUMBER)).thenReturn(Optional.of(sender));
        when(accountRepository.findById(RECEIVER_ACCOUNT_NUMBER)).thenReturn(Optional.of(receiver));

        sender.setAccountStatus(BankAccount.AccountStatus.FROZEN);
        assertThatThrownBy(() -> service.transfer(ACCOUNT_NUMBER, RECEIVER_ACCOUNT_NUMBER, 10.0))
                .isInstanceOf(AccountFrozenException.class)
                .hasMessage("Account is frozen. Contact administrator.");

        sender.setAccountStatus(BankAccount.AccountStatus.ACTIVE);
        receiver.setAccountStatus(BankAccount.AccountStatus.FROZEN);
        assertThatThrownBy(() -> service.transfer(ACCOUNT_NUMBER, RECEIVER_ACCOUNT_NUMBER, 10.0))
                .isInstanceOf(AccountFrozenException.class)
                .hasMessage("Account is frozen. Contact administrator.");

        receiver.setAccountStatus(BankAccount.AccountStatus.CLOSED);
        assertThatThrownBy(() -> service.transfer(ACCOUNT_NUMBER, RECEIVER_ACCOUNT_NUMBER, 10.0))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Account is not active");

        verify(accountRepository, never()).save(any(BankAccount.class));
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void rejectsTransferExceedingSenderBalanceWithoutSaving() {
        BankAccount sender = activeAccount(ACCOUNT_NUMBER, 10.0, 100.0, 0.0);
        BankAccount receiver = activeAccount(RECEIVER_ACCOUNT_NUMBER, 50.0, 100.0, 0.0);
        when(accountRepository.findById(ACCOUNT_NUMBER)).thenReturn(Optional.of(sender));
        when(accountRepository.findById(RECEIVER_ACCOUNT_NUMBER)).thenReturn(Optional.of(receiver));

        assertThatThrownBy(() -> service.transfer(ACCOUNT_NUMBER, RECEIVER_ACCOUNT_NUMBER, 11.0))
                .isInstanceOf(InsufficientBalanceException.class);

        assertThat(sender.getBalance()).isEqualTo(10.0);
        assertThat(receiver.getBalance()).isEqualTo(50.0);
        assertThat(sender.getDailyTransferUsed()).isZero();
        verify(accountRepository, never()).save(any(BankAccount.class));
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void rejectsTransferExceedingDailyLimitWithoutSaving() {
        BankAccount sender = activeAccount(ACCOUNT_NUMBER, 100.0, 100.0, 80.0);
        BankAccount receiver = activeAccount(RECEIVER_ACCOUNT_NUMBER, 50.0, 100.0, 0.0);
        when(accountRepository.findById(ACCOUNT_NUMBER)).thenReturn(Optional.of(sender));
        when(accountRepository.findById(RECEIVER_ACCOUNT_NUMBER)).thenReturn(Optional.of(receiver));

        assertThatThrownBy(() -> service.transfer(ACCOUNT_NUMBER, RECEIVER_ACCOUNT_NUMBER, 21.0))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Daily transfer limit exceeded");

        assertThat(sender.getBalance()).isEqualTo(100.0);
        assertThat(sender.getDailyTransferUsed()).isEqualTo(80.0);
        assertThat(receiver.getBalance()).isEqualTo(50.0);
        verify(accountRepository, never()).save(any(BankAccount.class));
        verifyNoInteractions(transactionRepository);
    }

    private BankAccount activeAccount(double balance) {
        return activeAccount(ACCOUNT_NUMBER, balance, 100000.0, 0.0);
    }

    private BankAccount activeAccount(Long accountNumber, double balance, double limit, double used) {
        return activeAccount(accountNumber, balance, limit, used, OWNER_USER_ID);
    }

    private BankAccount activeAccount(
            Long accountNumber,
            double balance,
            double limit,
            double used,
            Long ownerUserId
    ) {
        BankAccount account = new BankAccount();
        account.setAccountNumber(accountNumber);
        account.setAccountHolderName("Test Account");
        account.setBalance(balance);
        account.setDailyTransferLimit(limit);
        account.setDailyTransferUsed(used);
        User owner = new User();
        owner.setId(ownerUserId);
        account.setUser(owner);
        return account;
    }
}
