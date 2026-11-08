package org.backend.common.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.common.i18n.ErrorMessageLanguage;

import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiResponse<T> {

    private T data;
    private List<String> errors;
    private String code;
    private String message;
    private Integer statusCode;
    private boolean success;

    public static <T> ApiResponse<T> success(T data) {
        return success(data, "COMMON_SUCCESS");
    }

    public static <T> ApiResponse<T> success(T data, String message) {
        return ApiResponse.<T>builder()
                .data(data)
                .message(resolve(message))
                .statusCode(200)
                .success(true)
                .build();
    }

    public static ApiResponse<Void> successVoid(String message) {
        return ApiResponse.<Void>builder()
                .message(resolve(message))
                .statusCode(200)
                .success(true)
                .build();
    }

    public static <T> ApiResponse<T> error(String code, String message, Integer statusCode) {
        return ApiResponse.<T>builder()
                .code(code)
                .message(resolve(message))
                .statusCode(statusCode)
                .success(false)
                .build();
    }

    public static <T> ApiResponse<T> error(String code, String message, Integer statusCode, T data) {
        return ApiResponse.<T>builder()
                .code(code)
                .message(resolve(message))
                .statusCode(statusCode)
                .data(data)
                .success(false)
                .build();
    }

    public static <T> ApiResponse<T> error(String code, String message, Integer statusCode, List<String> errors) {
        return ApiResponse.<T>builder()
                .code(code)
                .message(resolve(message))
                .statusCode(statusCode)
                .errors(errors)
                .success(false)
                .build();
    }

    private static String resolve(String message) {
        return ErrorMessageLanguage.resolve(message);
    }
}

