package com.banking;

import com.banking.config.AdminSeeder;
import com.banking.dto.AuthResponse;
import com.banking.dto.LoginRequest;
import com.banking.entity.User;
import com.banking.repository.UserRepository;
import com.banking.security.JwtTokenProvider;
import com.banking.services.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "app.admin.email=seeded-admin@example.com",
        "app.admin.password=TestAdminPassword123!"
})
class AdminSeederTests {

    @Autowired
    private AdminSeeder adminSeeder;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UserService userService;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Test
    void seedsAdminWithEncodedPasswordAndIsIdempotent() {
        User admin = userRepository.findByEmail("seeded-admin@example.com")
                .orElseThrow();
        long userCountAfterStartup = userRepository.count();

        assertEquals(User.Role.ADMIN, admin.getRole());
        assertNotEquals("TestAdminPassword123!", admin.getPassword());
        assertTrue(passwordEncoder.matches("TestAdminPassword123!", admin.getPassword()));

        adminSeeder.run();

        assertEquals(userCountAfterStartup, userRepository.count());
    }

    @Test
    void seededAdminLoginResponseAndAccessTokenContainAdminRole() {
        LoginRequest request = new LoginRequest();
        request.setEmail("seeded-admin@example.com");
        request.setPassword("TestAdminPassword123!");

        AuthResponse response = userService.login(request);

        assertEquals("ADMIN", response.getRole());
        assertEquals("ADMIN", jwtTokenProvider.getRoleFromToken(response.getAccessToken()));
    }

    @Test
    void skipsSeedingWhenCredentialsAreBlank() {
        UserRepository repository = mock(UserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);

        new AdminSeeder(repository, encoder, " ", "").run();

        verifyNoInteractions(repository, encoder);
    }
}
