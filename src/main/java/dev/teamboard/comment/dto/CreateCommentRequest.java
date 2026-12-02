package dev.teamboard.comment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateCommentRequest(@NotBlank @Size(min = 1, max = 2000) String body) {

    public CreateCommentRequest {
        body = body == null ? null : body.trim();
    }
}
