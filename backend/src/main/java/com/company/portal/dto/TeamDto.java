package com.company.portal.dto;

import java.time.Instant;
import java.util.UUID;

public record TeamDto(
        UUID id,
        String name,
        UUID departmentId,
        String departmentName,
        Instant createdAt) {
}
