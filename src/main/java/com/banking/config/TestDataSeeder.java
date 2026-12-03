package com.banking.config;

import com.banking.entity.BankAccount;
import com.banking.entity.Transaction;
import com.banking.entity.User;
import com.banking.repository.BankAccountRepository;
import com.banking.repository.TransactionRepository;
import com.banking.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Component
@Profile("testdata")
public class TestDataSeeder implements CommandLineRunner {

    private static final Logger logger = LoggerFactory.getLogger(TestDataSeeder.class);
    private static final String TEST_DATABASE_URL =
            "jdbc:mysql://127.0.0.1:3306/intelligent_banking_test_db";

    private final UserRepository userRepository;
    private final BankAccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final PasswordEncoder passwordEncoder;
    private final String datasourceUrl;
    private final String purneshPassword;
    private final String manojPassword;
    private final String navyaPassword;

    public TestDataSeeder(
            UserRepository userRepository,
            BankAccountRepository accountRepository,
            TransactionRepository transactionRepository,
            PasswordEncoder passwordEncoder,
            @Value("${spring.datasource.url:}") String datasourceUrl,
            @Value("${app.testdata.users.purnesh.password:}") String purneshPassword,
            @Value("${app.testdata.users.manoj.password:}") String manojPassword,
            @Value("${app.testdata.users.navya.password:}") String navyaPassword
    ) {
        this.userRepository = userRepository;
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.passwordEncoder = passwordEncoder;
        this.datasourceUrl = datasourceUrl;
        this.purneshPassword = purneshPassword;
        this.manojPassword = manojPassword;
        this.navyaPassword = navyaPassword;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (!TEST_DATABASE_URL.equals(datasourceUrl)) {
            throw new IllegalStateException(
                    "The testdata profile may only seed intelligent_banking_test_db on localhost"
            );
        }

        List<FixtureUser> fixtures = List.of(
                new FixtureUser("purnesh@gmail.com", "Purnesh", "Test", purneshPassword),
                new FixtureUser("manoj@gmail.com", "Manoj", "Test", manojPassword),
                new FixtureUser("navya@gmail.com", "Navya", "Test", navyaPassword)
        );

        if (fixtures.stream().anyMatch(user -> user.password().isBlank())) {
            logger.warn("Test data seeding skipped: configure all app.testdata.users.*.password values");
            return;
        }

        long existingUsers = fixtures.stream()
                .filter(user -> userRepository.existsByEmail(user.email()))
                .count();
        if (existingUsers == fixtures.size()) {
            logger.info("Test fixture users already exist; skipping seed");
            return;
        }
        if (existingUsers > 0) {
            throw new IllegalStateException(
                    "Test fixture data is incomplete in the test database; clear only the test schema before reseeding"
            );
        }

        List<User> users = fixtures.stream().map(this::createUser).toList();
        User purnesh = users.get(0);
        User manoj = users.get(1);
        User navya = users.get(2);

        BankAccount purneshAccount = createAccount(purnesh, 35_000.0, 80_000.0);
        BankAccount manojAccount = createAccount(manoj, 95_500.0, 0.0);
        BankAccount navyaAccount = createAccount(navya, 78_250.0, 0.0);

        LocalDateTime now = LocalDateTime.now();
        List<Transaction> transactions = new ArrayList<>();
        transactions.add(deposit(purneshAccount, 120_000.0, 120_000.0, now.minusDays(7)));
        transactions.add(withdrawal(purneshAccount, 5_000.0, 120_000.0, 115_000.0, now.minusMinutes(50)));

        transactions.add(deposit(manojAccount, 20_000.0, 20_000.0, now.minusDays(7)));
        transactions.add(withdrawal(manojAccount, 4_500.0, 20_000.0, 15_500.0, now.minusDays(2)));

        transactions.add(deposit(navyaAccount, 80_000.0, 78_250.0, now.minusDays(7)));
        transactions.add(withdrawal(navyaAccount, 1_750.0, 80_000.0, 78_250.0, now.minusDays(1)));

        transfer(
                transactions,
                purneshAccount,
                manojAccount,
                10_000.0,
                115_000.0,
                15_500.0,
                now.minusMinutes(40)
        );
        transfer(
                transactions,
                purneshAccount,
                manojAccount,
                15_000.0,
                105_000.0,
                25_500.0,
                now.minusMinutes(30)
        );
        transfer(
                transactions,
                purneshAccount,
                manojAccount,
                55_000.0,
                90_000.0,
                40_500.0,
                now.minusMinutes(20)
        );
        transactionRepository.saveAll(transactions);
        logger.info("Sample users, accounts, and transaction activity seeded into the local test database");
    }

    private User createUser(FixtureUser fixture) {
        User user = new User();
        user.setFirstName(fixture.firstName());
        user.setLastName(fixture.lastName());
        user.setEmail(fixture.email());
        user.setPassword(passwordEncoder.encode(fixture.password()));
        user.setRole(User.Role.USER);
        user.setEnabled(true);
        user.setAccountNonLocked(true);
        return userRepository.save(user);
    }

    private BankAccount createAccount(User user, double balance, double dailyTransferUsed) {
        BankAccount account = new BankAccount();
        account.setUser(user);
        account.setAccountHolderName(user.getFirstName() + " " + user.getLastName());
        account.setBalance(balance);
        account.setDailyTransferLimit(100_000.0);
        account.setDailyTransferUsed(dailyTransferUsed);
        account.setAccountStatus(BankAccount.AccountStatus.ACTIVE);
        return accountRepository.save(account);
    }

    private Transaction deposit(
            BankAccount account,
            double amount,
            double balanceAfter,
            LocalDateTime createdAt
    ) {
        return transaction(
                null,
                account,
                amount,
                Transaction.TransactionType.DEPOSIT,
                0.0,
                balanceAfter,
                "Test opening deposit",
                createdAt
        );
    }

    private Transaction withdrawal(
            BankAccount account,
            double amount,
            double balanceBefore,
            double balanceAfter,
            LocalDateTime createdAt
    ) {
        return transaction(
                account,
                null,
                amount,
                Transaction.TransactionType.WITHDRAW,
                balanceBefore,
                balanceAfter,
                "Test withdrawal",
                createdAt
        );
    }

    private void transfer(
            List<Transaction> transactions,
            BankAccount fromAccount,
            BankAccount toAccount,
            double amount,
            double senderBalanceBefore,
            double recipientBalanceBefore,
            LocalDateTime createdAt
    ) {
        transactions.add(transaction(
                fromAccount,
                toAccount,
                amount,
                Transaction.TransactionType.TRANSFER_OUT,
                senderBalanceBefore,
                senderBalanceBefore - amount,
                "Test transfer to account " + toAccount.getAccountNumber(),
                createdAt
        ));
        transactions.add(transaction(
                fromAccount,
                toAccount,
                amount,
                Transaction.TransactionType.TRANSFER_IN,
                recipientBalanceBefore,
                recipientBalanceBefore + amount,
                "Test transfer from account " + fromAccount.getAccountNumber(),
                createdAt
        ));
    }

    private Transaction transaction(
            BankAccount fromAccount,
            BankAccount toAccount,
            double amount,
            Transaction.TransactionType type,
            double balanceBefore,
            double balanceAfter,
            String description,
            LocalDateTime createdAt
    ) {
        Transaction transaction = new Transaction();
        transaction.setFromAccount(fromAccount);
        transaction.setToAccount(toAccount);
        transaction.setAmount(amount);
        transaction.setType(type);
        transaction.setStatus(Transaction.TransactionStatus.SUCCESS);
        transaction.setBalanceBefore(balanceBefore);
        transaction.setBalanceAfter(balanceAfter);
        transaction.setDescription(description);
        transaction.setCreatedAt(createdAt);
        return transaction;
    }

    private record FixtureUser(String email, String firstName, String lastName, String password) {
    }
}
