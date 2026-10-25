package org.backend.post.repository;

import org.backend.post.entity.PostModerationEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PostModerationEventRepository extends JpaRepository<PostModerationEvent, Long> {
    Page<PostModerationEvent> findByPostIdOrderByOccurredAtDescIdDesc(Long postId, Pageable pageable);
}
