package org.backend.agent.repository;

import org.backend.agent.entity.Conversation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface ConversationRepository extends JpaRepository<Conversation, Long>, JpaSpecificationExecutor<Conversation> {

    Optional<Conversation> findByIdAndUserId(Long id, Long userId);

    Optional<Conversation> findFirstByUserIdOrderByLastMessageAtDescIdDesc(Long userId);
}
