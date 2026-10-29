package org.backend.agent.repository;

import org.backend.agent.entity.ConversationMessage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ConversationMessageRepository extends JpaRepository<ConversationMessage, Long> {

    /** Tin của người dùng và trợ lý lưu cùng giao dịch, theo thứ tự đó, nên id tăng đúng thứ tự hội thoại. */
    List<ConversationMessage> findByConversationIdOrderByIdAsc(Long conversationId);

    List<ConversationMessage> findByConversationIdOrderByIdDesc(Long conversationId, Pageable pageable);
}
