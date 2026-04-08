package com.nexus.dto;

import java.time.OffsetDateTime;

public record AuthResponse(String accessToken, OffsetDateTime expiresAt, UserProfileResponse user) {
}
