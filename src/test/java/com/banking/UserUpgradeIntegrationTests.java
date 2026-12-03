package com.banking;

import com.banking.entity.BankAccount;
import com.banking.entity.User;
import com.banking.repository.BankAccountRepository;
import com.banking.repository.TransactionRepository;
import com.banking.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "app.ai.api-key=")
@Transactional
class UserUpgradeIntegrationTests {

    private static final String PASSWORD = "valid-test-password";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private BankAccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User owner;
    private BankAccount sourceAccount;
    private BankAccount secondOwnerAccount;
    private BankAccount destinationAccount;

    @BeforeEach
    void setUp() {
        owner = userRepository.saveAndFlush(createUser("owner", passwordEncoder.encode(PASSWORD)));
        User recipient = userRepository.saveAndFlush(createUser("recipient", "not-used"));
        sourceAccount = accountRepository.saveAndFlush(
                createAccount(owner, "Owner account", 50_000.0, 60_000.0)
        );
        sourceAccount.setDailyTransferUsed(500.0);
        accountRepository.saveAndFlush(sourceAccount);
        secondOwnerAccount = accountRepository.saveAndFlush(
                createAccount(owner, "Second owner account", 20_000.0, 40_000.0)
        );
        secondOwnerAccount.setDailyTransferUsed(500.0);
        accountRepository.saveAndFlush(secondOwnerAccount);
        destinationAccount = accountRepository.saveAndFlush(
                createAccount(recipient, "Recipient account", 100.0, 100_000.0)
        );
    }

    @Test
    void duplicateDepositKeyReplaysResponseWithoutCreditingTwice() throws Exception {
        String key = "deposit-" + UUID.randomUUID();
        String body = """
                {"accountNumber": %d, "amount": 10.0}
                """.formatted(sourceAccount.getAccountNumber());

        mockMvc.perform(post("/api/accounts/deposit")
                        .with(asUser())
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(50_010.0));

        mockMvc.perform(post("/api/accounts/deposit")
                        .with(asUser())
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(50_010.0));

        assertThat(
                accountRepository.findById(sourceAccount.getAccountNumber()).orElseThrow().getBalance()
        ).isEqualTo(50_010.0);
        assertThat(
                transactionRepository.findTransactionsByAccount(
                        sourceAccount.getAccountNumber(),
                        org.springframework.data.domain.PageRequest.of(0, 10)
                ).getTotalElements()
        ).isEqualTo(1);
    }

    @Test
    void highValueTransferRequiresPasswordAndAcceptsValidPassword() throws Exception {
        String transfer = """
                {
                  "fromAccount": %d,
                  "toAccount": %d,
                  "amount": 25000.0
                }
                """.formatted(sourceAccount.getAccountNumber(), destinationAccount.getAccountNumber());

        mockMvc.perform(post("/api/accounts/transfer")
                        .with(asUser())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transfer))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message")
                        .value("Password confirmation required for high-value transfer"));

        String invalidPasswordTransfer = """
                {
                  "fromAccount": %d,
                  "toAccount": %d,
                  "amount": 25000.0,
                  "confirmPassword": "incorrect-password"
                }
                """.formatted(sourceAccount.getAccountNumber(), destinationAccount.getAccountNumber());
        mockMvc.perform(post("/api/accounts/transfer")
                        .with(asUser())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPasswordTransfer))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Invalid password"));

        String confirmedTransfer = """
                {
                  "fromAccount": %d,
                  "toAccount": %d,
                  "amount": 25000.0,
                  "confirmPassword": "%s"
                }
                """.formatted(
                sourceAccount.getAccountNumber(),
                destinationAccount.getAccountNumber(),
                PASSWORD
        );

        mockMvc.perform(post("/api/accounts/transfer")
                        .with(asUser())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(confirmedTransfer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(25_000.0));
    }

    @Test
    void transferAtEightyPercentOfRemainingLimitRequiresPassword() throws Exception {
        sourceAccount.setDailyTransferLimit(20_000.0);
        accountRepository.saveAndFlush(sourceAccount);
        String transfer = """
                {
                  "fromAccount": %d,
                  "toAccount": %d,
                  "amount": 16000.0
                }
                """.formatted(sourceAccount.getAccountNumber(), destinationAccount.getAccountNumber());

        mockMvc.perform(post("/api/accounts/transfer")
                        .with(asUser())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transfer))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message")
                        .value("Password confirmation required for high-value transfer"));
    }

    @Test
    void ledgerInsightsEndpointReturnsFallbackWhenAiKeyIsUnavailable() throws Exception {
        mockMvc.perform(get("/api/accounts/insights").with(asUser()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.insight").isNotEmpty())
                .andExpect(jsonPath("$.aiGenerated").value(false))
                .andExpect(jsonPath("$.dailyLimitUsagePercent").value(1.0));
    }

    private User createUser(String name, String password) {
        User user = new User();
        user.setFirstName(name);
        user.setLastName("Test");
        user.setEmail(name + "-" + UUID.randomUUID() + "@example.com");
        user.setPassword(password);
        user.setRole(User.Role.USER);
        user.setEnabled(true);
        user.setAccountNonLocked(true);
        user.setCreatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        return user;
    }

    private BankAccount createAccount(User user, String name, double balance, double limit) {
        BankAccount account = new BankAccount();
        account.setUser(user);
        account.setAccountHolderName(name);
        account.setBalance(balance);
        account.setDailyTransferLimit(limit);
        account.setDailyTransferUsed(0.0);
        account.setAccountStatus(BankAccount.AccountStatus.ACTIVE);
        account.setCreatedAt(LocalDateTime.now());
        account.setUpdatedAt(LocalDateTime.now());
        return account;
    }

    private RequestPostProcessor asUser() {
        var authentication = new UsernamePasswordAuthenticationToken(
                owner.getEmail(),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
        authentication.setDetails(owner.getId());
        return SecurityMockMvcRequestPostProcessors.authentication(authentication);
    }
}
