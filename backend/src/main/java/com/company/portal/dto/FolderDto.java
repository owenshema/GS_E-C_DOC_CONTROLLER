package com.company.portal.dto;

import java.time.Instant;
import java.util.UUID;

/** {@code deletable} tells whether the person asking may delete the folder with everything inside it. */
public record FolderDto(
        UUID id, String name, UUID parentId, String path, Instant createdAt, boolean deletable) {
}
