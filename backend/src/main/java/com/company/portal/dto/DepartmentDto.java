package com.company.portal.dto;

import java.time.Instant;
import java.util.UUID;

public record DepartmentDto(UUID id, String name, Instant createdAt) {
}
