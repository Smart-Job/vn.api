package org.backend.support;

import org.backend.common.response.ApiResponse;
import org.backend.support.controller.SupportExceptionAdvice;
import org.backend.support.exception.SupportException;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SupportExceptionCodeTest {
    @Test
    void supportCodeIsAvailableAtTopLevelAndInExistingDetail() {
        var response = new SupportExceptionAdvice().support(
                SupportException.conflict("SUPPORT_ACTIVE_EXISTS", "Already open"));

        ApiResponse<?> body = assertInstanceOf(ApiResponse.class, response.getBody());
        assertEquals("SUPPORT_ACTIVE_EXISTS", body.getCode());
        assertEquals("SUPPORT_ACTIVE_EXISTS", ((Map<?, ?>) body.getData()).get("code"));
    }
}
