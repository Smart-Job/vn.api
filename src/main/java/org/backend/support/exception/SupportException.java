package org.backend.support.exception;

import org.springframework.http.HttpStatus;
import java.util.LinkedHashMap;
import java.util.Map;

public final class SupportException extends RuntimeException {
    private final HttpStatus status;
    private final String code;
    private final Map<String, Object> detail;

    public SupportException(HttpStatus status, String code, String message, Map<String, ?> extra) {
        super(message);
        this.status = status;
        this.code = code;
        var data = new LinkedHashMap<String, Object>();
        data.put("code", code);
        data.putAll(extra);
        detail = Map.copyOf(data);
    }
    public HttpStatus status() { return status; }
    public String code() { return code; }
    public Map<String, Object> detail() { return detail; }
    public static SupportException badInput(String message) {
        return new SupportException(HttpStatus.BAD_REQUEST, "SUPPORT_INVALID_INPUT", message, Map.of());
    }
    public static SupportException conflict(String code, String message) {
        return new SupportException(HttpStatus.CONFLICT, code, message, Map.of());
    }
    public static SupportException forbidden(String code, String message) {
        return new SupportException(HttpStatus.FORBIDDEN, code, message, Map.of());
    }
    public static SupportException notFound() {
        return new SupportException(HttpStatus.NOT_FOUND, "SUPPORT_NOT_FOUND", "Không tìm thấy cuộc hỗ trợ", Map.of());
    }
}
