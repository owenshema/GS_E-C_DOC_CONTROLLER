package com.company.portal.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ProfileUpdateRequest(
        @NotBlank
        @Size(max = 80)
        String displayName,
        @Email
        @Size(max = 254)
        String email,
        @NotBlank
        @Pattern(regexp = "en|ko")
        String preferredLanguage) {
}
