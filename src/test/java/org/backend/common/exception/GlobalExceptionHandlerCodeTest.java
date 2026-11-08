package org.backend.common.exception;

import org.backend.common.i18n.ErrorMessageLanguage;
import org.backend.common.response.ApiResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.context.request.WebRequest;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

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
}
