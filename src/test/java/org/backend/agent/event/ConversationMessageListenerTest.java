package org.backend.agent.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.agent.entity.Conversation;
import org.backend.agent.entity.ConversationMessage;
import org.backend.agent.enums.ConversationMessageRole;
import org.backend.agent.repository.ConversationMessageRepository;
import org.backend.agent.repository.ConversationRepository;
import org.backend.home.dto.response.HomeJobResponse;
import org.backend.post.dto.response.EmployerPostResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConversationMessageListenerTest {

    private final ConversationRepository conversationRepository = mock(ConversationRepository.class);
    private final ConversationMessageRepository messageRepository = mock(ConversationMessageRepository.class);
    private final ConversationMessageListener listener = new ConversationMessageListener(conversationRepository,
            messageRepository, new ObjectMapper().findAndRegisterModules());

    @Test
    @SuppressWarnings("unchecked")
    void savesQuestionThenReplyAndMovesConversationUp() {
        Instant before = Instant.parse("2026-10-29T01:00:00Z");
        Instant at = Instant.parse("2026-10-29T02:00:00Z");
        Conversation conversation = Conversation.builder().id(55L).lastMessageAt(before).build();
        when(conversationRepository.findById(55L)).thenReturn(Optional.of(conversation));
        HomeJobResponse job = new HomeJobResponse(EmployerPostResponse.builder().id(72L).title("Java").build(),
                false, false, null, List.of());

        listener.handle(new ConversationExchangedEvent(55L, "Việc Java?", 3L, "Có 1 việc", List.of(job), at));

        ArgumentCaptor<List<ConversationMessage>> captor = ArgumentCaptor.forClass(List.class);
        verify(messageRepository).saveAll(captor.capture());
        List<ConversationMessage> saved = captor.getValue();
        assertEquals(List.of(ConversationMessageRole.USER, ConversationMessageRole.ASSISTANT),
                saved.stream().map(ConversationMessage::getRole).toList());
        assertEquals(3L, saved.get(0).getResumeId());
        assertNull(saved.get(0).getJobs());
        assertTrue(saved.get(1).getJobs().contains("\"id\":72"));
        assertEquals(at, conversation.getLastMessageAt());
    }

    @Test
    void missingConversationIsSkipped() {
        when(conversationRepository.findById(55L)).thenReturn(Optional.empty());

        listener.handle(new ConversationExchangedEvent(55L, "?", null, "ok", List.of(), Instant.now()));

        verify(messageRepository, never()).saveAll(any());
    }
}
