package dev.teamboard.comment.dto;

import dev.teamboard.comment.Comment;
import java.time.Instant;
import java.util.UUID;

public record CommentResponse(
        UUID id,
        UUID orgId,
        UUID taskId,
        UUID authorId,
        String authorDisplayName,
        String body,
        Instant createdAt) {

    public static CommentResponse from(Comment comment) {
        return new CommentResponse(
                comment.getId(),
                comment.getOrgId(),
                comment.getTaskId(),
                comment.getAuthor().getId(),
                comment.getAuthor().getDisplayName(),
                comment.getBody(),
                comment.getCreatedAt());
    }
}
