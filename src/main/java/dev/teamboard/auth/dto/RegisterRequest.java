package dev.teamboard.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @Schema(example = "alice@example.com") @NotBlank @Email @Size(max = 255) String email,
        @Schema(example = "StrongPass123!") @NotBlank @Size(min = 10, max = 100) String password,
        @Schema(example = "Alice") @NotBlank @Size(max = 120) String displayName) {

    public RegisterRequest {
        email = email == null ? null : email.trim();
        displayName = displayName == null ? null : displayName.trim();
    }
}
