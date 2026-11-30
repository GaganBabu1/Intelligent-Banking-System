package com.banking.services;

import com.banking.dto.AuthResponse;
import com.banking.dto.LoginRequest;
import com.banking.dto.RegisterRequest;
import com.banking.entity.User;
import com.banking.repository.UserRepository;
import com.banking.security.JwtTokenProvider;
import com.banking.security.OwnershipAuthorizationService;
import com.banking.dto.UpdateProfileRequest;
import com.banking.dto.UserDTO;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@Transactional
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final AuthenticationManager authenticationManager;
    private final OwnershipAuthorizationService ownershipAuthorizationService;

    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenProvider jwtTokenProvider,
            AuthenticationManager authenticationManager,
            OwnershipAuthorizationService ownershipAuthorizationService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.authenticationManager = authenticationManager;
        this.ownershipAuthorizationService = ownershipAuthorizationService;
    }

    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new IllegalArgumentException("Email already registered");
        }

        User user = new User();
        user.setFirstName(request.getFirstName());
        user.setLastName(request.getLastName());
        user.setEmail(request.getEmail());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setPhoneNumber(request.getPhoneNumber());
        user.setAddress(request.getAddress());
        user.setRole(User.Role.USER);
        user.setEnabled(true);
        user.setAccountNonLocked(true);

        LocalDateTime now = LocalDateTime.now();
        user.setCreatedAt(now);
        user.setUpdatedAt(now);

        User savedUser = userRepository.save(user);

        String accessToken = jwtTokenProvider.generateAccessToken(
                savedUser.getEmail(),
                savedUser.getRole().toString(),
                savedUser.getId()
        );

        String refreshToken = jwtTokenProvider.generateRefreshToken(
                savedUser.getEmail()
        );

        return new AuthResponse(
                accessToken,
                refreshToken,
                savedUser.getId(),
                savedUser.getEmail(),
                savedUser.getFirstName(),
                savedUser.getLastName(),
                savedUser.getRole().toString()
        );
    }

    public AuthResponse login(LoginRequest request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        request.getEmail(),
                        request.getPassword()
                )
        );

        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        user.setLastLogin(LocalDateTime.now());
        userRepository.save(user);

        String accessToken = jwtTokenProvider.generateAccessToken(
                user.getEmail(),
                user.getRole().toString(),
                user.getId()
        );

        String refreshToken = jwtTokenProvider.generateRefreshToken(
                user.getEmail()
        );

        return new AuthResponse(
                accessToken,
                refreshToken,
                user.getId(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getRole().toString()
        );
    }

    public UserDTO getUserProfile(Long userId) {
    ownershipAuthorizationService.ensureUserAccess(userId);
    User user = userRepository.findById(userId)
            .orElseThrow(() -> new IllegalArgumentException("User not found"));

    return convertToDTO(user);
}

public UserDTO updateUserProfile(
        Long userId,
        UpdateProfileRequest request
) {
    ownershipAuthorizationService.ensureUserAccess(userId);
    User user = userRepository.findById(userId)
            .orElseThrow(() -> new IllegalArgumentException("User not found"));

    user.setFirstName(request.getFirstName());
    user.setLastName(request.getLastName());
    user.setPhoneNumber(request.getPhoneNumber());
    user.setAddress(request.getAddress());
    user.setUpdatedAt(LocalDateTime.now());

    User updatedUser = userRepository.save(user);
    return convertToDTO(updatedUser);
}

private UserDTO convertToDTO(User user) {
    return new UserDTO(
            user.getId(),
            user.getFirstName(),
            user.getLastName(),
            user.getEmail(),
            user.getPhoneNumber(),
            user.getAddress(),
            user.getRole().toString(),
            user.getEnabled(),
            user.getCreatedAt(),
            user.getLastLogin()
    );
}
public AuthResponse refreshToken(String refreshToken) {
    if (refreshToken == null || refreshToken.isBlank()) {
        throw new IllegalArgumentException("Refresh token is required");
    }

    if (!jwtTokenProvider.validateToken(refreshToken)) {
        throw new IllegalArgumentException("Invalid refresh token");
    }

    String email = jwtTokenProvider.getEmailFromToken(refreshToken);

    User user = userRepository.findByEmail(email)
            .orElseThrow(() ->
                    new IllegalArgumentException("User not found")
            );

    String newAccessToken = jwtTokenProvider.generateAccessToken(
            user.getEmail(),
            user.getRole().toString(),
            user.getId()
    );

    return new AuthResponse(
            newAccessToken,
            refreshToken,
            user.getId(),
            user.getEmail(),
            user.getFirstName(),
            user.getLastName(),
            user.getRole().toString()
    );
}
}
