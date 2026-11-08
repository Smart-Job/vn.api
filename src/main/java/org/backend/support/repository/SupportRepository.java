package org.backend.support.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.support.config.SupportEnabled;
import org.backend.support.model.SupportModels.*;
import org.backend.support.model.SupportTypes.*;
import org.backend.user.enums.UserRole;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import java.sql.*;
import java.time.Instant;
import java.util.*;

/** All writes are limited to support_* tables. Shared users/permissions are read-only projections. */
@Repository
@SupportEnabled
public class SupportRepository {
    public static final int LOCK_NAMESPACE = 0x53555050; // "SUPP"; two-int lock space, separate from Admin's bigint mutex.
    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper json;
    public SupportRepository(NamedParameterJdbcTemplate jdbc, ObjectMapper json) { this.jdbc=jdbc; this.json=json; }

    private static MapSqlParameterSource p(Object... pairs) {
        var result=new MapSqlParameterSource();
        for(int i=0;i<pairs.length;i+=2) result.addValue((String)pairs[i], pairs[i+1] instanceof Instant t ? Timestamp.from(t) : pairs[i+1]);
        return result;
    }
    private static Instant time(ResultSet r,String name) throws SQLException { Timestamp t=r.getTimestamp(name); return t==null?null:t.toInstant(); }
    private static Long nullableLong(ResultSet r,String name) throws SQLException { return r.getObject(name,Long.class); }
    private static String status(Status s) { return s==null?null:s.name(); }
    private static <T> T first(List<T> rows) { return rows.isEmpty()?null:rows.getFirst(); }

    public void lockActor(long actorId) {
        jdbc.query("SELECT set_config('lock_timeout','5s',true)",p(),(RowCallbackHandler)r -> {});
        jdbc.query("SELECT pg_advisory_xact_lock(:namespace,hashtext(CAST(:actor AS text)))",p("namespace",LOCK_NAMESPACE,"actor",actorId),(RowCallbackHandler)r -> {});
    }

    private static final String ACCOUNT_SELECT="""
        SELECT u.id, COALESCE(NULLIF(btrim(u.full_name),''),'Người dùng') AS display_name,
               u.role,u.active,u.email_verified,u.is_deleted,
               COALESCE(array_agg(DISTINCT p.name) FILTER (WHERE p.name IS NOT NULL),ARRAY[]::varchar[]) AS permission_names
        FROM users u
        LEFT JOIN users_roles ur ON ur.user_id=u.id
        LEFT JOIN roles r ON r.id=ur.role_id AND r.is_deleted=false
        LEFT JOIN roles_permissions rp ON rp.role_id=r.id
        LEFT JOIN permissions p ON p.id=rp.permission_id AND p.is_deleted=false
        """;
    private static final RowMapper<Account> ACCOUNT=(r,n)->new Account(r.getLong("id"),r.getString("display_name"),UserRole.valueOf(r.getString("role")),
        r.getBoolean("active"),r.getBoolean("email_verified"),r.getBoolean("is_deleted"),Set.copyOf(Arrays.asList((String[])r.getArray("permission_names").getArray())));
    public Map<Long,Account> accounts(Collection<Long> ids) {
        if(ids.isEmpty()) return Map.of();
        var result=new HashMap<Long,Account>();
        jdbc.query(ACCOUNT_SELECT+" WHERE u.id IN (:ids) GROUP BY u.id",p("ids",ids),ACCOUNT).forEach(a->result.put(a.id(),a));
        return result;
    }
    public Account account(long id) { return accounts(Set.of(id)).get(id); }

    private static final RowMapper<Conversation> CONVERSATION=(r,n)->{
        var c=new Conversation(); c.setId(r.getLong("id"));c.setRequesterId(r.getLong("requester_id"));
        c.setRequesterType(UserRole.valueOf(r.getString("requester_type")));c.setRequesterDisplayName(r.getString("requester_display_name"));
        c.setSubject(r.getString("subject"));c.setCategory(Category.valueOf(r.getString("category")));c.setStatus(Status.valueOf(r.getString("status")));
        c.setAssignedAdminId(nullableLong(r,"assigned_admin_id"));c.setStateVersion(r.getLong("state_version"));
        c.setLastMessageSeq(r.getLong("last_message_seq"));c.setLastEventSeq(r.getLong("last_event_seq"));
        c.setLastMessageAt(time(r,"last_message_at"));c.setLastActivityAt(time(r,"last_activity_at"));c.setQueueEnteredAt(time(r,"queue_entered_at"));
        c.setResolvedAt(time(r,"resolved_at"));c.setResolvedBy(nullableLong(r,"resolved_by"));c.setCreatedAt(time(r,"created_at"));c.setUpdatedAt(time(r,"updated_at"));return c;
    };
    public Conversation conversation(long id,Long owner,boolean lock) {
        return first(jdbc.query("SELECT c.* FROM support_conversations c WHERE c.id=:id"+(owner==null?"":" AND c.requester_id=:owner")+(lock?" FOR UPDATE":""),p("id",id,"owner",owner),CONVERSATION));
    }
    public Long activeConversation(long requester) {
        return first(jdbc.query("SELECT id FROM support_conversations WHERE requester_id=:owner AND status IN ('OPEN','IN_PROGRESS')",p("owner",requester),(r,n)->r.getLong(1)));
    }
    public void insertConversation(Conversation c) {
        Long id=jdbc.queryForObject("""
            INSERT INTO support_conversations(requester_id,requester_type,requester_display_name,subject,category,status,
                last_message_at,last_activity_at,queue_entered_at,created_at,updated_at)
            VALUES(:owner,:type,:name,:subject,:category,'OPEN',:now,:now,:now,:now,:now) RETURNING id
            """,p("owner",c.getRequesterId(),"type",c.getRequesterType().name(),"name",c.getRequesterDisplayName(),"subject",c.getSubject(),"category",c.getCategory().name(),"now",c.getCreatedAt()),Long.class);
        c.setId(Objects.requireNonNull(id));
    }
    public void updateConversation(Conversation c) {
        jdbc.update("""
            UPDATE support_conversations SET status=:status,assigned_admin_id=:assignee,state_version=:version,
                last_message_seq=:messageSeq,last_event_seq=:eventSeq,last_message_at=:messageAt,last_activity_at=:activityAt,
                queue_entered_at=:queueAt,resolved_at=:resolvedAt,resolved_by=:resolvedBy,updated_at=:updatedAt WHERE id=:id
            """,p("status",c.getStatus().name(),"assignee",c.getAssignedAdminId(),"version",c.getStateVersion(),"messageSeq",c.getLastMessageSeq(),
                "eventSeq",c.getLastEventSeq(),"messageAt",c.getLastMessageAt(),"activityAt",c.getLastActivityAt(),"queueAt",c.getQueueEnteredAt(),
                "resolvedAt",c.getResolvedAt(),"resolvedBy",c.getResolvedBy(),"updatedAt",c.getUpdatedAt(),"id",c.getId()));
    }

    private static final RowMapper<Message> MESSAGE=(r,n)->new Message(r.getLong("id"),r.getLong("conversation_id"),r.getLong("seq"),r.getLong("sender_id"),
        UserRole.valueOf(r.getString("sender_type")),r.getString("sender_display_name"),r.getString("content"),time(r,"created_at"));
    public Message insertMessage(Conversation c,Account actor,String content,Instant now) {
        long seq=Math.incrementExact(c.getLastMessageSeq());
        Message m=jdbc.queryForObject("""
            INSERT INTO support_messages(conversation_id,seq,sender_id,sender_type,sender_display_name,content,created_at)
            VALUES(:conversation,:seq,:actor,:type,:name,:content,:now) RETURNING *
            """,p("conversation",c.getId(),"seq",seq,"actor",actor.id(),"type",actor.role().name(),"name",actor.displayName(),"content",content,"now",now),MESSAGE);
        c.setLastMessageSeq(seq);c.setLastMessageAt(now);c.setLastActivityAt(now);c.setUpdatedAt(now);return m;
    }
    public Message message(long id,long conversation) { return first(jdbc.query("SELECT * FROM support_messages WHERE id=:id AND conversation_id=:conversation",p("id",id,"conversation",conversation),MESSAGE)); }
    public boolean messageSeqExists(long conversation,long seq) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM support_messages WHERE conversation_id=:conversation AND seq=:seq)",p("conversation",conversation,"seq",seq),Boolean.class));
    }

    private static final RowMapper<Event> EVENT=(r,n)->new Event(r.getLong("id"),r.getLong("conversation_id"),r.getLong("seq"),EventType.valueOf(r.getString("type")),
        r.getLong("actor_id"),UserRole.valueOf(r.getString("actor_type")),r.getString("actor_display_name"),r.getString("from_status")==null?null:Status.valueOf(r.getString("from_status")),
        Status.valueOf(r.getString("to_status")),nullableLong(r,"previous_assignee_id"),nullableLong(r,"new_assignee_id"),r.getString("previous_assignee_display_name"),
        r.getString("new_assignee_display_name"),r.getString("reason"),r.getString("resolution_summary"),r.getLong("state_version_after"),nullableLong(r,"related_message_id"),time(r,"created_at"));
    public Event insertEvent(Conversation c,Account actor,EventType type,Status previousStatus,Account previousAssignee,Account newAssignee,String reason,String summary,Long messageId,Instant now) {
        long seq=Math.incrementExact(c.getLastEventSeq());
        Event event=jdbc.queryForObject("""
            INSERT INTO support_events(conversation_id,seq,type,actor_id,actor_type,actor_display_name,from_status,to_status,
                previous_assignee_id,new_assignee_id,previous_assignee_display_name,new_assignee_display_name,
                reason,resolution_summary,state_version_after,related_message_id,created_at)
            VALUES(:conversation,:seq,:type,:actor,:actorType,:actorName,:fromStatus,:toStatus,:oldId,:newId,:oldName,:newName,:reason,:summary,:version,:message,:now) RETURNING *
            """,p("conversation",c.getId(),"seq",seq,"type",type.name(),"actor",actor.id(),"actorType",actor.role().name(),"actorName",actor.displayName(),
                "fromStatus",status(previousStatus),"toStatus",c.getStatus().name(),"oldId",previousAssignee==null?null:previousAssignee.id(),
                "newId",newAssignee==null?null:newAssignee.id(),"oldName",previousAssignee==null?null:previousAssignee.displayName(),"newName",newAssignee==null?null:newAssignee.displayName(),
                "reason",reason,"summary",summary,"version",c.getStateVersion(),"message",messageId,"now",now),EVENT);
        c.setLastEventSeq(seq);c.setLastActivityAt(now);c.setUpdatedAt(now);return event;
    }
    public Event event(long id,long conversation) { return first(jdbc.query("SELECT * FROM support_events WHERE id=:id AND conversation_id=:conversation",p("id",id,"conversation",conversation),EVENT)); }

    public Receipt receipt(long actor,UUID command) {
        return first(jdbc.query("SELECT * FROM support_command_receipts WHERE actor_id=:actor AND command_id=:command",p("actor",actor,"command",command),
            (r,n)->new Receipt(actor,command,r.getString("operation"),nullableLong(r,"target_conversation_id"),r.getString("request_hash"),r.getLong("result_conversation_id"),
                nullableLong(r,"result_message_id"),nullableLong(r,"result_event_id"),snapshot(r.getString("result_snapshot")))));
    }
    private Snapshot snapshot(String value) {
        try { return json.readValue(value,Snapshot.class); } catch(JsonProcessingException e) { throw new IllegalStateException("Invalid stored support receipt",e); }
    }
    public void insertReceipt(Receipt receipt,Instant now) {
        final String snapshot;
        try { snapshot=json.writeValueAsString(receipt.snapshot()); } catch(JsonProcessingException e) { throw new IllegalStateException("Cannot encode support snapshot",e); }
        jdbc.update("""
            INSERT INTO support_command_receipts(actor_id,command_id,operation,target_conversation_id,request_hash,
                result_conversation_id,result_message_id,result_event_id,result_snapshot,created_at)
            VALUES(:actor,:command,:operation,:target,:hash,:conversation,:message,:event,CAST(:snapshot AS jsonb),:now)
            """,p("actor",receipt.actorId(),"command",receipt.commandId(),"operation",receipt.operation(),"target",receipt.targetConversationId(),"hash",receipt.requestHash(),
                "conversation",receipt.resultConversationId(),"message",receipt.resultMessageId(),"event",receipt.resultEventId(),"snapshot",snapshot,"now",now));
    }

    private static final String ELIGIBLE_ADMIN="""
        au.role='ADMIN' AND au.active=true AND au.email_verified=true AND au.is_deleted=false
        AND (SELECT count(DISTINCT ap.name) FROM users_roles aur
            JOIN roles ar ON ar.id=aur.role_id AND ar.is_deleted=false
            JOIN roles_permissions arp ON arp.role_id=ar.id
            JOIN permissions ap ON ap.id=arp.permission_id AND ap.is_deleted=false
            WHERE aur.user_id=au.id AND ap.name IN ('support_read','support_reply'))=2
        """;
    private static final String ASSIGNEE_ELIGIBLE="EXISTS(SELECT 1 FROM users au WHERE au.id=c.assigned_admin_id AND "+ELIGIBLE_ADMIN+")";
    private static final String REASSIGNMENT="(c.status='IN_PROGRESS' AND NOT "+ASSIGNEE_ELIGIBLE+")";
    private record Filter(String clause,MapSqlParameterSource params,String sort) { }
    private Filter filter(Mode mode,long actor,View view,StatusGroup statusGroup,UserRole type,Category category,String keyword,Instant activityFrom,Instant activityTo,int page,int size) {
        var params=p("actor",actor,"limit",size,"offset",Math.multiplyExact((long)page,size));
        var where=new StringBuilder(" WHERE true");
        String sort="c.last_activity_at DESC,c.id DESC";
        if(mode==Mode.REQUESTER) {
            where.append(" AND c.requester_id=:actor");
            if(statusGroup==StatusGroup.ACTIVE) where.append(" AND c.status IN ('OPEN','IN_PROGRESS')");
            if(statusGroup==StatusGroup.RESOLVED) where.append(" AND c.status='RESOLVED'");
        } else {
            switch(view) {
                case OPEN -> { where.append(" AND c.status='OPEN'");sort="c.queue_entered_at ASC,c.id ASC"; }
                case MINE -> where.append(" AND c.status='IN_PROGRESS' AND c.assigned_admin_id=:actor");
                case NEEDS_REASSIGNMENT -> where.append(" AND ").append(REASSIGNMENT);
                case RESOLVED -> where.append(" AND c.status='RESOLVED'");
                default -> { }
            }
            if(type!=null) { where.append(" AND c.requester_type=:requesterType");params.addValue("requesterType",type.name()); }
            if(keyword!=null) {
                where.append(" AND (c.subject ILIKE :keyword ESCAPE '!' OR COALESCE(NULLIF(btrim(CASE WHEN u.is_deleted=false THEN u.full_name END),''),c.requester_display_name) ILIKE :keyword ESCAPE '!')");
                params.addValue("keyword",like(keyword));
            }
        }
        if(category!=null) { where.append(" AND c.category=:category");params.addValue("category",category.name()); }
        if(activityFrom!=null) { where.append(" AND c.last_activity_at>=:activityFrom");params.addValue("activityFrom",activityFrom); }
        if(activityTo!=null) { where.append(" AND c.last_activity_at<:activityTo");params.addValue("activityTo",activityTo); }
        return new Filter(where.toString(),params,sort);
    }
    private static String like(String keyword) { return "%"+keyword.replace("!","!!").replace("%","!%").replace("_","!_")+"%"; }
    public record ConversationPage(List<Conversation> items,long total) { }
    public ConversationPage list(Mode mode,long actor,View view,StatusGroup statusGroup,UserRole type,Category category,String keyword,Instant activityFrom,Instant activityTo,int page,int size) {
        Filter f=filter(mode,actor,view,statusGroup,type,category,keyword,activityFrom,activityTo,page,size);
        String from=" FROM support_conversations c LEFT JOIN users u ON u.id=c.requester_id";
        Long total=jdbc.queryForObject("SELECT count(*)"+from+f.clause(),f.params(),Long.class);
        List<Conversation> items=jdbc.query("SELECT c.*"+from+f.clause()+" ORDER BY "+f.sort()+" LIMIT :limit OFFSET :offset",f.params(),CONVERSATION);
        return new ConversationPage(items,Objects.requireNonNull(total));
    }
    public ConversationPage list(Mode mode,long actor,View view,StatusGroup statusGroup,UserRole type,Category category,String keyword,int page,int size) {
        return list(mode,actor,view,statusGroup,type,category,keyword,null,null,page,size);
    }

    public Map<Long,ReadState> readStates(Collection<Long> ids,long reader,Mode mode) {
        if(ids.isEmpty()) return Map.of();
        String opposite=mode==Mode.ADMIN?"m.sender_id=c.requester_id AND m.sender_type IN ('EMPLOYER','JOB_SEEKER')":"m.sender_type='ADMIN'";
        String unreadFilter=mode==Mode.ADMIN
            ?"count(m.id) FILTER (WHERE (c.status='OPEN' AND c.assigned_admin_id IS NULL) OR (c.status='IN_PROGRESS' AND c.assigned_admin_id=:reader))"
            :"count(m.id)";
        var result=new HashMap<Long,ReadState>();
        String sql="SELECT c.id,COALESCE(rs.last_read_message_seq,0) AS read_seq,"+unreadFilter+" AS unread "
            +"FROM support_conversations c LEFT JOIN support_read_states rs ON rs.conversation_id=c.id AND rs.reader_id=:reader "
            +"LEFT JOIN support_messages m ON m.conversation_id=c.id AND m.seq>COALESCE(rs.last_read_message_seq,0) AND "
            +opposite+" WHERE c.id IN (:ids) GROUP BY c.id,rs.last_read_message_seq";
        jdbc.query(sql,p("ids",ids,"reader",reader),(RowCallbackHandler)r->result.put(r.getLong("id"),new ReadState(r.getLong("read_seq"),r.getLong("unread"))));
        return result;
    }
    public void advanceRead(long conversation,long reader,long seq,Instant now) {
        jdbc.update("""
            INSERT INTO support_read_states(conversation_id,reader_id,last_read_message_seq,updated_at) VALUES(:conversation,:reader,:seq,:now)
            ON CONFLICT(conversation_id,reader_id) DO UPDATE SET
                last_read_message_seq=GREATEST(support_read_states.last_read_message_seq,EXCLUDED.last_read_message_seq),
                updated_at=CASE WHEN EXCLUDED.last_read_message_seq>support_read_states.last_read_message_seq
                    THEN EXCLUDED.updated_at ELSE support_read_states.updated_at END
            """,p("conversation",conversation,"reader",reader,"seq",seq,"now",now));
    }
    private static String cursorSql(String before,String after) {
        return before!=null?" AND seq<:cursor":after!=null?" AND seq>:cursor":"";
    }
    public List<Message> messages(long conversation,String before,String after,int limit) {
        String sort=after!=null?"ASC":"DESC";
        List<Message> items=jdbc.query("SELECT * FROM support_messages WHERE conversation_id=:conversation"+cursorSql(before,after)+" ORDER BY seq "+sort+" LIMIT :limit",
            p("conversation",conversation,"cursor",before!=null?Long.parseLong(before):after!=null?Long.parseLong(after):0L,"limit",limit),MESSAGE);
        if(after==null) Collections.reverse(items);return items;
    }
    public List<Event> events(long conversation,String before,String after,int limit) {
        String sort=after!=null?"ASC":"DESC";
        List<Event> items=jdbc.query("SELECT * FROM support_events WHERE conversation_id=:conversation"+cursorSql(before,after)+" ORDER BY seq "+sort+" LIMIT :limit",
            p("conversation",conversation,"cursor",before!=null?Long.parseLong(before):after!=null?Long.parseLong(after):0L,"limit",limit),EVENT);
        if(after==null) Collections.reverse(items);return items;
    }
    public record AssigneePage(List<Account> items,long total) { }
    public AssigneePage assignees(String keyword,int page,int size) {
        var params=p("limit",size,"offset",Math.multiplyExact((long)page,size));
        String where=" WHERE "+ELIGIBLE_ADMIN+(keyword==null?"":" AND au.full_name ILIKE :keyword ESCAPE '!'");
        if(keyword!=null) params.addValue("keyword",like(keyword));
        Long total=jdbc.queryForObject("SELECT count(*) FROM users au"+where,params,Long.class);
        List<Long> ids=jdbc.query("SELECT au.id FROM users au"+where+" ORDER BY COALESCE(NULLIF(btrim(au.full_name),''),'Người dùng') ASC,au.id ASC LIMIT :limit OFFSET :offset",params,(r,n)->r.getLong(1));
        Map<Long,Account> accounts=accounts(ids);
        return new AssigneePage(ids.stream().map(accounts::get).toList(),Objects.requireNonNull(total));
    }
    public long[] unreadTotals(Mode mode,long reader) {
        String owner=mode==Mode.REQUESTER?" AND c.requester_id=:reader":"";
        String opposite=mode==Mode.ADMIN?" AND m.sender_id=c.requester_id AND m.sender_type IN ('EMPLOYER','JOB_SEEKER')":" AND m.sender_type='ADMIN'";
        String adminQueueScope=mode==Mode.ADMIN
            ?" AND ((c.status='OPEN' AND c.assigned_admin_id IS NULL) OR (c.status='IN_PROGRESS' AND c.assigned_admin_id=:reader))":"";
        return jdbc.queryForObject("""
            SELECT count(DISTINCT c.id) AS conversations,count(m.id) AS messages FROM support_conversations c
            LEFT JOIN support_read_states rs ON rs.conversation_id=c.id AND rs.reader_id=:reader
            JOIN support_messages m ON m.conversation_id=c.id AND m.seq>COALESCE(rs.last_read_message_seq,0)
            """+opposite+" WHERE true"+owner+adminQueueScope,p("reader",reader),(r,n)->new long[]{r.getLong("conversations"),r.getLong("messages")});
    }
    public long[] inboxCounts(long actor) {
        return jdbc.queryForObject("SELECT count(*) FILTER(WHERE c.status='OPEN'),count(*) FILTER(WHERE c.status='IN_PROGRESS' AND c.assigned_admin_id=:actor),count(*) FILTER(WHERE "+REASSIGNMENT+"),count(*) FILTER(WHERE c.status='RESOLVED') FROM support_conversations c",
            p("actor",actor),(r,n)->new long[]{r.getLong(1),r.getLong(2),r.getLong(3),r.getLong(4)});
    }
}
