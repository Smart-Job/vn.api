package org.backend.post.repository;

import org.backend.post.entity.RecruitmentRound;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RecruitmentRoundRepository extends JpaRepository<RecruitmentRound, Long> {
    List<RecruitmentRound> findByPost_IdOrderByNumberDesc(Long postId);
    Optional<RecruitmentRound> findByPost_IdAndNumber(Long postId, Integer number);
}
