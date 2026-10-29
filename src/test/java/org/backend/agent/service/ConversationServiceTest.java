package org.backend.agent.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.agent.dto.response.ConversationDetailResponse;
import org.backend.agent.entity.Conversation;
import org.backend.agent.entity.ConversationMessage;
import org.backend.agent.enums.ConversationMessageRole;
import org.backend.agent.llm.dto.ChatMessage;
import org.backend.agent.repository.ConversationMessageRepository;
import org.backend.agent.repository.ConversationRepository;
import org.backend.agent.service.impl.ConversationServiceImpl;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.exception.UnauthorizedException;
import org.backend.user.entity.User;
import org.backend.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConversationServiceTest {

    private final ConversationRepository conversationRepository = mock(ConversationRepository.class);
    private final ConversationMessageRepository messageRepository = mock(ConversationMessageRepository.class);
    private final UserService userService = mock(UserService.class);
    private final ConversationService service = new ConversationServiceImpl(conversationRepository, messageRepository,
            userService, new ObjectMapper());
    private final Conversation conversation = Conversation.builder().id(55L).title("Việc Java").build();

    @BeforeEach
    void setUp() {
        when(userService.getCurrentUserLogin()).thenReturn(User.builder().id(7L).build());
        when(conversationRepository.findByIdAndUserId(55L, 7L)).thenReturn(Optional.of(conversation));
    }

    @Test
    void recentHistoryReturnsLatestMessagesOldestFirst() {
        when(messageRepository.findByConversationIdOrderByIdDesc(55L, PageRequest.of(0, 2))).thenReturn(List.of(
                message(4L, ConversationMessageRole.ASSISTANT, "đáp 2", null),
                message(3L, ConversationMessageRole.USER, "hỏi 2", null)));

        List<ChatMessage> history = service.recentHistory(55L, 2);

        assertEquals(List.of(new ChatMessage("user", "hỏi 2"), new ChatMessage("assistant", "đáp 2")), history);
    }

    @Test
    void otherUsersConversationIsNotFoundAndAnonymousIsUnauthorized() {
        ResourceNotFoundException notFound = assertThrows(ResourceNotFoundException.class,
                () -> service.recentHistory(99L, 10));
        assertEquals(ErrorMessage.AGENT_CONVERSATION_NOT_FOUND, notFound.getErrorMessage());

        when(userService.getCurrentUserLogin()).thenThrow(new UnauthorizedException(ErrorMessage.COMMON_UNAUTHORIZED));
        assertThrows(UnauthorizedException.class, () -> service.get(55L));
    }

    @Test
    void detailReturnsMessagesWithJobSnapshots() {
        when(messageRepository.findByConversationIdOrderByIdAsc(55L)).thenReturn(List.of(
                message(1L, ConversationMessageRole.USER, "Việc Java?", null),
                message(2L, ConversationMessageRole.ASSISTANT, "Có 1 việc", "[{\"job\":{\"id\":72}}]")));

        ConversationDetailResponse detail = service.get(55L);

        assertEquals(List.of("user", "assistant"), detail.messages().stream().map(m -> m.role()).toList());
        assertNull(detail.messages().get(0).jobs());
        assertEquals(72, detail.messages().get(1).jobs().get(0).get("job").get("id").asInt());
    }

    @Test
    void latestIsNullWhenUserHasNoConversation() {
        when(conversationRepository.findFirstByUserIdOrderByLastMessageAtDescIdDesc(7L)).thenReturn(Optional.empty());

        assertNull(service.latest());
    }

    @Test
    void startUsesFirstMessageAsShortTitle() {
        when(conversationRepository.save(any())).thenAnswer(invocation -> {
            Conversation saved = invocation.getArgument(0);
            saved.setId(56L);
            return saved;
        });
        Instant at = Instant.parse("2026-10-29T03:00:00Z");

        assertEquals(56L, service.start(User.builder().id(7L).build(), "  Tìm việc\n  Java " + "x".repeat(200), at));

        ArgumentCaptor<Conversation> captor = ArgumentCaptor.forClass(Conversation.class);
        verify(conversationRepository).save(captor.capture());
        assertEquals(100, captor.getValue().getTitle().length());
        assertEquals("Tìm việc Java x", captor.getValue().getTitle().substring(0, 15));
        assertEquals(at, captor.getValue().getLastMessageAt());
    }

    private ConversationMessage message(Long id, ConversationMessageRole role, String content, String jobs) {
        return ConversationMessage.builder().id(id).conversationId(conversation.getId()).role(role).content(content)
                .jobs(jobs).build();
    }
}
