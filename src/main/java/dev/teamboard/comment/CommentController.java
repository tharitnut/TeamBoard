package dev.teamboard.comment;

import dev.teamboard.comment.dto.CommentResponse;
import dev.teamboard.comment.dto.CreateCommentRequest;
import dev.teamboard.common.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Comments", description = "Task comments")
@ApiResponses({
    @ApiResponse(responseCode = "401", description = "Unauthenticated", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
    @ApiResponse(responseCode = "403", description = "Forbidden", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
    @ApiResponse(responseCode = "404", description = "Not found", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
})
@RestController
@RequestMapping("/api/v1/orgs/{orgId}/tasks/{taskId}/comments")
public class CommentController {

    private final CommentService commentService;

    public CommentController(CommentService commentService) {
        this.commentService = commentService;
    }

    @Operation(summary = "List comments on a task (oldest first)")
    @GetMapping
    @PreAuthorize("@orgAccess.hasRole(#orgId, 'VIEWER')")
    public PageResponse<CommentResponse> listComments(
            @PathVariable UUID orgId,
            @PathVariable UUID taskId,
            @PageableDefault(size = 20) Pageable pageable) {
        return commentService.listComments(orgId, taskId, pageable);
    }

    @Operation(summary = "Add a comment to a task (MEMBER+)")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@orgAccess.hasRole(#orgId, 'MEMBER')")
    public CommentResponse addComment(
            @PathVariable UUID orgId,
            @PathVariable UUID taskId,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateCommentRequest request) {
        return commentService.addComment(orgId, taskId, UUID.fromString(jwt.getSubject()), request);
    }
}
