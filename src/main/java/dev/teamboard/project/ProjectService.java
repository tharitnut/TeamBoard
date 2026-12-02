package dev.teamboard.project;

import dev.teamboard.audit.AuditService;
import dev.teamboard.common.ApiException;
import dev.teamboard.common.ErrorCode;
import dev.teamboard.project.dto.CreateProjectRequest;
import dev.teamboard.project.dto.ProjectResponse;
import dev.teamboard.project.dto.UpdateProjectRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final AuditService auditService;

    public ProjectService(ProjectRepository projectRepository, AuditService auditService) {
        this.projectRepository = projectRepository;
        this.auditService = auditService;
    }

    @Transactional
    public ProjectResponse createProject(UUID orgId, UUID actorId, CreateProjectRequest request) {
        if (projectRepository.existsByOrgIdAndName(orgId, request.name())) {
            throw new ApiException(ErrorCode.NAME_TAKEN, "Project name already exists in this organization");
        }
        try {
            Project saved = projectRepository.saveAndFlush(new Project(orgId, request.name(), request.description()));
            auditService.record(
                    orgId,
                    actorId,
                    "PROJECT",
                    saved.getId(),
                    "PROJECT_CREATED",
                    Map.of("name", AuditService.change(null, saved.getName())));
            return ProjectResponse.from(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(ErrorCode.NAME_TAKEN, "Project name already exists in this organization");
        }
    }

    @Transactional(readOnly = true)
    public List<ProjectResponse> listProjects(UUID orgId, Boolean archived) {
        List<Project> projects = archived == null
                ? projectRepository.findAllByOrgIdOrderByCreatedAtAsc(orgId)
                : projectRepository.findAllByOrgIdAndArchivedOrderByCreatedAtAsc(orgId, archived);
        return projects.stream().map(ProjectResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public ProjectResponse getProject(UUID orgId, UUID projectId) {
        Project project = projectRepository.findByIdAndOrgId(projectId, orgId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Project not found"));
        return ProjectResponse.from(project);
    }

    @Transactional
    public ProjectResponse updateProject(UUID orgId, UUID projectId, UUID actorId, UpdateProjectRequest request) {
        Project project = projectRepository.findByIdAndOrgId(projectId, orgId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Project not found"));
        if (request.name() != null
                && !request.name().equals(project.getName())
                && projectRepository.existsByOrgIdAndName(orgId, request.name())) {
            throw new ApiException(ErrorCode.NAME_TAKEN, "Project name already exists in this organization");
        }

        Map<String, Object> changes = new LinkedHashMap<>();
        if (request.name() != null && !Objects.equals(project.getName(), request.name())) {
            changes.put("name", AuditService.change(project.getName(), request.name()));
        }
        if (request.description() != null && !Objects.equals(project.getDescription(), request.description())) {
            changes.put("description", AuditService.change(project.getDescription(), request.description()));
        }
        if (request.archived() != null && !Objects.equals(project.isArchived(), request.archived())) {
            changes.put("archived", AuditService.change(project.isArchived(), request.archived()));
        }

        try {
            project.update(request.name(), request.description(), request.archived());
            Project saved = projectRepository.saveAndFlush(project);
            if (!changes.isEmpty()) {
                auditService.record(orgId, actorId, "PROJECT", saved.getId(), "PROJECT_UPDATED", changes);
            }
            return ProjectResponse.from(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(ErrorCode.NAME_TAKEN, "Project name already exists in this organization");
        }
    }

    @Transactional
    public void archiveProject(UUID orgId, UUID projectId, UUID actorId) {
        Project project = projectRepository.findByIdAndOrgId(projectId, orgId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Project not found"));
        boolean wasArchived = project.isArchived();
        project.archive();
        if (!wasArchived) {
            auditService.record(
                    orgId,
                    actorId,
                    "PROJECT",
                    project.getId(),
                    "PROJECT_ARCHIVED",
                    Map.of("archived", AuditService.change(false, true)));
        }
    }
}
