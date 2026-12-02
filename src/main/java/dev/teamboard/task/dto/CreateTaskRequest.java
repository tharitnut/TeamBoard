package dev.teamboard.task.dto;

import dev.teamboard.task.TaskPriority;
import dev.teamboard.task.TaskStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

public record CreateTaskRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 10000) String description,
        TaskStatus status,
        TaskPriority priority,
        UUID assigneeId,
        LocalDate dueDate) {

    public CreateTaskRequest {
        title = title == null ? null : title.trim();
    }
}
