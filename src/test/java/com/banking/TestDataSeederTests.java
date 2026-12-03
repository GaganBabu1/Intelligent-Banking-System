package com.banking;

import com.banking.config.TestDataSeeder;
import com.banking.repository.BankAccountRepository;
import com.banking.repository.TransactionRepository;
import com.banking.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class TestDataSeederTests {

    @Test
    void refusesToSeedWhenDatasourceIsNotTheLocalTestDatabase() {
        UserRepository userRepository = mock(UserRepository.class);
        BankAccountRepository accountRepository = mock(BankAccountRepository.class);
        TransactionRepository transactionRepository = mock(TransactionRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        TestDataSeeder seeder = new TestDataSeeder(
                userRepository,
                accountRepository,
                transactionRepository,
                passwordEncoder,
                "jdbc:mysql://production.example.com:3306/banking",
                "password",
                "password",
                "password"
        );

        assertThrows(IllegalStateException.class, () -> seeder.run());
        verifyNoInteractions(userRepository, accountRepository, transactionRepository, passwordEncoder);
    }
}
