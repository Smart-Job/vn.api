package org.backend.application.repository;

import java.time.Instant;
import java.util.List;

public interface ApplicationStatusCountRepository {
    List<Object[]> countByStatus(Long employerId, Long postId, Integer recruitmentRound,
                                 String keyword, Instant appliedFrom, Instant appliedTo);
}
