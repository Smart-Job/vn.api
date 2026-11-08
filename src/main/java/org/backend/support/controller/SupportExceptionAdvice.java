package org.backend.support.controller;

import org.backend.common.response.ApiResponse;
import org.backend.support.config.SupportEnabled;
import org.backend.support.exception.SupportException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Scoped advice: shared controller parsing/errors are not changed. Never logs a request body or SQL details. */
@RestControllerAdvice(basePackages="org.backend.support.controller")
@SupportEnabled
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SupportExceptionAdvice extends ResponseEntityExceptionHandler {
    @ExceptionHandler(SupportException.class)
    public ResponseEntity<Object> support(SupportException error) {
        return ResponseEntity.status(error.status()).contentType(MediaType.APPLICATION_JSON).body(ApiResponse.error(error.code(),error.getMessage(),error.status().value(),error.detail()));
    }
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Object> denied(AccessDeniedException error) {
        return support(SupportException.forbidden("SUPPORT_PERMISSION_REQUIRED","Bạn chưa có quyền thực hiện thao tác hỗ trợ này"));
    }
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex,Object body,HttpHeaders headers,HttpStatusCode status,WebRequest request) {
        String message=status.value()==400?"Dữ liệu yêu cầu hỗ trợ không hợp lệ":"Không thể thực hiện yêu cầu hỗ trợ";
        String code=status.value()==400?"SUPPORT_INVALID_INPUT":"SUPPORT_REQUEST_FAILED";
        return new ResponseEntity<>(ApiResponse.error(code,message,status.value()),headers,status);
    }
}
