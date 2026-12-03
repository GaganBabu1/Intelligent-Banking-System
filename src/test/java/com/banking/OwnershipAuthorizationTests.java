package com.banking;

import com.banking.entity.BankAccount;
import com.banking.entity.Transaction;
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
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class OwnershipAuthorizationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private BankAccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    private User owner;
    private User otherUser;
    private BankAccount ownerAccount;
    private BankAccount otherAccount;
    private String otherTransactionRef;

    @BeforeEach
    void setUp() {
        owner = userRepository.saveAndFlush(createUser("owner"));
        otherUser = userRepository.saveAndFlush(createUser("other"));
        ownerAccount = accountRepository.saveAndFlush(createAccount(owner, "Owner account"));
        otherAccount = accountRepository.saveAndFlush(createAccount(otherUser, "Other account"));

        Transaction transaction = new Transaction();
        transaction.setTransactionRef(UUID.randomUUID().toString());
        transaction.setToAccount(otherAccount);
        transaction.setAmount(10.0);
        transaction.setType(Transaction.TransactionType.DEPOSIT);
        transaction.setStatus(Transaction.TransactionStatus.SUCCESS);
        transaction.setCreatedAt(LocalDateTime.now());
        otherTransactionRef = transactionRepository.saveAndFlush(transaction).getTransactionRef();
    }

    @Test
    void userCannotReadAnotherUsersAccountOrAccountList() throws Exception {
        mockMvc.perform(get("/api/accounts/{id}", otherAccount.getAccountNumber())
                        .with(asUser(owner)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/accounts/user/{userId}", otherUser.getId())
                        .with(asUser(owner)))
                .andExpect(status().isForbidden());
    }

    @Test
    void userCannotDepositOrWithdrawFromAnotherUsersAccount() throws Exception {
        String request = """
                {"accountNumber": %d, "amount": 10.0}
                """.formatted(otherAccount.getAccountNumber());

        mockMvc.perform(post("/api/accounts/deposit")
                        .with(asUser(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/accounts/withdraw")
                        .with(asUser(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isForbidden());
    }

    @Test
    void frozenAccountRejectsDepositWithForbiddenMessage() throws Exception {
        ownerAccount.setAccountStatus(BankAccount.AccountStatus.FROZEN);
        accountRepository.saveAndFlush(ownerAccount);
        String request = """
                {"accountNumber": %d, "amount": 10.0}
                """.formatted(ownerAccount.getAccountNumber());

        mockMvc.perform(post("/api/accounts/deposit")
                        .with(asUser(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message")
                        .value("Account is frozen. Contact administrator."));
    }

    @Test
    void userCannotTransferFromAnotherUsersAccount() throws Exception {
        String request = """
                {"fromAccount": %d, "toAccount": %d, "amount": 10.0}
                """.formatted(otherAccount.getAccountNumber(), ownerAccount.getAccountNumber());

        mockMvc.perform(post("/api/accounts/transfer")
                        .with(asUser(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isForbidden());
    }

    @Test
    void userCannotReadAnotherUsersTransactionHistoryOrDetails() throws Exception {
        mockMvc.perform(get("/api/accounts/{id}/transactions", otherAccount.getAccountNumber())
                        .with(asUser(owner)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/accounts/{id}/transactions/outgoing", otherAccount.getAccountNumber())
                        .with(asUser(owner)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/accounts/{id}/transactions/incoming", otherAccount.getAccountNumber())
                        .with(asUser(owner)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/accounts/transaction/{transactionRef}", otherTransactionRef)
                        .with(asUser(owner)))
                .andExpect(status().isForbidden());
    }

    @Test
    void userCannotReadOrUpdateAnotherUsersProfile() throws Exception {
        mockMvc.perform(get("/api/user/profile/{userId}", otherUser.getId())
                        .with(asUser(owner)))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/user/profile/{userId}", otherUser.getId())
                        .with(asUser(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "firstName": "Changed",
                                  "lastName": "Name",
                                  "phoneNumber": "1234567890",
                                  "address": "New address"
                                }
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void ownerAndAdminCanReadAccount() throws Exception {
        mockMvc.perform(get("/api/accounts/{id}", ownerAccount.getAccountNumber())
                        .with(asUser(owner)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/accounts/{id}", otherAccount.getAccountNumber())
                        .with(asAdmin()))
                .andExpect(status().isOk());
    }

    private User createUser(String name) {
        User user = new User();
        user.setFirstName(name);
        user.setLastName("Test");
        user.setEmail(name + "-" + UUID.randomUUID() + "@example.com");
        user.setPassword("test-password");
        user.setRole(User.Role.USER);
        user.setEnabled(true);
        user.setAccountNonLocked(true);
        user.setCreatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        return user;
    }

    private BankAccount createAccount(User user, String holderName) {
        BankAccount account = new BankAccount();
        account.setUser(user);
        account.setAccountHolderName(holderName);
        account.setBalance(100.0);
        account.setDailyTransferLimit(100000.0);
        account.setDailyTransferUsed(0.0);
        account.setAccountStatus(BankAccount.AccountStatus.ACTIVE);
        account.setCreatedAt(LocalDateTime.now());
        account.setUpdatedAt(LocalDateTime.now());
        return account;
    }

    private RequestPostProcessor asUser(User user) {
        return asPrincipal(user.getId(), "USER");
    }

    private RequestPostProcessor asAdmin() {
        return asPrincipal(null, "ADMIN");
    }

    private RequestPostProcessor asPrincipal(Long userId, String role) {
        var authentication = new UsernamePasswordAuthenticationToken(
                "test-principal",
                null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role))
        );
        authentication.setDetails(userId);
        return SecurityMockMvcRequestPostProcessors.authentication(authentication);
    }
}
