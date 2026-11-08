package org.backend.support.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.common.response.PageResponse;
import org.backend.support.config.SupportEnabled;
import org.backend.support.dto.SupportInput;
import org.backend.support.dto.SupportRequests;
import org.backend.support.dto.SupportRequests.Command;
import org.backend.support.dto.SupportResponses;
import org.backend.support.exception.SupportException;
import org.backend.support.model.SupportModels.*;
import org.backend.support.model.SupportTypes.*;
import org.backend.support.repository.SupportRepository;
import org.backend.support.security.SupportAccessPolicy;
import org.backend.user.enums.UserRole;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;

@Service
@SupportEnabled
public class SupportService {
    private final SupportRepository repository;
    private final SupportAccessPolicy policy;
    private final ObjectMapper json;
    private final TransactionTemplate write;
    private final TransactionTemplate read;

    public SupportService(SupportRepository repository,SupportAccessPolicy policy,ObjectMapper json,PlatformTransactionManager transactions) {
        this.repository=repository;this.policy=policy;this.json=json;
        write=new TransactionTemplate(transactions);write.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);write.setTimeout(10);
        read=new TransactionTemplate(transactions);read.setReadOnly(true);read.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);read.setTimeout(10);
    }
    private <T> T reading(Function<Void,T> work) { return read.execute(status->work.apply(null)); }
    private Conversation scoped(long id,Account actor,Mode mode,boolean lock) {
        Conversation c=repository.conversation(id,mode==Mode.REQUESTER?actor.id():null,lock);
        if(c==null) throw SupportException.notFound();return c;
    }
    private static String str(Long value) { return value==null?null:Long.toString(value); }
    private static String str(long value) { return Long.toString(value); }
    private static long id(String value) { return SupportInput.number(value,false,"conversationId"); }
    private static String keyword(String value) { return value==null?null:SupportInput.text(value,100,"keyword"); }
    private static void stateVersion(Conversation c,long expected) {
        if(c.getStateVersion()!=expected) throw new SupportException(HttpStatus.CONFLICT,"SUPPORT_STALE_STATE","Trạng thái đã thay đổi, hãy tải lại cuộc hỗ trợ",Map.of("currentStateVersion",c.getStateVersion()));
    }
    private static void unresolved(Conversation c) {
        if(c.getStatus()==Status.RESOLVED) throw SupportException.conflict("SUPPORT_CONVERSATION_RESOLVED","Cuộc hỗ trợ đã giải quyết, cần mở lại để gửi tin");
    }
    private static void assigned(Conversation c,Account actor) {
        if(!Objects.equals(c.getAssignedAdminId(),actor.id())) throw SupportException.forbidden("SUPPORT_NOT_ASSIGNEE","Chỉ Admin đang phụ trách được trả lời");
    }
    private static void activeExists(Long existing) {
        if(existing!=null) throw new SupportException(HttpStatus.CONFLICT,"SUPPORT_ACTIVE_EXISTS","Bạn đã có cuộc hỗ trợ đang mở",Map.of("existingConversationId",str(existing)));
    }
    private static void nextVersion(Conversation c) {
        if(c.getStateVersion()>=SupportInput.MAX_SAFE_INTEGER) throw SupportException.conflict("SUPPORT_VERSION_LIMIT","Không thể tăng phiên bản cuộc hỗ trợ");
        c.setStateVersion(c.getStateVersion()+1);
    }
    private static SupportResponses.Message message(Message m,long viewer) {
        return m==null?null:new SupportResponses.Message(str(m.id()),str(m.seq()),m.content(),m.senderType(),m.senderDisplayName(),m.senderId()==viewer,m.createdAt());
    }
    private static SupportResponses.RequesterEvent publicEvent(Event e) {
        return e==null?null:new SupportResponses.RequesterEvent(str(e.id()),str(e.seq()),e.type(),e.actorType(),e.actorDisplayName(),e.fromStatus(),e.toStatus(),
            e.previousAssigneeDisplayName(),e.newAssigneeDisplayName(),e.reason(),e.resolutionSummary(),e.stateVersionAfter(),str(e.relatedMessageId()),e.createdAt());
    }
    private static SupportResponses.AdminEvent adminEvent(Event e) {
        return e==null?null:new SupportResponses.AdminEvent(str(e.id()),str(e.seq()),e.type(),e.actorType(),e.actorDisplayName(),e.fromStatus(),e.toStatus(),
            e.previousAssigneeDisplayName(),e.newAssigneeDisplayName(),e.reason(),e.resolutionSummary(),e.stateVersionAfter(),str(e.relatedMessageId()),e.createdAt(),str(e.actorId()),str(e.previousAssigneeId()),str(e.newAssigneeId()));
    }
    private static SupportResponses.PublicAssignee publicAssignee(Snapshot s) {
        return s.assignedAdminId()==null?null:new SupportResponses.PublicAssignee(s.assignedAdminDisplayName());
    }
    private static SupportResponses.AdminAssignee adminAssignee(Snapshot s) {
        return s.assignedAdminId()==null?null:new SupportResponses.AdminAssignee(str(s.assignedAdminId()),s.assignedAdminDisplayName(),Boolean.TRUE.equals(s.assignedAdminAvailable()));
    }
    private Snapshot snapshot(Conversation c) {
        Account assignee=c.getAssignedAdminId()==null?null:repository.account(c.getAssignedAdminId());
        return new Snapshot(c.getId(),c.getStatus(),c.getStateVersion(),c.getLastMessageSeq(),c.getLastEventSeq(),c.getAssignedAdminId(),
            assignee==null?"Nhân viên hỗ trợ":assignee.displayName(),assignee!=null&&assignee.assignee());
    }

    private record CommandOutcome(Receipt receipt,Message message,Event event,long viewer,boolean replayed) { }
    public SupportResponses.CommandResult<SupportResponses.RequesterSnapshot,SupportResponses.RequesterEvent> requesterCommand(Action action,String conversationId,Command command) {
        if(action!=Action.CREATE&&action!=Action.SEND&&action!=Action.REOPEN) throw SupportException.forbidden("SUPPORT_INVALID_ACTION","Thao tác không dành cho người yêu cầu");
        CommandOutcome result=command(Mode.REQUESTER,action,conversationId,command);
        Snapshot s=result.receipt().snapshot();
        return new SupportResponses.CommandResult<>(command.commandId(),result.replayed(),new SupportResponses.RequesterSnapshot(str(s.id()),s.status(),s.stateVersion(),str(s.lastMessageSeq()),str(s.lastEventSeq()),publicAssignee(s)),message(result.message(),result.viewer()),publicEvent(result.event()));
    }
    public SupportResponses.CommandResult<SupportResponses.AdminSnapshot,SupportResponses.AdminEvent> adminCommand(Action action,String conversationId,Command command) {
        CommandOutcome result=command(Mode.ADMIN,action,conversationId,command);
        Snapshot s=result.receipt().snapshot();
        return new SupportResponses.CommandResult<>(command.commandId(),result.replayed(),new SupportResponses.AdminSnapshot(str(s.id()),s.status(),s.stateVersion(),str(s.lastMessageSeq()),str(s.lastEventSeq()),adminAssignee(s)),message(result.message(),result.viewer()),adminEvent(result.event()));
    }
    private String fingerprint(Mode mode,Action action,Long target,Command body) {
        try {
            var fields=new TreeMap<>(json.convertValue(body,new TypeReference<Map<String,Object>>(){}));
            var document=new TreeMap<String,Object>();document.put("operation",mode.name()+"_"+action.name());document.put("target",target==null?null:str(target));document.put("body",fields);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(document)));
        } catch(JsonProcessingException|NoSuchAlgorithmException ex) { throw new IllegalStateException("Cannot fingerprint support command",ex); }
    }
    private CommandOutcome command(Mode mode,Action action,String conversationId,Command command) {
        Long target=conversationId==null?null:id(conversationId);
        String hash=fingerprint(mode,action,target,command);
        try {
            return write.execute(tx->{
                Account actor=policy.actor(mode,action);
                if(target!=null) scoped(target,actor,mode,false);
                repository.lockActor(actor.id());
                actor=policy.actor(mode,action);
                Receipt receipt=repository.receipt(actor.id(),command.commandId());
                if(receipt!=null) {
                    if(!receipt.requestHash().equals(hash)) throw SupportException.conflict("SUPPORT_COMMAND_REUSED","commandId đã dùng cho thao tác hoặc nội dung khác");
                    scoped(receipt.resultConversationId(),actor,mode,false);
                    return new CommandOutcome(receipt,receipt.resultMessageId()==null?null:repository.message(receipt.resultMessageId(),receipt.resultConversationId()),
                        receipt.resultEventId()==null?null:repository.event(receipt.resultEventId(),receipt.resultConversationId()),actor.id(),true);
                }
                Conversation c;
                Message savedMessage=null;Event savedEvent=null;Instant now;
                if(action==Action.CREATE) {
                    if(!(command instanceof SupportRequests.Create request)||target!=null) throw SupportException.badInput("Thao tác tạo không hợp lệ");
                    activeExists(repository.activeConversation(actor.id()));now=Instant.now();
                    c=new Conversation();c.setRequesterId(actor.id());c.setRequesterType(actor.role());c.setRequesterDisplayName(actor.displayName());
                    c.setSubject(request.subject());c.setCategory(request.category());c.setStatus(Status.OPEN);c.setCreatedAt(now);c.setUpdatedAt(now);
                    c.setLastActivityAt(now);c.setLastMessageAt(now);c.setQueueEnteredAt(now);
                    repository.insertConversation(c);
                    savedMessage=repository.insertMessage(c,actor,request.content(),now);
                    savedEvent=repository.insertEvent(c,actor,EventType.CREATED,null,null,null,null,null,savedMessage.id(),now);
                } else {
                    if(target==null) throw SupportException.badInput("Thiếu conversationId");
                    c=scoped(target,actor,mode,true);
                    actor=policy.actor(mode,action); // account/permission changes committed while waiting must be visible.
                    if(command.expectedStateVersion()==null) throw SupportException.badInput("Thiếu expectedStateVersion");
                    stateVersion(c,command.expectedStateVersion());now=Instant.now();
                    Status oldStatus=c.getStatus();
                    Account previous=c.getAssignedAdminId()==null?null:repository.account(c.getAssignedAdminId());
                    switch(action) {
                        case SEND -> {
                            if(!(command instanceof SupportRequests.Send request)) throw SupportException.badInput("Nội dung gửi không hợp lệ");
                            unresolved(c);
                            if(mode==Mode.ADMIN) {
                                if(c.getStatus()!=Status.IN_PROGRESS) throw SupportException.conflict("SUPPORT_NOT_IN_PROGRESS","Cần nhận xử lý trước khi trả lời");
                                assigned(c,actor);
                                Account requester=repository.account(c.getRequesterId());
                                if(requester==null||!requester.requester()) throw SupportException.conflict("SUPPORT_REQUESTER_UNAVAILABLE","Tài khoản người yêu cầu không còn đủ điều kiện nhận trả lời");
                            }
                            savedMessage=repository.insertMessage(c,actor,request.content(),now);
                        }
                        case REOPEN -> {
                            if(!(command instanceof SupportRequests.Reopen request)||mode!=Mode.REQUESTER) throw SupportException.badInput("Thao tác mở lại không hợp lệ");
                            if(c.getStatus()!=Status.RESOLVED) throw SupportException.conflict("SUPPORT_NOT_RESOLVED","Chỉ mở lại cuộc đã giải quyết");
                            activeExists(repository.activeConversation(actor.id()));nextVersion(c);
                            c.setStatus(Status.OPEN);c.setAssignedAdminId(null);c.setResolvedAt(null);c.setResolvedBy(null);c.setQueueEnteredAt(now);
                            savedMessage=repository.insertMessage(c,actor,request.content(),now);
                            savedEvent=repository.insertEvent(c,actor,EventType.REOPENED,oldStatus,previous,null,null,null,savedMessage.id(),now);
                        }
                        case CLAIM -> {
                            if(!(command instanceof SupportRequests.Claim)) throw SupportException.badInput("Thao tác nhận xử lý không hợp lệ");
                            if(c.getStatus()!=Status.OPEN) throw SupportException.conflict("SUPPORT_ALREADY_CLAIMED","Cuộc hỗ trợ không còn ở hàng chờ");
                            nextVersion(c);c.setStatus(Status.IN_PROGRESS);c.setAssignedAdminId(actor.id());
                            savedEvent=repository.insertEvent(c,actor,EventType.CLAIMED,oldStatus,previous,actor,null,null,null,now);
                        }
                        case RELEASE -> {
                            if(!(command instanceof SupportRequests.Release request)) throw SupportException.badInput("Thao tác trả hàng chờ không hợp lệ");
                            if(c.getStatus()!=Status.IN_PROGRESS) throw SupportException.conflict("SUPPORT_NOT_IN_PROGRESS","Cuộc hỗ trợ không đang xử lý");
                            if(!actor.has("support_manage")) assigned(c,actor);
                            nextVersion(c);c.setStatus(Status.OPEN);c.setAssignedAdminId(null);c.setQueueEnteredAt(now);
                            savedEvent=repository.insertEvent(c,actor,EventType.RELEASED,oldStatus,previous,null,request.reason(),null,null,now);
                        }
                        case ASSIGN -> {
                            if(!(command instanceof SupportRequests.Assign request)) throw SupportException.badInput("Thao tác phân công không hợp lệ");
                            unresolved(c);long assigneeId=SupportInput.number(request.assignedAdminId(),false,"assignedAdminId");
                            Account next=repository.account(assigneeId);
                            if(next==null||!next.assignee()) throw SupportException.conflict("SUPPORT_ASSIGNEE_UNAVAILABLE","Admin được giao chưa đủ điều kiện hoặc quyền hỗ trợ");
                            if(Objects.equals(c.getAssignedAdminId(),assigneeId)) throw SupportException.conflict("SUPPORT_NO_STATE_CHANGE","Admin này đã phụ trách cuộc hỗ trợ");
                            nextVersion(c);c.setStatus(Status.IN_PROGRESS);c.setAssignedAdminId(assigneeId);
                            savedEvent=repository.insertEvent(c,actor,EventType.ASSIGNED,oldStatus,previous,next,request.reason(),null,null,now);
                        }
                        case RESOLVE -> {
                            if(!(command instanceof SupportRequests.Resolve request)) throw SupportException.badInput("Thao tác giải quyết không hợp lệ");
                            unresolved(c);
                            if(!actor.has("support_manage")) {
                                if(c.getStatus()!=Status.IN_PROGRESS) throw SupportException.forbidden("SUPPORT_MANAGER_REQUIRED","Chỉ quản lý được kết thúc cuộc còn chờ");
                                assigned(c,actor);
                            }
                            if(c.getLastMessageSeq()!=SupportInput.number(request.expectedLastMessageSeq(),true,"expectedLastMessageSeq"))
                                throw new SupportException(HttpStatus.CONFLICT,"SUPPORT_NEW_MESSAGES","Có tin nhắn mới, hãy đọc lại trước khi kết thúc",Map.of("currentLastMessageSeq",str(c.getLastMessageSeq())));
                            nextVersion(c);c.setStatus(Status.RESOLVED);c.setResolvedAt(now);c.setResolvedBy(actor.id());
                            savedEvent=repository.insertEvent(c,actor,EventType.RESOLVED,oldStatus,previous,previous,null,request.resolutionSummary(),null,now);
                        }
                        default -> throw SupportException.badInput("Thao tác hỗ trợ không hợp lệ");
                    }
                }
                repository.updateConversation(c);
                receipt=new Receipt(actor.id(),command.commandId(),mode.name()+"_"+action.name(),target,hash,c.getId(),savedMessage==null?null:savedMessage.id(),savedEvent==null?null:savedEvent.id(),snapshot(c));
                repository.insertReceipt(receipt,now);
                return new CommandOutcome(receipt,savedMessage,savedEvent,actor.id(),false);
            });
        } catch(CannotAcquireLockException|QueryTimeoutException ex) {
            throw new SupportException(HttpStatus.SERVICE_UNAVAILABLE,"SUPPORT_BUSY","Hệ thống đang xử lý yêu cầu khác, hãy thử lại với cùng commandId",Map.of());
        } catch(DataIntegrityViolationException ex) {
            // Do not continue querying in a PostgreSQL transaction already marked failed.
            Throwable cause=ex.getMostSpecificCause();
            if(cause.getMessage()!=null&&cause.getMessage().contains("uq_support_one_unresolved_requester"))
                throw SupportException.conflict("SUPPORT_ACTIVE_EXISTS","Đã có cuộc hỗ trợ đang mở, hãy tải lại danh sách");
            throw SupportException.conflict("SUPPORT_STORAGE_CONFLICT","Dữ liệu thay đổi đồng thời, hãy tải lại trước khi thử tiếp");
        }
    }

    private record Projection(Map<Long,Account> accounts,Map<Long,ReadState> readStates,Long activeConversation) { }
    private Projection projection(List<Conversation> conversations,Account actor,Mode mode) {
        var ids=new HashSet<Long>();
        for(Conversation c:conversations) { ids.add(c.getRequesterId());if(c.getAssignedAdminId()!=null) ids.add(c.getAssignedAdminId()); }
        return new Projection(repository.accounts(ids),repository.readStates(conversations.stream().map(Conversation::getId).toList(),actor.id(),mode),mode==Mode.REQUESTER?repository.activeConversation(actor.id()):null);
    }
    private SupportResponses.Capabilities capabilities(Conversation c,Account actor,Mode mode,Projection projection) {
        if(mode==Mode.REQUESTER) return new SupportResponses.Capabilities(c.getStatus()!=Status.RESOLVED,false,false,false,false,c.getStatus()==Status.RESOLVED&&projection.activeConversation()==null);
        boolean assigned=Objects.equals(c.getAssignedAdminId(),actor.id()),reply=actor.has("support_reply"),manage=actor.has("support_manage");
        boolean progress=c.getStatus()==Status.IN_PROGRESS,active=c.getStatus()!=Status.RESOLVED;
        Account requester=projection.accounts().get(c.getRequesterId());
        return new SupportResponses.Capabilities(progress&&assigned&&reply&&requester!=null&&requester.requester(),c.getStatus()==Status.OPEN&&reply,
            progress&&(manage||assigned&&reply),active&&manage,active&&(manage||progress&&assigned&&reply),false);
    }
    private static SupportResponses.ReadState readState(Conversation c,Projection p) {
        ReadState state=p.readStates().getOrDefault(c.getId(),new ReadState(0,0));
        return new SupportResponses.ReadState(str(state.lastReadMessageSeq()),state.unreadCount());
    }
    private static SupportResponses.PublicAssignee publicAssignee(Conversation c,Projection p) {
        if(c.getAssignedAdminId()==null) return null;Account a=p.accounts().get(c.getAssignedAdminId());
        return new SupportResponses.PublicAssignee(a==null?"Nhân viên hỗ trợ":a.displayName());
    }
    private static SupportResponses.AdminAssignee adminAssignee(Conversation c,Projection p) {
        if(c.getAssignedAdminId()==null) return null;Account a=p.accounts().get(c.getAssignedAdminId());
        return new SupportResponses.AdminAssignee(str(c.getAssignedAdminId()),a==null?"Nhân viên hỗ trợ":a.displayName(),a!=null&&a.assignee());
    }
    private SupportResponses.RequesterConversation publicConversation(Conversation c,Account actor,Projection p) {
        return new SupportResponses.RequesterConversation(str(c.getId()),c.getSubject(),c.getCategory(),c.getStatus(),c.getStateVersion(),str(c.getLastMessageSeq()),str(c.getLastEventSeq()),c.getCreatedAt(),c.getLastMessageAt(),c.getLastActivityAt(),c.getQueueEnteredAt(),c.getResolvedAt(),readState(c,p),capabilities(c,actor,Mode.REQUESTER,p),publicAssignee(c,p));
    }
    private SupportResponses.AdminConversation adminConversation(Conversation c,Account actor,Projection p) {
        Account requester=p.accounts().get(c.getRequesterId());Account assignee=c.getAssignedAdminId()==null?null:p.accounts().get(c.getAssignedAdminId());
        var identity=new SupportResponses.RequesterIdentity(str(c.getRequesterId()),requester==null||requester.deleted()?c.getRequesterDisplayName():requester.displayName(),c.getRequesterType(),requester!=null&&requester.requester());
        return new SupportResponses.AdminConversation(str(c.getId()),c.getSubject(),c.getCategory(),c.getStatus(),c.getStateVersion(),str(c.getLastMessageSeq()),str(c.getLastEventSeq()),c.getCreatedAt(),c.getLastMessageAt(),c.getLastActivityAt(),c.getQueueEnteredAt(),c.getResolvedAt(),readState(c,p),capabilities(c,actor,Mode.ADMIN,p),adminAssignee(c,p),identity,c.getStatus()==Status.IN_PROGRESS&&(assignee==null||!assignee.assignee()));
    }
    private static <T> PageResponse<T> page(List<T> items,int page,int size,long total) {
        return PageResponse.from(new PageImpl<>(items,PageRequest.of(page,size),total));
    }
    public PageResponse<SupportResponses.RequesterConversation> requesterList(StatusGroup statusGroup,Category category,Instant activityFrom,Instant activityTo,int page,int size) {
        SupportInput.page(page,size);
        org.backend.common.dto.BaseFilter.validateRange(activityFrom,activityTo,"activityFrom/activityTo");
        return reading(v->{Account actor=policy.actor(Mode.REQUESTER,null);var rows=repository.list(Mode.REQUESTER,actor.id(),View.ALL,statusGroup,null,category,null,activityFrom,activityTo,page,size);
            Projection p=projection(rows.items(),actor,Mode.REQUESTER);return page(rows.items().stream().map(c->publicConversation(c,actor,p)).toList(),page,size,rows.total());});
    }
    public PageResponse<SupportResponses.RequesterConversation> requesterList(StatusGroup statusGroup,Category category,int page,int size) {
        return requesterList(statusGroup,category,null,null,page,size);
    }
    public PageResponse<SupportResponses.AdminConversation> adminList(View view,UserRole type,Category category,String keyword,Instant activityFrom,Instant activityTo,int page,int size) {
        SupportInput.page(page,size);String search=keyword(keyword);
        org.backend.common.dto.BaseFilter.validateRange(activityFrom,activityTo,"activityFrom/activityTo");
        if(type==UserRole.ADMIN) throw SupportException.badInput("requesterType chỉ nhận EMPLOYER hoặc JOB_SEEKER");
        return reading(v->{Account actor=policy.actor(Mode.ADMIN,null);var rows=repository.list(Mode.ADMIN,actor.id(),view,StatusGroup.ALL,type,category,search,activityFrom,activityTo,page,size);
            Projection p=projection(rows.items(),actor,Mode.ADMIN);return page(rows.items().stream().map(c->adminConversation(c,actor,p)).toList(),page,size,rows.total());});
    }
    public PageResponse<SupportResponses.AdminConversation> adminList(View view,UserRole type,Category category,String keyword,int page,int size) {
        return adminList(view,type,category,keyword,null,null,page,size);
    }
    public SupportResponses.RequesterConversation requesterDetail(String conversationId) {
        long id=id(conversationId);
        return reading(v->{Account a=policy.actor(Mode.REQUESTER,null);Conversation c=scoped(id,a,Mode.REQUESTER,false);return publicConversation(c,a,projection(List.of(c),a,Mode.REQUESTER));});
    }
    public SupportResponses.AdminConversation adminDetail(String conversationId) {
        long id=id(conversationId);
        return reading(v->{Account a=policy.actor(Mode.ADMIN,null);Conversation c=scoped(id,a,Mode.ADMIN,false);return adminConversation(c,a,projection(List.of(c),a,Mode.ADMIN));});
    }
    private static <T> SupportResponses.CursorPage<T> cursor(List<T> items,List<Long> sequences,long max,String before,String after) {
        if(items.isEmpty()) return new SupportResponses.CursorPage<>(items,null,null,max>0&&after!=null,max>0&&before!=null);
        long first=sequences.getFirst(),last=sequences.getLast();return new SupportResponses.CursorPage<>(items,str(first),str(last),first>1,last<max);
    }
    public SupportResponses.CursorPage<SupportResponses.Message> messages(Mode mode,String conversationId,String before,String after,int limit) {
        long id=id(conversationId);SupportInput.cursor(before,after,limit);
        return reading(v->{Account a=policy.actor(mode,null);Conversation c=scoped(id,a,mode,false);List<Message> rows=repository.messages(id,before,after,limit);
            return cursor(rows.stream().map(m->message(m,a.id())).toList(),rows.stream().map(Message::seq).toList(),c.getLastMessageSeq(),before,after);});
    }
    public SupportResponses.CursorPage<SupportResponses.RequesterEvent> requesterEvents(String conversationId,String before,String after,int limit) {
        long id=id(conversationId);SupportInput.cursor(before,after,limit);
        return reading(v->{Account a=policy.actor(Mode.REQUESTER,null);Conversation c=scoped(id,a,Mode.REQUESTER,false);List<Event> rows=repository.events(id,before,after,limit);
            return cursor(rows.stream().map(SupportService::publicEvent).toList(),rows.stream().map(Event::seq).toList(),c.getLastEventSeq(),before,after);});
    }
    public SupportResponses.CursorPage<SupportResponses.AdminEvent> adminEvents(String conversationId,String before,String after,int limit) {
        long id=id(conversationId);SupportInput.cursor(before,after,limit);
        return reading(v->{Account a=policy.actor(Mode.ADMIN,null);Conversation c=scoped(id,a,Mode.ADMIN,false);List<Event> rows=repository.events(id,before,after,limit);
            return cursor(rows.stream().map(SupportService::adminEvent).toList(),rows.stream().map(Event::seq).toList(),c.getLastEventSeq(),before,after);});
    }
    public SupportResponses.ReadState markRead(Mode mode,String conversationId,SupportRequests.ReadState request) {
        long id=id(conversationId),seq=SupportInput.number(request.lastReadMessageSeq(),true,"lastReadMessageSeq");
        return write.execute(tx->{Account a=policy.actor(mode,null);Conversation c=scoped(id,a,mode,false);
            if(seq>c.getLastMessageSeq()||(seq>0&&!repository.messageSeqExists(id,seq))) throw SupportException.badInput("Mốc đã đọc không thuộc lịch sử của cuộc hỗ trợ");
            repository.advanceRead(id,a.id(),seq,Instant.now());ReadState state=repository.readStates(List.of(id),a.id(),mode).get(id);
            return new SupportResponses.ReadState(str(state.lastReadMessageSeq()),state.unreadCount());});
    }
    public PageResponse<SupportResponses.AssigneeOption> assignees(String keyword,int page,int size) {
        SupportInput.page(page,size);String search=keyword(keyword);
        return reading(v->{Account a=policy.actor(Mode.ADMIN,null);policy.requireManager(a);var rows=repository.assignees(search,page,size);
            return page(rows.items().stream().map(x->new SupportResponses.AssigneeOption(str(x.id()),x.displayName())).toList(),page,size,rows.total());});
    }
    public SupportResponses.RequesterSummary requesterSummary() {
        return reading(v->{Account a=policy.actor(Mode.REQUESTER,null);long[] counts=repository.unreadTotals(Mode.REQUESTER,a.id());
            return new SupportResponses.RequesterSummary(str(repository.activeConversation(a.id())),counts[0],counts[1]);});
    }
    public SupportResponses.AdminSummary adminSummary() {
        return reading(v->{Account a=policy.actor(Mode.ADMIN,null);long[] counts=repository.inboxCounts(a.id()),unread=repository.unreadTotals(Mode.ADMIN,a.id());
            return new SupportResponses.AdminSummary(counts[0],counts[1],counts[2],counts[3],unread[0],unread[1]);});
    }
}
