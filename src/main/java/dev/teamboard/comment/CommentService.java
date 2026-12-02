package dev.teamboard.comment;

import dev.teamboard.audit.AuditService;
import dev.teamboard.comment.dto.CommentResponse;
import dev.teamboard.comment.dto.CreateCommentRequest;
import dev.teamboard.common.ApiException;
import dev.teamboard.common.ErrorCode;
import dev.teamboard.common.PageResponse;
import dev.teamboard.task.TaskRepository;
import dev.teamboard.user.User;
import dev.teamboard.user.UserRepository;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CommentService {

    private final CommentRepository commentRepository;
    private final TaskRepository taskRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public CommentService(
            CommentRepository commentRepository,
            TaskRepository taskRepository,
            UserRepository userRepository,
            AuditService auditService) {
        this.commentRepository = commentRepository;
        this.taskRepository = taskRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public PageResponse<CommentResponse> listComments(UUID orgId, UUID taskId, Pageable pageable) {
        if (!taskRepository.existsByIdAndOrgId(taskId, orgId)) {
            throw new ApiException(ErrorCode.NOT_FOUND, "Task not found");
        }
        Pageable bounded = PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), 100));
        Page<CommentResponse> page = commentRepository
                .findAllByOrgIdAndTaskIdOrderByCreatedAtAsc(orgId, taskId, bounded)
                .map(CommentResponse::from);
        return PageResponse.from(page);
    }

    @Transactional
    public CommentResponse addComment(UUID orgId, UUID taskId, UUID authorId, CreateCommentRequest request) {
        if (!taskRepository.existsByIdAndOrgId(taskId, orgId)) {
            throw new ApiException(ErrorCode.NOT_FOUND, "Task not found");
        }
        User author = userRepository.findById(authorId)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHENTICATED, "User not found"));

        Comment saved = commentRepository.saveAndFlush(new Comment(orgId, taskId, author, request.body()));
        auditService.record(
                orgId,
                authorId,
                "COMMENT",
                saved.getId(),
                "COMMENT_ADDED",
                Map.of("bodyLength", AuditService.change(0, request.body().length())));
        return CommentResponse.from(saved);
    }
}
