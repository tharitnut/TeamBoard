package dev.teamboard.task;

import dev.teamboard.common.PageResponse;
import dev.teamboard.task.dto.CreateTaskRequest;
import dev.teamboard.task.dto.PatchTaskRequest;
import dev.teamboard.task.dto.TaskResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Tasks", description = "Tasks with filtering, pagination, soft delete, and optimistic locking")
@ApiResponses({
    @ApiResponse(responseCode = "401", description = "Unauthenticated", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
    @ApiResponse(responseCode = "403", description = "Forbidden", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
    @ApiResponse(responseCode = "404", description = "Not found", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
    @ApiResponse(responseCode = "409", description = "Version conflict", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
})
@RestController
@RequestMapping("/api/v1/orgs/{orgId}")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @Operation(summary = "List tasks in a project with filters, pagination, and whitelisted sorting")
    @GetMapping("/projects/{projectId}/tasks")
    @PreAuthorize("@orgAccess.hasRole(#orgId, 'VIEWER')")
    public PageResponse<TaskResponse> listTasks(
            @PathVariable UUID orgId,
            @PathVariable UUID projectId,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(required = false) UUID assigneeId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueBefore,
            @RequestParam(defaultValue = "true") boolean includeDone,
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return taskService.listTasks(
                orgId, projectId, status, priority, assigneeId, dueBefore, includeDone, q, pageable);
    }

    @Operation(summary = "Create a task in a project (MEMBER+)")
    @PostMapping("/projects/{projectId}/tasks")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@orgAccess.hasRole(#orgId, 'MEMBER')")
    public TaskResponse createTask(
            @PathVariable UUID orgId,
            @PathVariable UUID projectId,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateTaskRequest request) {
        return taskService.createTask(orgId, projectId, UUID.fromString(jwt.getSubject()), request);
    }

    @Operation(summary = "Get a task by ID")
    @GetMapping("/tasks/{taskId}")
    @PreAuthorize("@orgAccess.hasRole(#orgId, 'VIEWER')")
    public TaskResponse getTask(@PathVariable UUID orgId, @PathVariable UUID taskId) {
        return taskService.getTask(orgId, taskId);
    }

    @Operation(summary = "Partially update a task (requires current version, MEMBER+)")
    @PatchMapping("/tasks/{taskId}")
    @PreAuthorize("@orgAccess.hasRole(#orgId, 'MEMBER')")
    public TaskResponse patchTask(
            @PathVariable UUID orgId,
            @PathVariable UUID taskId,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody PatchTaskRequest request) {
        return taskService.patchTask(orgId, taskId, UUID.fromString(jwt.getSubject()), request);
    }

    @Operation(summary = "Soft-delete a task (MEMBER+)")
    @DeleteMapping("/tasks/{taskId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("@orgAccess.hasRole(#orgId, 'MEMBER')")
    public void deleteTask(
            @PathVariable UUID orgId,
            @PathVariable UUID taskId,
            @AuthenticationPrincipal Jwt jwt) {
        taskService.deleteTask(orgId, taskId, UUID.fromString(jwt.getSubject()));
    }
}
