package org.backend.resume.util;

import org.backend.resume.dto.request.ResumePageFilterRequest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

public final class ResumePagination {

    private ResumePagination() {
    }

    public static Pageable pageable(ResumePageFilterRequest request, Sort sort) {
        int page = request.getPage() == null ? 0 : Math.max(request.getPage(), 0);
        int size = request.getSize() == null ? 20 : Math.min(Math.max(request.getSize(), 1), 100);
        return PageRequest.of(page, size, sort);
    }

    public static String keyword(String value) {
        return value == null || value.isBlank() ? null : value.trim().toLowerCase(java.util.Locale.ROOT);
    }
}
