package org.backend.common.exception;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.metadata.ConstraintDescriptor;
import org.backend.common.i18n.ErrorMessageLanguage;
import org.backend.common.response.ApiResponse;
import org.backend.resume.dto.request.CreateResumeRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.context.request.WebRequest;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GlobalExceptionHandlerCodeTest {
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler(mock(ErrorMessageLanguage.class));

    @Test
    void applicationErrorKeepsItsBusinessCodeAndDetail() {
        var exception = new BadRequestException(ErrorMessage.APPLICATION_POSITIONS_FILLED)
                .withData(Map.of("remaining", 0));

        ResponseEntity<Object> response = handler.handleBaseException(exception);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        ApiResponse<?> body = assertInstanceOf(ApiResponse.class, response.getBody());
        assertEquals("APPLICATION_POSITIONS_FILLED", body.getCode());
        assertEquals(400, body.getStatusCode());
        assertEquals(Map.of("remaining", 0), body.getData());
        assertFalse(body.isSuccess());
    }

    @Test
    void freeTextErrorUsesStableGenericCode() {
        ResponseEntity<Object> response = handler.handleBaseException(new ConflictException("Role changed"));

        ApiResponse<?> body = assertInstanceOf(ApiResponse.class, response.getBody());
        assertEquals("COMMON_CONFLICT", body.getCode());
        assertEquals("Role changed", body.getMessage());
    }

    @Test
    void otherMvcErrorsAlsoUseTheErrorEnvelope() {
        ResponseEntity<Object> response = handler.handleExceptionInternal(
                new Exception(), null, new HttpHeaders(), HttpStatus.NOT_FOUND, mock(WebRequest.class));

        ApiResponse<?> body = assertInstanceOf(ApiResponse.class, response.getBody());
        assertEquals("COMMON_RESOURCE_NOT_FOUND", body.getCode());
        assertEquals(404, body.getStatusCode());
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void defaultBeanValidationMessageUsesLocalizedFallback() throws NoSuchFieldException {
        ErrorMessageLanguage language = mock(ErrorMessageLanguage.class);
        when(language.get("must not be blank")).thenReturn("must not be blank");
        when(language.get(ErrorMessage.COMMON_REQUIRED_PARAMETER_MISSING.getMessage()))
                .thenReturn("Trường bắt buộc không được để trống");
        ConstraintViolation<?> violation = mock(ConstraintViolation.class);
        ConstraintDescriptor descriptor = mock(ConstraintDescriptor.class);
        when(violation.getMessage()).thenReturn("must not be blank");
        when(violation.getConstraintDescriptor()).thenReturn(descriptor);
        when(descriptor.getAnnotation()).thenReturn(
                CreateResumeRequest.class.getDeclaredField("title").getAnnotation(NotBlank.class));

        ResponseEntity<Object> response = new GlobalExceptionHandler(language)
                .handleConstraintViolationException(new ConstraintViolationException(Set.of(violation)));

        ApiResponse<?> body = assertInstanceOf(ApiResponse.class, response.getBody());
        assertEquals("Trường bắt buộc không được để trống", body.getMessage());
    }
}
