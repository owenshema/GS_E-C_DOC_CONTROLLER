package com.company.portal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record FolderCreateRequest(
        @NotBlank
        @Size(max = 120)
        String name) {
}
