package org.backend.common.dto;

import lombok.Getter;
import lombok.Setter;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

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

    public abstract Specification<T> toSpecification();

    public Pageable toPageable() {
        int safePage = page == null || page < 0 ? 0 : page;
        int safeSize = size == null || size < 1 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);
        return PageRequest.of(safePage, safeSize, sort());
    }

    protected Sort sort() {
        return Sort.by(Sort.Direction.DESC, CREATED_AT, ID);
    }
}
