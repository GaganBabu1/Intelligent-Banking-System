package com.banking;

import com.banking.entity.BankAccount;
import com.banking.entity.Transaction;
import com.banking.entity.User;
import com.banking.repository.BankAccountRepository;
import com.banking.repository.TransactionRepository;
import com.banking.repository.UserRepository;
import com.banking.services.TransactionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class TransactionPersistenceTests {

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private BankAccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private BankAccount sender;
    private BankAccount receiver;

    @BeforeEach
    void setUp() {
        User user = userRepository.saveAndFlush(createUser());
        sender = accountRepository.saveAndFlush(createAccount(user, 100.0, 20.0));
        receiver = accountRepository.saveAndFlush(createAccount(user, 50.0, 0.0));

        var authentication = new UsernamePasswordAuthenticationToken(
                user.getEmail(),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
        authentication.setDetails(user.getId());
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.execute(
                "ALTER TABLE transactions DROP CONSTRAINT IF EXISTS reject_transfer_in"
        );
        SecurityContextHolder.clearContext();
    }

    @Test
    void commitsBothAccountBalancesAndTransferRecords() {
        transactionService.transfer(sender.getAccountNumber(), receiver.getAccountNumber(), 30.0);

        BankAccount persistedSender = accountRepository.findById(sender.getAccountNumber())
                .orElseThrow();
        BankAccount persistedReceiver = accountRepository.findById(receiver.getAccountNumber())
                .orElseThrow();

        assertThat(persistedSender.getBalance()).isEqualTo(70.0);
        assertThat(persistedSender.getDailyTransferUsed()).isEqualTo(50.0);
        assertThat(persistedReceiver.getBalance()).isEqualTo(80.0);

        var transferRecords = transactionRepository
                .findTransactionsByAccount(sender.getAccountNumber(), PageRequest.of(0, 10))
                .getContent();
        assertThat(transferRecords)
                .extracting(Transaction::getType)
                .containsExactlyInAnyOrder(
                        Transaction.TransactionType.TRANSFER_OUT,
                        Transaction.TransactionType.TRANSFER_IN
                );
    }

    @Test
    void rollsBackAccountUpdatesAndOutgoingRecordWhenIncomingInsertFails() {
        String rejectedDescription = "Transfer from account " + sender.getAccountNumber();
        jdbcTemplate.execute("ALTER TABLE transactions ADD CONSTRAINT reject_transfer_in "
                + "CHECK (description <> '" + rejectedDescription + "')");

        assertThatThrownBy(() ->
                transactionService.transfer(sender.getAccountNumber(), receiver.getAccountNumber(), 30.0)
        ).isInstanceOf(DataIntegrityViolationException.class);

        BankAccount persistedSender = accountRepository.findById(sender.getAccountNumber())
                .orElseThrow();
        BankAccount persistedReceiver = accountRepository.findById(receiver.getAccountNumber())
                .orElseThrow();

        assertThat(persistedSender.getBalance()).isEqualTo(100.0);
        assertThat(persistedSender.getDailyTransferUsed()).isEqualTo(20.0);
        assertThat(persistedReceiver.getBalance()).isEqualTo(50.0);
        assertThat(transactionRepository
                .findTransactionsByAccount(sender.getAccountNumber(), PageRequest.of(0, 10))
                .getTotalElements()).isZero();
    }

    private User createUser() {
        User user = new User();
        user.setFirstName("Rollback");
        user.setLastName("Test");
        user.setEmail("rollback-" + UUID.randomUUID() + "@example.com");
        user.setPassword("test-password");
        user.setRole(User.Role.USER);
        user.setEnabled(true);
        user.setAccountNonLocked(true);
        user.setCreatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        return user;
    }

    private BankAccount createAccount(User user, double balance, double dailyTransferUsed) {
        BankAccount account = new BankAccount();
        account.setUser(user);
        account.setAccountHolderName("Rollback Test");
        account.setBalance(balance);
        account.setDailyTransferLimit(100000.0);
        account.setDailyTransferUsed(dailyTransferUsed);
        account.setAccountStatus(BankAccount.AccountStatus.ACTIVE);
        account.setCreatedAt(LocalDateTime.now());
        account.setUpdatedAt(LocalDateTime.now());
        return account;
    }
}
