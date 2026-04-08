package com.nexus.auth;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexus.entity.UserAccount;
import com.nexus.entity.UserRole;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class JwtTokenService {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final ObjectMapper objectMapper;
    private final byte[] secretBytes;
    private final long tokenHours;

    public JwtTokenService(
            ObjectMapper objectMapper,
            @Value("${app.auth.jwt-secret}") String secret,
            @Value("${app.auth.token-hours:24}") long tokenHours
    ) {
        this.objectMapper = objectMapper;
        this.secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        this.tokenHours = tokenHours;
    }

    public TokenBundle issueToken(UserAccount user) {
        try {
            OffsetDateTime expiresAt = OffsetDateTime.now().plusHours(tokenHours);
            Map<String, Object> claims = new LinkedHashMap<>();
            claims.put("uid", user.getId());
            claims.put("sub", user.getUsername());
            claims.put("display_name", user.getDisplayName());
            claims.put("role", user.getRole().name());
            claims.put("exp", expiresAt.toEpochSecond());
            String payload = Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(objectMapper.writeValueAsBytes(claims));
            String signature = sign(payload);
            return new TokenBundle(payload + "." + signature, expiresAt);
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to issue access token", exception);
        }
    }

    public AuthenticatedUser parseToken(String token) {
        if (!StringUtils.hasText(token)) {
            throw new IllegalArgumentException("Token is blank");
        }
        String[] parts = token.split("\\.");
        if (parts.length != 2) {
            throw new IllegalArgumentException("Malformed token");
        }
        if (!MessageDigest.isEqual(sign(parts[0]).getBytes(StandardCharsets.UTF_8), parts[1].getBytes(StandardCharsets.UTF_8))) {
            throw new IllegalArgumentException("Invalid token signature");
        }
        try {
            byte[] payloadBytes = Base64.getUrlDecoder().decode(parts[0]);
            Map<String, Object> claims = objectMapper.readValue(payloadBytes, MAP_TYPE);
            long exp = ((Number) claims.get("exp")).longValue();
            if (OffsetDateTime.now().toEpochSecond() >= exp) {
                throw new IllegalArgumentException("Token expired");
            }
            return new AuthenticatedUser(
                    String.valueOf(claims.get("uid")),
                    String.valueOf(claims.get("sub")),
                    String.valueOf(claims.get("display_name")),
                    UserRole.valueOf(String.valueOf(claims.get("role")))
            );
        } catch (Exception exception) {
            if (exception instanceof IllegalArgumentException illegalArgumentException) {
                throw illegalArgumentException;
            }
            throw new IllegalArgumentException("Failed to parse token", exception);
        }
    }

    private String sign(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secretBytes, "HmacSHA256"));
            byte[] signature = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(signature);
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to sign token", exception);
        }
    }

    public record TokenBundle(String accessToken, OffsetDateTime expiresAt) {
    }
}
