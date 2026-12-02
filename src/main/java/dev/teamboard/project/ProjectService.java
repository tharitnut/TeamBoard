package dev.teamboard.project;

import dev.teamboard.common.ApiException;
import dev.teamboard.common.ErrorCode;
import dev.teamboard.project.dto.CreateProjectRequest;
import dev.teamboard.project.dto.ProjectResponse;
import dev.teamboard.project.dto.UpdateProjectRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProjectService {

    private final ProjectRepository projectRepository;

    public ProjectService(ProjectRepository projectRepository) {
        this.projectRepository = projectRepository;
    }

    @Transactional
    public ProjectResponse createProject(UUID orgId, CreateProjectRequest request) {
        if (projectRepository.existsByOrgIdAndName(orgId, request.name())) {
            throw new ApiException(ErrorCode.NAME_TAKEN, "Project name already exists in this organization");
        }
        try {
            Project saved = projectRepository.saveAndFlush(new Project(orgId, request.name(), request.description()));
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
    public ProjectResponse updateProject(UUID orgId, UUID projectId, UpdateProjectRequest request) {
        Project project = projectRepository.findByIdAndOrgId(projectId, orgId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Project not found"));
        if (request.name() != null
                && !request.name().equals(project.getName())
                && projectRepository.existsByOrgIdAndName(orgId, request.name())) {
            throw new ApiException(ErrorCode.NAME_TAKEN, "Project name already exists in this organization");
        }
        try {
            project.update(request.name(), request.description(), request.archived());
            return ProjectResponse.from(projectRepository.saveAndFlush(project));
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(ErrorCode.NAME_TAKEN, "Project name already exists in this organization");
        }
    }

    @Transactional
    public void archiveProject(UUID orgId, UUID projectId) {
        Project project = projectRepository.findByIdAndOrgId(projectId, orgId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Project not found"));
        project.archive();
    }
}
