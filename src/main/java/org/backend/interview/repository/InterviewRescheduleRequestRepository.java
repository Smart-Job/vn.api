package org.backend.interview.repository;

import org.backend.interview.entity.InterviewRescheduleRequest;
import org.backend.interview.enums.RescheduleRequestStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InterviewRescheduleRequestRepository extends JpaRepository<InterviewRescheduleRequest, Long> {

    Optional<InterviewRescheduleRequest> findFirstByInterview_IdAndStatus(Long interviewId, RescheduleRequestStatus status);

    long countByInterview_Id(Long interviewId);

    List<InterviewRescheduleRequest> findByInterview_IdOrderByCreatedAtAscIdAsc(Long interviewId);

    @EntityGraph(attributePaths = {"interview"})
    List<InterviewRescheduleRequest> findByInterview_IdInAndStatus(Collection<Long> interviewIds,
                                                                  RescheduleRequestStatus status);

    @Query("""
            SELECT r.interview.id, COUNT(r) FROM InterviewRescheduleRequest r
            WHERE r.interview.id IN :interviewIds
            GROUP BY r.interview.id
            """)
    List<Object[]> countByInterviewIds(@Param("interviewIds") Collection<Long> interviewIds);
}
