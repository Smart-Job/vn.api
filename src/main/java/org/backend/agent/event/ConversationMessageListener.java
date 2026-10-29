package org.backend.agent.event;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.agent.entity.Conversation;
import org.backend.agent.entity.ConversationMessage;
import org.backend.agent.enums.ConversationMessageRole;
import org.backend.agent.repository.ConversationMessageRepository;
import org.backend.agent.repository.ConversationRepository;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Lưu tin nhắn ngoài luồng request. Dùng @EventListener chứ không phải @TransactionalEventListener vì
 * AgentService không chạy trong giao dịch, nên sự kiện kiểu sau commit sẽ không bao giờ được gọi.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ConversationMessageListener {

    private final ConversationRepository conversationRepository;
    private final ConversationMessageRepository messageRepository;
    private final ObjectMapper objectMapper;

    @Async
    @EventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void handle(ConversationExchangedEvent event) {
        Conversation conversation = conversationRepository.findById(event.conversationId()).orElse(null);
        if (conversation == null) {
            log.warn("Conversation {} not found, messages dropped", event.conversationId());
            return;
        }
        messageRepository.saveAll(List.of(
                ConversationMessage.builder().conversationId(conversation.getId()).role(ConversationMessageRole.USER)
                        .content(event.question()).resumeId(event.resumeId()).build(),
                ConversationMessage.builder().conversationId(conversation.getId()).role(ConversationMessageRole.ASSISTANT)
                        .content(event.reply()).jobs(jobs(event)).build()));
        if (conversation.getLastMessageAt() == null || event.answeredAt().isAfter(conversation.getLastMessageAt())) {
            conversation.setLastMessageAt(event.answeredAt());
        }
    }

    private String jobs(ConversationExchangedEvent event) {
        if (event.jobs() == null || event.jobs().isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(event.jobs());
        } catch (JsonProcessingException exception) {
            log.warn("Cannot serialize jobs of conversation {}", event.conversationId(), exception);
            return null;
        }
    }
}
