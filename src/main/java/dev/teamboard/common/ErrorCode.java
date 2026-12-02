package dev.teamboard.common;

import org.springframework.http.HttpStatus;

public enum ErrorCode {
    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "Validation Failed"),
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "Unauthenticated"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "Forbidden"),
    NOT_FOUND(HttpStatus.NOT_FOUND, "Not Found"),
    EMAIL_TAKEN(HttpStatus.CONFLICT, "Email Taken"),
    ALREADY_MEMBER(HttpStatus.CONFLICT, "Already Member"),
    NAME_TAKEN(HttpStatus.CONFLICT, "Name Taken"),
    VERSION_CONFLICT(HttpStatus.CONFLICT, "Version Conflict"),
    LAST_OWNER(HttpStatus.CONFLICT, "Last Owner"),
    ASSIGNEE_NOT_MEMBER(HttpStatus.UNPROCESSABLE_ENTITY, "Assignee Not Member"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Internal Server Error");

    private final HttpStatus status;
    private final String title;

    ErrorCode(HttpStatus status, String title) {
        this.status = status;
        this.title = title;
    }

    public HttpStatus status() {
        return status;
    }

    public String title() {
        return title;
    }
}
