package dev.teamboard.task.dto;

import dev.teamboard.task.TaskPriority;
import dev.teamboard.task.TaskStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

public record PatchTaskRequest(
        @Schema(example = "0") @NotNull Long version,
        @Schema(example = "Set up CI/CD pipeline") @Size(min = 1, max = 200) String title,
        @Schema(example = "Updated description") @Size(max = 10000) String description,
        @Schema(example = "IN_PROGRESS") TaskStatus status,
        @Schema(example = "HIGH") TaskPriority priority,
        UUID assigneeId,
        @Schema(example = "2026-12-31") LocalDate dueDate) {

    public PatchTaskRequest {
        title = title == null ? null : title.trim();
    }
}
