package dev.teamboard.project;

import dev.teamboard.project.dto.CreateProjectRequest;
import dev.teamboard.project.dto.ProjectResponse;
import dev.teamboard.project.dto.UpdateProjectRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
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

@Tag(name = "Projects", description = "Organization-scoped projects")
@ApiResponses({
    @ApiResponse(responseCode = "401", description = "Unauthenticated", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
    @ApiResponse(responseCode = "403", description = "Forbidden", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
    @ApiResponse(responseCode = "404", description = "Not found", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
    @ApiResponse(responseCode = "409", description = "Duplicate project name", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
})
@RestController
@RequestMapping("/api/v1/orgs/{orgId}/projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @Operation(summary = "Create a project (ADMIN+)")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@orgAccess.hasRole(#orgId, 'ADMIN')")
    public ProjectResponse createProject(
            @PathVariable UUID orgId,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateProjectRequest request) {
        return projectService.createProject(orgId, UUID.fromString(jwt.getSubject()), request);
    }

    @Operation(summary = "List projects in an organization")
    @GetMapping
    @PreAuthorize("@orgAccess.hasRole(#orgId, 'VIEWER')")
    public List<ProjectResponse> listProjects(
            @PathVariable UUID orgId,
            @RequestParam(required = false) Boolean archived) {
        return projectService.listProjects(orgId, archived);
    }

    @Operation(summary = "Get a project by ID")
    @GetMapping("/{projectId}")
    @PreAuthorize("@orgAccess.hasRole(#orgId, 'VIEWER')")
    public ProjectResponse getProject(@PathVariable UUID orgId, @PathVariable UUID projectId) {
        return projectService.getProject(orgId, projectId);
    }

    @Operation(summary = "Update a project (ADMIN+)")
    @PatchMapping("/{projectId}")
    @PreAuthorize("@orgAccess.hasRole(#orgId, 'ADMIN')")
    public ProjectResponse updateProject(
            @PathVariable UUID orgId,
            @PathVariable UUID projectId,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpdateProjectRequest request) {
        return projectService.updateProject(orgId, projectId, UUID.fromString(jwt.getSubject()), request);
    }

    @Operation(summary = "Archive a project (ADMIN+)")
    @DeleteMapping("/{projectId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("@orgAccess.hasRole(#orgId, 'ADMIN')")
    public void archiveProject(
            @PathVariable UUID orgId,
            @PathVariable UUID projectId,
            @AuthenticationPrincipal Jwt jwt) {
        projectService.archiveProject(orgId, projectId, UUID.fromString(jwt.getSubject()));
    }
}
