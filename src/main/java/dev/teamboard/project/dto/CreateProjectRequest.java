package dev.teamboard.project.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateProjectRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 5000) String description) {

    public CreateProjectRequest {
        name = name == null ? null : name.trim();
    }
}
