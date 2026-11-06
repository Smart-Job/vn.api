package org.backend.post.repository;

import org.backend.post.entity.AdminPostRiskAssessment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;

public interface AdminPostRiskAssessmentRepository extends JpaRepository<AdminPostRiskAssessment, Long> {
    List<AdminPostRiskAssessment> findByPostIdIn(Collection<Long> postIds);

    @Transactional
    @Modifying
    @Query(value = "update admin_post_risk_assessments set status = :status, result_json = :resultJson, updated_at = :updatedAt "
            + "where post_id = :postId and request_id = :requestId and status = 'PENDING'", nativeQuery = true)
    int finishIfCurrent(@Param("postId") Long postId, @Param("requestId") String requestId,
                        @Param("status") String status, @Param("resultJson") String resultJson,
                        @Param("updatedAt") java.time.Instant updatedAt);
}
