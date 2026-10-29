package org.backend.home.dto.response;

import java.util.List;

public record HomeCategoryResponse(
        String code,
        String name,
        long jobCount,
        List<String> jobPositionCodes) implements java.io.Serializable {
}
