package com.banking;

import com.banking.entity.BankAccount;
import com.banking.entity.Transaction;
import com.banking.entity.User;
import com.banking.repository.BankAccountRepository;
import com.banking.repository.TransactionRepository;
import com.banking.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AnomalyFreezeClosedAccountTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private BankAccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    private User user;
    private BankAccount account;
    private Transaction anomaly;

    @BeforeEach
    void setUp() {
        user = userRepository.saveAndFlush(createUser());
        account = accountRepository.saveAndFlush(createAccount(user));

        anomaly = new Transaction();
        anomaly.setFromAccount(account);
        anomaly.setType(Transaction.TransactionType.WITHDRAW);
        anomaly.setStatus(Transaction.TransactionStatus.SUCCESS);
        anomaly.setAmount(600.0);
        anomaly.setCreatedAt(LocalDateTime.now().minusMinutes(1));
        anomaly.setResolutionStatus(Transaction.ResolutionStatus.PENDING_REVIEW);
        anomaly = transactionRepository.saveAndFlush(anomaly);

        account.setAccountStatus(BankAccount.AccountStatus.CLOSED);
        accountRepository.saveAndFlush(account);
    }

    @AfterEach
    void cleanUp() {
        if (anomaly != null && anomaly.getId() != null) {
            transactionRepository.deleteById(anomaly.getId());
        }
        if (account != null && account.getAccountNumber() != null) {
            accountRepository.deleteById(account.getAccountNumber());
        }
        if (user != null && user.getId() != null) {
            userRepository.deleteById(user.getId());
        }
    }

    @Test
    void anomalyFreezeReturnsConflictAndLeavesClosedAccountPending() throws Exception {
        mockMvc.perform(post("/api/admin/anomalies/{id}/freeze", anomaly.getId())
                        .with(SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Cannot freeze a closed account."));

        BankAccount persistedAccount = accountRepository.findById(account.getAccountNumber())
                .orElseThrow();
        Transaction persistedAnomaly = transactionRepository.findById(anomaly.getId())
                .orElseThrow();

        assertThat(persistedAccount.getAccountStatus()).isEqualTo(BankAccount.AccountStatus.CLOSED);
        assertThat(persistedAnomaly.getResolutionStatus())
                .isEqualTo(Transaction.ResolutionStatus.PENDING_REVIEW);
        assertThat(persistedAnomaly.getReviewedAt()).isNull();
        assertThat(persistedAnomaly.getReviewedBy()).isNull();
    }

    private User createUser() {
        User user = new User();
        user.setFirstName("Anomaly");
        user.setLastName("EdgeCase");
        user.setEmail("anomaly-" + UUID.randomUUID() + "@example.com");
        user.setPassword("test-password");
        user.setRole(User.Role.USER);
        user.setEnabled(true);
        user.setAccountNonLocked(true);
        user.setCreatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        return user;
    }

    private BankAccount createAccount(User owner) {
        BankAccount account = new BankAccount();
        account.setUser(owner);
        account.setAccountHolderName("Anomaly Edge Case");
        account.setBalance(1000.0);
        account.setDailyTransferLimit(100.0);
        account.setDailyTransferUsed(80.0);
        account.setAccountStatus(BankAccount.AccountStatus.ACTIVE);
        account.setCreatedAt(LocalDateTime.now());
        account.setUpdatedAt(LocalDateTime.now());
        return account;
    }
}
