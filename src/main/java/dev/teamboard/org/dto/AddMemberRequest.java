package dev.teamboard.org.dto;

import dev.teamboard.org.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record AddMemberRequest(@NotBlank @Email String email, @NotNull Role role) {
    public AddMemberRequest {
        email = email == null ? null : email.trim();
    }
}
