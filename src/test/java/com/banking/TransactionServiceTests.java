package com.banking;

import com.banking.dto.BankAccountResponse;
import com.banking.entity.BankAccount;
import com.banking.entity.Transaction;
import com.banking.exception.AccountNotFoundException;
import com.banking.exception.InsufficientBalanceException;
import com.banking.exception.InvalidAmountException;
import com.banking.repository.BankAccountRepository;
import com.banking.repository.TransactionRepository;
import com.banking.services.TransactionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TransactionServiceTests {

    private static final Long ACCOUNT_NUMBER = 123456L;

    private BankAccountRepository accountRepository;
    private TransactionRepository transactionRepository;
    private TransactionService service;

    @BeforeEach
    void setUp() {
        accountRepository = mock(BankAccountRepository.class);
        transactionRepository = mock(TransactionRepository.class);
        service = new TransactionService(accountRepository, transactionRepository);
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
    void rejectsDepositWhenAccountDoesNotExist() {
        when(accountRepository.findById(ACCOUNT_NUMBER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deposit(ACCOUNT_NUMBER, 25.0))
                .isInstanceOf(AccountNotFoundException.class);

        verify(accountRepository, never()).save(any(BankAccount.class));
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void rejectsDepositToFrozenOrClosedAccount() {
        for (BankAccount.AccountStatus status : new BankAccount.AccountStatus[]{
                BankAccount.AccountStatus.FROZEN,
                BankAccount.AccountStatus.CLOSED
        }) {
            BankAccount account = activeAccount(100.0);
            account.setAccountStatus(status);
            when(accountRepository.findById(ACCOUNT_NUMBER)).thenReturn(Optional.of(account));

            assertThatThrownBy(() -> service.deposit(ACCOUNT_NUMBER, 25.0))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("Account is not active");
        }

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
        for (BankAccount.AccountStatus status : new BankAccount.AccountStatus[]{
                BankAccount.AccountStatus.FROZEN,
                BankAccount.AccountStatus.CLOSED
        }) {
            BankAccount account = activeAccount(100.0);
            account.setAccountStatus(status);
            when(accountRepository.findById(ACCOUNT_NUMBER)).thenReturn(Optional.of(account));

            assertThatThrownBy(() -> service.withdraw(ACCOUNT_NUMBER, 25.0))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("Account is not active");
        }

        verify(accountRepository, never()).save(any(BankAccount.class));
        verifyNoInteractions(transactionRepository);
    }

    private BankAccount activeAccount(double balance) {
        BankAccount account = new BankAccount();
        account.setAccountNumber(ACCOUNT_NUMBER);
        account.setAccountHolderName("Test Account");
        account.setBalance(balance);
        return account;
    }
}
