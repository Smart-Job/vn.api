package org.backend.common.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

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
    private String message;
    private Integer statusCode;
    private boolean success;

    public static <T> ApiResponse<T> success(T data) {
        return success(data, "Thành công");
    }

    public static <T> ApiResponse<T> success(T data, String message) {
        return ApiResponse.<T>builder()
                .data(data)
                .message(message)
                .statusCode(200)
                .success(true)
                .build();
    }

    public static ApiResponse<Void> successVoid(String message) {
        return ApiResponse.<Void>builder()
                .message(message)
                .statusCode(200)
                .success(true)
                .build();
    }

    public static <T> ApiResponse<T> error(String message, Integer statusCode) {
        return ApiResponse.<T>builder()
                .message(message)
                .statusCode(statusCode)
                .success(false)
                .build();
    }

    public static <T> ApiResponse<T> error(String message, Integer statusCode, T data) {
        return ApiResponse.<T>builder()
                .message(message)
                .statusCode(statusCode)
                .data(data)
                .success(false)
                .build();
    }

    public static <T> ApiResponse<T> error(String message, Integer statusCode, List<String> errors) {
        return ApiResponse.<T>builder()
                .message(message)
                .statusCode(statusCode)
                .errors(errors)
                .success(false)
                .build();
    }
}
