package org.backend.application.repository;

import org.backend.application.entity.ApplicationStatusHistory;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ApplicationStatusHistoryRepository extends JpaRepository<ApplicationStatusHistory, Long> {

    @EntityGraph(attributePaths = {"actor"})
    List<ApplicationStatusHistory> findByApplication_IdOrderByCreatedAtAscIdAsc(Long applicationId);
}
