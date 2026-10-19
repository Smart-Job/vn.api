package org.backend.common.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class BaseException extends RuntimeException {

    private final HttpStatus status;
    private final ErrorMessage errorMessage;
    private final Object[] args;
    private Object data;

    public BaseException(HttpStatus status, ErrorMessage errorMessage) {
        super(errorMessage.getMessage());
        this.status = status;
        this.errorMessage = errorMessage;
        this.args = new Object[0];
    }

    public BaseException(HttpStatus status, String message) {
        super(message);
        this.status = status;
        this.errorMessage = null;
        this.args = new Object[0];
    }

    public BaseException(HttpStatus status, ErrorMessage errorMessage, Object... args) {
        super(errorMessage.getMessage());
        this.status = status;
        this.errorMessage = errorMessage;
        this.args = args == null ? new Object[0] : args;
    }

    /** Dữ liệu kèm theo lỗi, trả ở {@code ApiResponse.data} (ví dụ danh sách buổi phỏng vấn bị trùng). */
    public BaseException withData(Object data) {
        this.data = data;
        return this;
    }
}
