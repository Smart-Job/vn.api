package org.backend.common.exception;

import jakarta.validation.ConstraintViolationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.common.i18n.ErrorMessageLanguage;
import org.backend.common.response.ApiResponse;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.lang.reflect.Field;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private final ErrorMessageLanguage errorMessageLanguage;

    @ExceptionHandler(BaseException.class)
    public ResponseEntity<Object> handleBaseException(BaseException exception) {
        HttpStatus status = exception.getStatus();
        String message = resolveExceptionMessage(exception);
        if (exception.getData() != null) {
            return ResponseEntity.status(status).body(ApiResponse.error(message, status.value(), exception.getData()));
        }
        return buildErrorResponse(message, status);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        Map<String, Integer> fieldOrder = getFieldOrder(exception.getBindingResult().getTarget());
        String message = exception.getBindingResult().getFieldErrors().stream()
                .min(Comparator.comparingInt(error -> fieldOrder.getOrDefault(error.getField(), Integer.MAX_VALUE)))
                .map(error -> errorMessageLanguage.get(error.getDefaultMessage()))
                .orElseGet(() -> exception.getBindingResult().getGlobalErrors().stream()
                        .findFirst()
                        .map(error -> errorMessageLanguage.get(error.getDefaultMessage()))
                        .orElse(errorMessageLanguage.get(ErrorMessage.COMMON_VALIDATION_FAILED.getMessage())));

        return buildErrorResponse(message, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Object> handleConstraintViolationException(ConstraintViolationException exception) {
        String message = exception.getConstraintViolations()
                .stream()
                .findFirst()
                .map(violation -> errorMessageLanguage.get(violation.getMessage()))
                .orElse(errorMessageLanguage.get(ErrorMessage.COMMON_VALIDATION_FAILED.getMessage()));

        return buildErrorResponse(message, HttpStatus.BAD_REQUEST);
    }

    @Override
    protected ResponseEntity<Object> handleMissingServletRequestParameter(
            MissingServletRequestParameterException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        String error = errorMessageLanguage.get(ErrorMessage.COMMON_REQUIRED_PARAMETER_MISSING.getMessage());

        return buildErrorResponse(error, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Object> handleMethodArgumentTypeMismatchException(MethodArgumentTypeMismatchException exception) {
        String error = errorMessageLanguage.get(ErrorMessage.COMMON_INVALID_FORMAT.getMessage());

        return buildErrorResponse(error, HttpStatus.BAD_REQUEST);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        return buildErrorResponse(
                errorMessageLanguage.get(ErrorMessage.COMMON_INVALID_REQUEST_BODY.getMessage()),
                HttpStatus.BAD_REQUEST);
    }

    @Override
    protected ResponseEntity<Object> handleHttpRequestMethodNotSupported(
            HttpRequestMethodNotSupportedException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        return buildErrorResponse(
                errorMessageLanguage.get(ErrorMessage.COMMON_METHOD_NOT_ALLOWED.getMessage()),
                HttpStatus.METHOD_NOT_ALLOWED);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMediaTypeNotSupported(
            HttpMediaTypeNotSupportedException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        return buildErrorResponse(
                errorMessageLanguage.get(ErrorMessage.COMMON_UNSUPPORTED_MEDIA_TYPE.getMessage()),
                HttpStatus.UNSUPPORTED_MEDIA_TYPE);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Object> handleAccessDeniedException(AccessDeniedException exception) {
        return buildErrorResponse(
                errorMessageLanguage.get(ErrorMessage.COMMON_FORBIDDEN.getMessage()),
                HttpStatus.FORBIDDEN);
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<Object> handleOptimisticLockingFailure(ObjectOptimisticLockingFailureException exception) {
        if (exception.getPersistentClassName() != null && exception.getPersistentClassName().endsWith(".LookupValue"))
            return buildErrorResponse(errorMessageLanguage.get(ErrorMessage.LOOKUP_MODIFIED.getMessage()), HttpStatus.CONFLICT);
        if (exception.getPersistentClassName() != null && exception.getPersistentClassName().endsWith(".EmployerPost"))
            return buildErrorResponse(errorMessageLanguage.get(ErrorMessage.POST_MODIFIED.getMessage()), HttpStatus.CONFLICT);
        if (exception.getPersistentClassName() != null && exception.getPersistentClassName().startsWith("org.backend.company."))
            return buildErrorResponse(errorMessageLanguage.get(ErrorMessage.COMPANY_MODIFIED.getMessage()), HttpStatus.CONFLICT);
        if (exception.getPersistentClassName() != null && exception.getPersistentClassName().endsWith(".User"))
            return buildErrorResponse(errorMessageLanguage.get(ErrorMessage.USER_MODIFIED.getMessage()), HttpStatus.CONFLICT);
        ErrorMessage error = exception.getPersistentClassName() != null
                && exception.getPersistentClassName().endsWith(".Interview")
                ? ErrorMessage.INTERVIEW_MODIFIED : ErrorMessage.APPLICATION_MODIFIED;
        return buildErrorResponse(errorMessageLanguage.get(error.getMessage()), HttpStatus.CONFLICT);
    }

    /**
     * Vi phạm unique / FK khi hai request cùng qua bước kiểm tra trước rồi cùng ghi. Service đã kiểm tra trước
     * (đơn trùng, buổi đang mở, đề xuất đang chờ…), nên đây chỉ là chốt chặn cho request chạy song song.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Object> handleDataIntegrityViolation(DataIntegrityViolationException exception) {
        log.warn("Data integrity violation: {}", exception.getMostSpecificCause().getMessage());
        return buildErrorResponse(
                errorMessageLanguage.get(ErrorMessage.COMMON_CONFLICT.getMessage()),
                HttpStatus.CONFLICT);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleException(Exception exception) {
        log.error("Unexpected error", exception);

        return buildErrorResponse(
                errorMessageLanguage.get(ErrorMessage.COMMON_INTERNAL_SERVER_ERROR.getMessage()),
                HttpStatus.INTERNAL_SERVER_ERROR);
    }

    private Map<String, Integer> getFieldOrder(Object target) {
        Map<String, Integer> order = new HashMap<>();
        if (target == null) {
            return order;
        }

        Field[] fields = target.getClass().getDeclaredFields();
        for (int i = 0; i < fields.length; i++) {
            order.put(fields[i].getName(), i);
        }
        return order;
    }

    private String resolveExceptionMessage(BaseException exception) {
        if (exception.getErrorMessage() == null) {
            return exception.getMessage();
        }
        return errorMessageLanguage.get(exception.getErrorMessage().getMessage(), exception.getArgs());
    }

    private ResponseEntity<Object> buildErrorResponse(String message, HttpStatus status) {
        return ResponseEntity.status(status)
                .body(ApiResponse.error(message, status.value()));
    }
}
