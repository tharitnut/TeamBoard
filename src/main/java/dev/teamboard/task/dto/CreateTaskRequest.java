package dev.teamboard.task.dto;

import dev.teamboard.task.TaskPriority;
import dev.teamboard.task.TaskStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

public record CreateTaskRequest(
        @Schema(example = "Set up CI pipeline") @NotBlank @Size(max = 200) String title,
        @Schema(example = "Add GitHub Actions verify workflow") @Size(max = 10000) String description,
        @Schema(example = "TODO") TaskStatus status,
        @Schema(example = "HIGH") TaskPriority priority,
        UUID assigneeId,
        @Schema(example = "2026-12-31") LocalDate dueDate) {

    public CreateTaskRequest {
        title = title == null ? null : title.trim();
    }
}
