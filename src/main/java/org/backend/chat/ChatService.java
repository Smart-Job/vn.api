package org.backend.chat;

import org.backend.chat.ChatModels.Actor;
import org.backend.chat.ChatModels.Conversation;
import org.backend.chat.ChatModels.Event;
import org.backend.chat.ChatModels.Inbox;
import org.backend.chat.ChatModels.Message;
import org.backend.chat.ChatModels.MessagePage;
import org.backend.chat.ChatModels.OpenRequest;
import org.backend.chat.ChatModels.Participants;
import org.backend.chat.ChatModels.ReadReceipt;
import org.backend.chat.ChatModels.ReadRequest;
import org.backend.chat.ChatModels.SendRequest;
import org.backend.chat.ChatModels.State;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ForbiddenException;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.service.UserService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@ConditionalOnProperty(prefix = "app.chat", name = "enabled", havingValue = "true", matchIfMissing = true)
@Transactional(timeout = 10)
public class ChatService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_MESSAGE_LENGTH = 4000;

    private final ChatRepository repository;
    private final UserService users;
    private final ChatRealtime realtime;
    private final ApplicationEventPublisher events;

    public ChatService(
            ChatRepository repository,
            UserService users,
            ChatRealtime realtime,
            ApplicationEventPublisher events) {
        this.repository = repository;
        this.users = users;
        this.realtime = realtime;
        this.events = events;
    }

    public Conversation open(OpenRequest request) {
        long actorId = actor().id();
        if (request == null || request.applicationId() == null || request.applicationId() < 1) {
            throw new BadRequestException("applicationId must be a positive ID");
        }
        Participants participants = repository.eligibleApplication(request.applicationId());
        if (!participants.contains(actorId)) {
            throw new ResourceNotFoundException();
        }

        long conversationId = repository.open(participants);
        State state = repository.state(conversationId, actorId, false);
        events.publishEvent(new Event(state.users(), "conversation.updated", Map.of("conversationId", conversationId)));
        return online(repository.conversation(conversationId, actorId));
    }

    @Transactional(readOnly = true, timeout = 10)
    public Inbox inbox(int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("page>=0 and size=1..100 required");
        }
        Inbox inbox = repository.inbox(actor().id(), page, size);
        List<Conversation> conversations = inbox.items().stream().map(this::online).toList();
        return new Inbox(conversations, inbox.page(), inbox.size(), inbox.totalItems(),
                inbox.unreadMessages(), inbox.unreadConversations());
    }

    @Transactional(readOnly = true, timeout = 10)
    public MessagePage messages(long conversationId, Long before, Long after, int size) {
        long actorId = actor().id();
        repository.state(conversationId, actorId, false);
        boolean invalidCursor = (before != null && before < 1) || (after != null && after < 0);
        boolean multipleCursors = before != null && after != null;
        if (size < 1 || size > MAX_PAGE_SIZE || invalidCursor || multipleCursors) {
            throw new BadRequestException("size=1..100; use beforeSequence>0 or afterSequence>=0, not both");
        }

        List<Message> items = new ArrayList<>(repository.messages(conversationId, before, after, size + 1));
        boolean hasMore = items.size() > size;
        if (hasMore) {
            items.removeLast();
        }
        if (after == null) {
            Collections.reverse(items);
        }
        Long firstSequence = items.isEmpty() ? null : items.getFirst().sequence();
        Long lastSequence = items.isEmpty() ? null : items.getLast().sequence();
        return new MessagePage(items, hasMore, firstSequence, lastSequence);
    }

    public Message send(long conversationId, SendRequest request) {
        long senderId = actor().id();
        String content = validateMessageContent(request);

        // Lock the conversation before checking for a retry or writing a new message.
        State state = repository.state(conversationId, senderId, true);
        if (!repository.canSend(state)) {
            throw new ForbiddenException("Conversation participant or company is unavailable");
        }

        UUID clientMessageId = request.clientMessageId();
        Message existing = repository.retry(conversationId, senderId, clientMessageId);
        if (existing != null) {
            if (!existing.content().equals(content)) {
                throw new ConflictException("clientMessageId was already used for different content");
            }
            return existing;
        }

        Message message = repository.insert(state, senderId, clientMessageId, content);
        events.publishEvent(new Event(state.users(), "message.created", message));
        return message;
    }

    private String validateMessageContent(SendRequest request) {
        if (request == null || request.clientMessageId() == null || request.content() == null) {
            throw new BadRequestException("clientMessageId UUID and content are required");
        }
        String content = request.content().strip();
        if (content.isBlank() || content.codePointCount(0, content.length()) > MAX_MESSAGE_LENGTH
                || content.indexOf('\u0000') >= 0) {
            throw new BadRequestException("content must contain 1..4000 characters, without null characters");
        }
        return content;
    }

    public ReadReceipt read(long conversationId, ReadRequest request) {
        long readerId = actor().id();
        State state = repository.state(conversationId, readerId, true);
        Long throughSequence = request == null ? null : request.throughSequence();
        if (throughSequence == null || throughSequence < 0 || throughSequence > state.lastSequence()) {
            throw new BadRequestException("throughSequence must be between 0 and the last message sequence");
        }
        ReadReceipt receipt = repository.read(state, readerId, throughSequence);
        events.publishEvent(new Event(state.users(), "conversation.read", receipt));
        return receipt;
    }

    private Actor actor() {
        User user = users.getCurrentUserLogin();
        UserRole role = user.getRole();
        boolean participant = role == UserRole.EMPLOYER || role == UserRole.JOB_SEEKER;
        if (!user.isActive() || !user.isEmailVerified() || !participant) {
            throw new ForbiddenException("Recruitment chat requires an active verified employer or job seeker");
        }
        return new Actor(user.getId(), role);
    }

    private Conversation online(Conversation conversation) {
        return new Conversation(conversation.id(), conversation.companyId(), conversation.companyName(),
                conversation.sourceApplicationId(), conversation.peerId(), conversation.peerName(), conversation.peerRole(),
                conversation.peerAvatarFileId(), realtime.isOnline(conversation.peerId()), conversation.lastSequence(),
                conversation.myReadSequence(), conversation.peerReadSequence(), conversation.unreadCount(),
                conversation.lastMessage(), conversation.createdAt(), conversation.updatedAt());
    }
}
