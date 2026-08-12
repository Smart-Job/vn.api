package org.backend.common.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class BaseException extends RuntimeException {

    private final HttpStatus status;
    private final ErrorMessage errorMessage;

    public BaseException(HttpStatus status, ErrorMessage errorMessage) {
        super(errorMessage.getMessage());
        this.status = status;
        this.errorMessage = errorMessage;
    }

    public BaseException(HttpStatus status, String message) {
        super(message);
        this.status = status;
        this.errorMessage = null;
    }

    public BaseException(HttpStatus status, ErrorMessage errorMessage, Object... args) {
        super(errorMessage.getMessage().formatted(args));
        this.status = status;
        this.errorMessage = errorMessage;
    }
}
