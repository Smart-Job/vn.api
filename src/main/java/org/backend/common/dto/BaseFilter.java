package org.backend.common.dto;

import lombok.Getter;
import lombok.Setter;
import io.swagger.v3.oas.annotations.media.Schema;
import org.backend.common.exception.BadRequestException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;

@Getter
@Setter
public abstract class BaseFilter<T> {
    protected static final String ID = "id";
    protected static final String CREATED_AT = "createdAt";
    protected static final String LAST_MODIFIED_AT = "lastModifiedAt";

    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_SIZE = 100;

    private Integer page = 0;
    private Integer size = DEFAULT_SIZE;
    /** Inclusive creation instant. */
    @Schema(description = "Inclusive creation timestamp (ISO-8601 with timezone).")
    private Instant createdFrom;
    /** Exclusive creation instant. */
    @Schema(description = "Exclusive creation timestamp (ISO-8601 with timezone).")
    private Instant createdTo;

    public abstract Specification<T> toSpecification();

    protected Specification<T> createdAtSpecification() {
        validateRange(createdFrom, createdTo, "createdFrom/createdTo");
        return (root, query, cb) -> {
            if (createdFrom == null && createdTo == null) return cb.conjunction();
            if (createdFrom == null) return cb.lessThan(root.get(CREATED_AT), createdTo);
            if (createdTo == null) return cb.greaterThanOrEqualTo(root.get(CREATED_AT), createdFrom);
            return cb.and(cb.greaterThanOrEqualTo(root.get(CREATED_AT), createdFrom),
                    cb.lessThan(root.get(CREATED_AT), createdTo));
        };
    }

    public static void validateRange(Instant from, Instant to, String name) {
        if (from != null && to != null && !from.isBefore(to)) {
            throw new BadRequestException(name + " must have from before to");
        }
    }

    public Pageable toPageable() {
        int safePage = page == null || page < 0 ? 0 : page;
        int safeSize = size == null || size < 1 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);
        return PageRequest.of(safePage, safeSize, sort());
    }

    protected Sort sort() {
        return Sort.by(Sort.Direction.DESC, CREATED_AT, ID);
    }
}
