package org.backend.common.exception;

import org.springframework.http.HttpStatus;

public class ForbiddenException extends BaseException {

    public ForbiddenException() {
        super(HttpStatus.FORBIDDEN, ErrorMessage.COMMON_FORBIDDEN);
    }

    public ForbiddenException(String message) {
        super(HttpStatus.FORBIDDEN, message);
    }

    public ForbiddenException(ErrorMessage errorMessage) {
        super(HttpStatus.FORBIDDEN, errorMessage);
    }

    public ForbiddenException(ErrorMessage errorMessage, Object... args) {
        super(HttpStatus.FORBIDDEN, errorMessage, args);
    }
}

