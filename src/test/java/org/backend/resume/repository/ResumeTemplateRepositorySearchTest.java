package org.backend.resume.repository;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.backend.resume.entity.ResumeTemplate;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ResumeTemplateRepositorySearchTest {
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void omitsAllOptionalFiltersWhenAbsent() {
        ResumeTemplateRepository repository = mock(ResumeTemplateRepository.class, CALLS_REAL_METHODS);
        var pageable = PageRequest.of(0, 20);
        when(repository.findAll(any(Specification.class), eq(pageable))).thenReturn(Page.empty(pageable));

        repository.search(null, null, null, null, pageable);

        var specification = org.mockito.ArgumentCaptor.forClass(Specification.class);
        verify(repository).findAll(specification.capture(), eq(pageable));
        Root<ResumeTemplate> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Predicate all = mock(Predicate.class);
        when(cb.and(any(Predicate[].class))).thenReturn(all);

        assertSame(all, specification.getValue().toPredicate(root, query, cb));
        verifyNoInteractions(root);
        verify(cb).and(new Predicate[0]);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void appliesOnlyProvidedDateBounds() {
        ResumeTemplateRepository repository = mock(ResumeTemplateRepository.class, CALLS_REAL_METHODS);
        var pageable = PageRequest.of(0, 20);
        when(repository.findAll(any(Specification.class), eq(pageable))).thenReturn(Page.empty(pageable));
        Instant from = Instant.parse("2026-11-01T00:00:00Z");
        Instant to = Instant.parse("2026-11-10T00:00:00Z");

        repository.search(null, null, from, to, pageable);

        var specification = org.mockito.ArgumentCaptor.forClass(Specification.class);
        verify(repository).findAll(specification.capture(), eq(pageable));
        Root<ResumeTemplate> root = mock(Root.class);
        Path<Instant> createdAt = mock(Path.class);
        when(root.<Instant>get("createdAt")).thenReturn(createdAt);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Predicate after = mock(Predicate.class);
        Predicate before = mock(Predicate.class);
        when(cb.greaterThanOrEqualTo(createdAt, from)).thenReturn(after);
        when(cb.lessThan(createdAt, to)).thenReturn(before);

        specification.getValue().toPredicate(root, mock(CriteriaQuery.class), cb);

        verify(cb).greaterThanOrEqualTo(createdAt, from);
        verify(cb).lessThan(createdAt, to);
        verify(cb).and(new Predicate[]{after, before});
    }
}
