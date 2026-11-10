package org.backend.application.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import lombok.RequiredArgsConstructor;
import org.backend.application.entity.Application;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class ApplicationStatusCountRepositoryImpl implements ApplicationStatusCountRepository {
    private final EntityManager entityManager;

    @Override
    public List<Object[]> countByStatus(Long employerId, Long postId, Integer recruitmentRound,
                                        String keyword, Instant appliedFrom, Instant appliedTo) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Object[]> query = cb.createQuery(Object[].class);
        Root<Application> application = query.from(Application.class);
        var post = application.join("post");
        var company = post.join("company");
        List<Predicate> predicates = new ArrayList<>();
        predicates.add(cb.equal(post.get("employer").get("id"), employerId));
        if (postId != null) {
            predicates.add(cb.equal(post.get("id"), postId));
        }
        if (recruitmentRound != null) {
            predicates.add(cb.equal(application.get("recruitmentRound"), recruitmentRound));
        }
        if (keyword != null) {
            predicates.add(cb.or(
                    cb.like(cb.lower(application.get("fullName")), keyword),
                    cb.like(cb.lower(application.get("email")), keyword),
                    cb.like(cb.lower(application.get("phone")), keyword),
                    cb.like(cb.lower(post.get("title")), keyword),
                    cb.like(cb.lower(company.get("name")), keyword)));
        }
        if (appliedFrom != null) {
            predicates.add(cb.greaterThanOrEqualTo(application.get("createdAt"), appliedFrom));
        }
        if (appliedTo != null) {
            predicates.add(cb.lessThanOrEqualTo(application.get("createdAt"), appliedTo));
        }
        query.multiselect(application.get("status"), cb.count(application));
        query.where(predicates.toArray(Predicate[]::new));
        query.groupBy(application.get("status"));
        return entityManager.createQuery(query).getResultList();
    }
}
