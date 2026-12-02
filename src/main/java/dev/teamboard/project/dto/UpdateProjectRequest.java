package dev.teamboard.project.dto;

import jakarta.validation.constraints.Size;

public record UpdateProjectRequest(
        @Size(min = 1, max = 120) String name,
        @Size(max = 5000) String description,
        Boolean archived) {

    public UpdateProjectRequest {
        name = name == null ? null : name.trim();
    }
}
