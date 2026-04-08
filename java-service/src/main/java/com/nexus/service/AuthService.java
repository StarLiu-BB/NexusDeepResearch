package com.nexus.service;

import com.nexus.auth.AuthenticatedUser;
import com.nexus.auth.JwtTokenService;
import com.nexus.dto.AuthRequest;
import com.nexus.dto.AuthResponse;
import com.nexus.dto.UserProfileResponse;
import com.nexus.entity.UserAccount;
import com.nexus.entity.UserRole;
import com.nexus.repository.UserAccountRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class AuthService {

    private final UserAccountRepository userAccountRepository;
    private final JwtTokenService jwtTokenService;
    private final String adminUsername;
    private final String adminPassword;

    public AuthService(
            UserAccountRepository userAccountRepository,
            JwtTokenService jwtTokenService,
            @Value("${app.auth.admin-username:admin}") String adminUsername,
            @Value("${app.auth.admin-password:admin123}") String adminPassword
    ) {
        this.userAccountRepository = userAccountRepository;
        this.jwtTokenService = jwtTokenService;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
    }

    @Transactional
    public AuthResponse register(AuthRequest request) {
        String username = normalizeRequired(request.username(), "Username is required");
        String password = normalizeRequired(request.password(), "Password is required");
        if (userAccountRepository.findByUsernameIgnoreCase(username).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already exists");
        }
        UserRole role = resolveRole(username, password);
        UserAccount user = new UserAccount();
        user.setId(UUID.randomUUID().toString());
        user.setUsername(username);
        user.setDisplayName(StringUtils.hasText(request.displayName()) ? request.displayName().trim() : username);
        user.setPasswordHash(hashPassword(password));
        user.setRole(role);
        user.setCreatedAt(LocalDateTime.now());
        user.setLastLoginAt(LocalDateTime.now());
        userAccountRepository.save(user);
        return issueAuthResponse(user);
    }

    @Transactional
    public AuthResponse login(AuthRequest request) {
        String username = normalizeRequired(request.username(), "Username is required");
        String password = normalizeRequired(request.password(), "Password is required");
        UserAccount user = userAccountRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid username or password"));
        if (!MessageDigest.isEqual(user.getPasswordHash().getBytes(StandardCharsets.UTF_8), hashPassword(password).getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid username or password");
        }
        user.setLastLoginAt(LocalDateTime.now());
        userAccountRepository.save(user);
        return issueAuthResponse(user);
    }

    public UserProfileResponse me(AuthenticatedUser user) {
        return new UserProfileResponse(user.userId(), user.username(), user.displayName(), user.role().name());
    }

    private AuthResponse issueAuthResponse(UserAccount user) {
        JwtTokenService.TokenBundle tokenBundle = jwtTokenService.issueToken(user);
        return new AuthResponse(
                tokenBundle.accessToken(),
                tokenBundle.expiresAt(),
                new UserProfileResponse(user.getId(), user.getUsername(), user.getDisplayName(), user.getRole().name())
        );
    }

    private String normalizeRequired(String value, String message) {
        if (!StringUtils.hasText(value)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
        }
        return value.trim();
    }

    private String hashPassword(String password) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(password.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to hash password", exception);
        }
    }

    private UserRole resolveRole(String username, String password) {
        if (username.equalsIgnoreCase(adminUsername) && password.equals(adminPassword)) {
            return UserRole.ADMIN;
        }
        return UserRole.USER;
    }
}
