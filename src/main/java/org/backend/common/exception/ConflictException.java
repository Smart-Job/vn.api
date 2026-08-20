package org.backend.common.exception;

import org.springframework.http.HttpStatus;

public class ConflictException extends BaseException {

    public ConflictException() {
        super(HttpStatus.CONFLICT, ErrorMessage.COMMON_CONFLICT);
    }

    public ConflictException(String message) {
        super(HttpStatus.CONFLICT, message);
    }

    public ConflictException(ErrorMessage errorMessage) {
        super(HttpStatus.CONFLICT, errorMessage);
    }

    public ConflictException(ErrorMessage errorMessage, Object... args) {
        super(HttpStatus.CONFLICT, errorMessage, args);
    }
}

