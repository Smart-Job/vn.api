package org.backend.common.exception;

import org.springframework.http.HttpStatus;

public class ResourceNotFoundException extends BaseException {

    public ResourceNotFoundException() {
        super(HttpStatus.NOT_FOUND, ErrorMessage.COMMON_RESOURCE_NOT_FOUND);
    }

    public ResourceNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, message);
    }

    public ResourceNotFoundException(ErrorMessage errorMessage) {
        super(HttpStatus.NOT_FOUND, errorMessage);
    }

    public ResourceNotFoundException(ErrorMessage errorMessage, Object... args) {
        super(HttpStatus.NOT_FOUND, errorMessage, args);
    }
}

