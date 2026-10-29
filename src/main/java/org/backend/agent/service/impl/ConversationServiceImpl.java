package org.backend.agent.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.agent.dto.request.ConversationFilterRequest;
import org.backend.agent.dto.response.ConversationDetailResponse;
import org.backend.agent.dto.response.ConversationMessageResponse;
import org.backend.agent.dto.response.ConversationResponse;
import org.backend.agent.entity.Conversation;
import org.backend.agent.entity.ConversationMessage;
import org.backend.agent.llm.dto.ChatMessage;
import org.backend.agent.repository.ConversationMessageRepository;
import org.backend.agent.repository.ConversationRepository;
import org.backend.agent.service.ConversationService;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.response.PageResponse;
import org.backend.user.entity.User;
import org.backend.user.service.UserService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ConversationServiceImpl implements ConversationService {

    private static final int TITLE_MAX_LENGTH = 100;

    private final ConversationRepository conversationRepository;
    private final ConversationMessageRepository messageRepository;
    private final UserService userService;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ConversationResponse> search(ConversationFilterRequest request) {
        ConversationFilterRequest filter = request == null ? new ConversationFilterRequest() : request;
        filter.setUserId(userService.getCurrentUserLogin().getId());
        return PageResponse.from(conversationRepository.findAll(filter.toSpecification(), filter.toPageable())
                .map(ConversationResponse::from));
    }

    @Override
    @Transactional(readOnly = true)
    public ConversationDetailResponse latest() {
        return conversationRepository.findFirstByUserIdOrderByLastMessageAtDescIdDesc(
                        userService.getCurrentUserLogin().getId())
                .map(this::detail)
                .orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public ConversationDetailResponse get(Long id) {
        return detail(owned(id));
    }

    @Override
    @Transactional
    public Long start(User user, String firstMessage, Instant at) {
        return conversationRepository.save(Conversation.builder()
                .userId(user.getId())
                .title(title(firstMessage))
                .lastMessageAt(at)
                .build()).getId();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChatMessage> recentHistory(Long conversationId, int limit) {
        Long id = owned(conversationId).getId();
        if (limit <= 0) {
            return List.of();
        }
        List<ConversationMessage> recent = new ArrayList<>(
                messageRepository.findByConversationIdOrderByIdDesc(id, PageRequest.of(0, limit)));
        Collections.reverse(recent);
        return recent.stream()
                .map(message -> new ChatMessage(message.getRole().chatRole(), message.getContent()))
                .toList();
    }

    private Conversation owned(Long id) {
        return conversationRepository.findByIdAndUserId(id, userService.getCurrentUserLogin().getId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.AGENT_CONVERSATION_NOT_FOUND));
    }

    private ConversationDetailResponse detail(Conversation conversation) {
        return ConversationDetailResponse.from(conversation,
                messageRepository.findByConversationIdOrderByIdAsc(conversation.getId()).stream()
                        .map(this::toResponse)
                        .toList());
    }

    private ConversationMessageResponse toResponse(ConversationMessage message) {
        return new ConversationMessageResponse(message.getId(), message.getRole().chatRole(), message.getContent(),
                message.getResumeId(), jobs(message), message.getCreatedAt());
    }

    private JsonNode jobs(ConversationMessage message) {
        if (message.getJobs() == null) {
            return null;
        }
        try {
            return objectMapper.readTree(message.getJobs());
        } catch (JsonProcessingException exception) {
            log.warn("Cannot read jobs of conversation message {}", message.getId(), exception);
            return null;
        }
    }

    private static String title(String firstMessage) {
        String title = firstMessage.strip().replaceAll("\\s+", " ");
        return title.length() <= TITLE_MAX_LENGTH ? title : title.substring(0, TITLE_MAX_LENGTH - 3) + "...";
    }
}
