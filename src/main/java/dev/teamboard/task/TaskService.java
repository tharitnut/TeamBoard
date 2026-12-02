package dev.teamboard.task;

import dev.teamboard.common.ApiException;
import dev.teamboard.common.ErrorCode;
import dev.teamboard.common.PageResponse;
import dev.teamboard.org.MembershipRepository;
import dev.teamboard.project.Project;
import dev.teamboard.project.ProjectRepository;
import dev.teamboard.task.dto.CreateTaskRequest;
import dev.teamboard.task.dto.PatchTaskRequest;
import dev.teamboard.task.dto.TaskResponse;
import dev.teamboard.user.User;
import dev.teamboard.user.UserRepository;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TaskService {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "createdAt", "updatedAt", "dueDate", "priority", "title");

    private final TaskRepository taskRepository;
    private final ProjectRepository projectRepository;
    private final MembershipRepository membershipRepository;
    private final UserRepository userRepository;

    public TaskService(
            TaskRepository taskRepository,
            ProjectRepository projectRepository,
            MembershipRepository membershipRepository,
            UserRepository userRepository) {
        this.taskRepository = taskRepository;
        this.projectRepository = projectRepository;
        this.membershipRepository = membershipRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<TaskResponse> listTasks(
            UUID orgId,
            UUID projectId,
            TaskStatus status,
            TaskPriority priority,
            UUID assigneeId,
            LocalDate dueBefore,
            boolean includeDone,
            String q,
            Pageable pageable) {
        if (!projectRepository.existsByIdAndOrgId(projectId, orgId)) {
            throw new ApiException(ErrorCode.NOT_FOUND, "Project not found");
        }
        validateSort(pageable.getSort());
        Pageable bounded = pageable.getPageSize() > 100
                ? PageRequest.of(pageable.getPageNumber(), 100, pageable.getSort())
                : pageable;

        Page<TaskResponse> page = taskRepository
                .findAll(
                        TaskSpecifications.filter(
                                orgId, projectId, status, priority, assigneeId, dueBefore, includeDone, q),
                        bounded)
                .map(TaskResponse::from);
        return PageResponse.from(page);
    }

    @Transactional
    public TaskResponse createTask(UUID orgId, UUID projectId, UUID actorId, CreateTaskRequest request) {
        Project project = projectRepository.findByIdAndOrgId(projectId, orgId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Project not found"));
        User assignee = resolveAssignee(orgId, request.assigneeId());

        Task task = new Task(
                orgId,
                project,
                request.title(),
                request.description(),
                request.status(),
                request.priority(),
                assignee,
                request.dueDate(),
                actorId);
        return TaskResponse.from(taskRepository.saveAndFlush(task));
    }

    @Transactional(readOnly = true)
    public TaskResponse getTask(UUID orgId, UUID taskId) {
        Task task = taskRepository.findByIdAndOrgId(taskId, orgId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Task not found"));
        return TaskResponse.from(task);
    }

    @Transactional
    public TaskResponse patchTask(UUID orgId, UUID taskId, PatchTaskRequest request) {
        Task task = taskRepository.findByIdAndOrgId(taskId, orgId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Task not found"));
        if (!task.getVersion().equals(request.version())) {
            throw new ApiException(
                    ErrorCode.VERSION_CONFLICT,
                    "Task version conflict; current version is " + task.getVersion());
        }

        if (request.title() != null) {
            task.setTitle(request.title());
        }
        if (request.description() != null) {
            task.setDescription(request.description());
        }
        if (request.status() != null) {
            task.setStatus(request.status());
        }
        if (request.priority() != null) {
            task.setPriority(request.priority());
        }
        if (request.assigneeId() != null) {
            task.setAssignee(resolveAssignee(orgId, request.assigneeId()));
        }
        if (request.dueDate() != null) {
            task.setDueDate(request.dueDate());
        }

        return TaskResponse.from(taskRepository.saveAndFlush(task));
    }

    @Transactional
    public void deleteTask(UUID orgId, UUID taskId) {
        Task task = taskRepository.findByIdAndOrgId(taskId, orgId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Task not found"));
        task.softDelete();
    }

    private User resolveAssignee(UUID orgId, UUID assigneeId) {
        if (assigneeId == null) {
            return null;
        }
        if (!membershipRepository.existsByIdOrgIdAndIdUserId(orgId, assigneeId)) {
            throw new ApiException(ErrorCode.ASSIGNEE_NOT_MEMBER, "Assignee is not a member of this organization");
        }
        return userRepository.getReferenceById(assigneeId);
    }

    private static void validateSort(Sort sort) {
        for (Sort.Order order : sort) {
            if (!ALLOWED_SORT_FIELDS.contains(order.getProperty())) {
                throw new ApiException(ErrorCode.VALIDATION_ERROR, "Invalid sort property: " + order.getProperty());
            }
        }
    }
}
