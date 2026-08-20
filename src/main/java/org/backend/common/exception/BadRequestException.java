package org.backend.common.exception;

import org.springframework.http.HttpStatus;

public class BadRequestException extends BaseException {

    public BadRequestException() {
        super(HttpStatus.BAD_REQUEST, ErrorMessage.COMMON_BAD_REQUEST);
    }

    public BadRequestException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }

    public BadRequestException(ErrorMessage errorMessage) {
        super(HttpStatus.BAD_REQUEST, errorMessage);
    }

    public BadRequestException(ErrorMessage errorMessage, Object... args) {
        super(HttpStatus.BAD_REQUEST, errorMessage, args);
    }
}

