package com.company.portal.dto;

import java.time.Instant;
import java.util.UUID;

public record UserDto(
        UUID id,
        String username,
        String displayName,
        String email,
        String preferredLanguage,
        String role,
        boolean enabled,
        Instant createdAt,
        Instant passwordChangedAt) {
}
