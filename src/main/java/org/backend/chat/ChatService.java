package org.backend.chat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.backend.chat.ChatModels.*;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ForbiddenException;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.user.enums.UserRole;
import org.backend.user.service.UserService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix="app.chat",name="enabled",havingValue="true",matchIfMissing=true)
@Transactional(timeout=10)
public class ChatService {
    private final ChatRepository repository;
    private final UserService users;
    private final ChatRealtime realtime;
    private final ApplicationEventPublisher events;

    public Conversation open(OpenRequest request) {
        var actor=actor();
        if(request==null || request.applicationId()==null || request.applicationId()<1)
            throw new BadRequestException("applicationId must be a positive ID");
        var participants=repository.eligibleApplication(request.applicationId());
        if(!participants.contains(actor.id())) throw new ResourceNotFoundException();
        long id=repository.open(participants);
        var state=repository.state(id,actor.id(),false);
        events.publishEvent(new Event(state.users(),"conversation.updated",Map.of("conversationId",id)));
        return online(repository.conversation(id,actor.id()));
    }

    @Transactional(readOnly=true,timeout=10)
    public Inbox inbox(int page,int size) {
        if(page<0 || size<1 || size>100) throw new BadRequestException("page>=0 and size=1..100 required");
        var result=repository.inbox(actor().id(),page,size);
        return new Inbox(result.items().stream().map(this::online).toList(),result.page(),result.size(),
                result.totalItems(),result.unreadMessages(),result.unreadConversations());
    }

    @Transactional(readOnly=true,timeout=10)
    public MessagePage messages(long id,Long before,Long after,int size) {
        long actor=actor().id();
        repository.state(id,actor,false);
        if(size<1 || size>100 || (before!=null && before<1) || (after!=null && after<0) || (before!=null && after!=null))
            throw new BadRequestException("size=1..100; use beforeSequence>0 or afterSequence>=0, not both");
        var items=new ArrayList<>(repository.messages(id,before,after,size+1));
        boolean more=items.size()>size;
        if(more) items.removeLast();
        if(after==null) Collections.reverse(items);
        return new MessagePage(items,more,items.isEmpty()?null:items.getFirst().sequence(),
                items.isEmpty()?null:items.getLast().sequence());
    }

    public Message send(long id,SendRequest request) {
        long actor=actor().id();
        if(request==null || request.clientMessageId()==null || request.content()==null)
            throw new BadRequestException("clientMessageId UUID and content are required");
        String content=request.content().strip();
        if(content.isBlank() || content.codePointCount(0,content.length())>4000 || content.indexOf('\u0000')>=0)
            throw new BadRequestException("content must contain 1..4000 characters, without null characters");
        var state=repository.state(id,actor,true);
        if(!repository.canSend(state)) throw new ForbiddenException("Conversation participant or company is unavailable");
        var old=repository.retry(id,actor,request.clientMessageId());
        if(old!=null) {
            if(!old.content().equals(content)) throw new ConflictException("clientMessageId was already used for different content");
            return old;
        }
        var result=repository.insert(state,actor,request.clientMessageId(),content);
        events.publishEvent(new Event(state.users(),"message.created",result));
        return result;
    }

    public ReadReceipt read(long id,ReadRequest request) {
        long actor=actor().id();
        var state=repository.state(id,actor,true);
        if(request==null || request.throughSequence()==null || request.throughSequence()<0 || request.throughSequence()>state.lastSequence())
            throw new BadRequestException("throughSequence must be between 0 and the last message sequence");
        var result=repository.read(state,actor,request.throughSequence());
        events.publishEvent(new Event(state.users(),"conversation.read",result));
        return result;
    }

    private Actor actor() {
        var user=users.getCurrentUserLogin();
        if(!user.isActive() || !user.isEmailVerified() || (user.getRole()!=UserRole.EMPLOYER && user.getRole()!=UserRole.JOB_SEEKER))
            throw new ForbiddenException("Recruitment chat requires an active verified employer or job seeker");
        return new Actor(user.getId(),user.getRole());
    }
    private Conversation online(Conversation c) {
        return new Conversation(c.id(),c.companyId(),c.companyName(),c.sourceApplicationId(),c.peerId(),c.peerName(),
                c.peerRole(),c.peerAvatarFileId(),realtime.isOnline(c.peerId()),c.lastSequence(),c.myReadSequence(),
                c.peerReadSequence(),c.unreadCount(),c.lastMessage(),c.createdAt(),c.updatedAt());
    }
}
