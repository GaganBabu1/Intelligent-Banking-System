package com.banking.config;

import com.banking.entity.User;
import com.banking.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class AdminSeeder implements CommandLineRunner {

    private static final Logger logger = LoggerFactory.getLogger(AdminSeeder.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminEmail;
    private final String adminPassword;

    public AdminSeeder(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.admin.email:}") String adminEmail,
            @Value("${app.admin.password:}") String adminPassword
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(String... args) {
        if (adminEmail == null || adminEmail.isBlank()
                || adminPassword == null || adminPassword.isBlank()) {
            logger.warn("Admin seeding skipped: app.admin.email and app.admin.password must be configured");
            return;
        }

        String normalizedEmail = adminEmail.trim();
        if (userRepository.existsByEmail(normalizedEmail)) {
            logger.info("Admin seeding skipped because an account already exists for the configured email");
            return;
        }

        User admin = new User();
        admin.setFirstName("BankHub");
        admin.setLastName("Administrator");
        admin.setEmail(normalizedEmail);
        admin.setPassword(passwordEncoder.encode(adminPassword));
        admin.setRole(User.Role.ADMIN);
        admin.setEnabled(true);
        admin.setAccountNonLocked(true);
        userRepository.save(admin);

        logger.info("Initial admin user seeded");
    }
}
