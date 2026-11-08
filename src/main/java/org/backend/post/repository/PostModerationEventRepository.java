package org.backend.post.repository;

import org.backend.post.entity.PostModerationEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface PostModerationEventRepository extends JpaRepository<PostModerationEvent, Long>, JpaSpecificationExecutor<PostModerationEvent> {
    Page<PostModerationEvent> findByPostIdOrderByOccurredAtDescIdDesc(Long postId, Pageable pageable);
}
