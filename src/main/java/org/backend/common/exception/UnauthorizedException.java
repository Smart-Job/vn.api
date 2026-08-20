package org.backend.common.exception;

import org.springframework.http.HttpStatus;

public class UnauthorizedException extends BaseException {

    public UnauthorizedException() {
        super(HttpStatus.UNAUTHORIZED, ErrorMessage.COMMON_UNAUTHORIZED);
    }

    public UnauthorizedException(String message) {
        super(HttpStatus.UNAUTHORIZED, message);
    }

    public UnauthorizedException(ErrorMessage errorMessage) {
        super(HttpStatus.UNAUTHORIZED, errorMessage);
    }

    public UnauthorizedException(ErrorMessage errorMessage, Object... args) {
        super(HttpStatus.UNAUTHORIZED, errorMessage, args);
    }
}

