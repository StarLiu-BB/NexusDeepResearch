package com.nexus.dto;

import java.time.OffsetDateTime;

public record ErrorResponse(String error, String code, OffsetDateTime timestamp) {
}
