package com.company.portal.dto;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

/** Each path is a list of folder names from the outside in. A null parent means the top level. */
public record FolderPathsRequest(
        UUID parentId,
        @NotEmpty @Size(max = 500) List<@NotEmpty @Size(max = 20) List<String>> paths) {
}
