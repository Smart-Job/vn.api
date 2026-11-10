package org.backend.chat;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.backend.chat.ChatModels.*;
import org.backend.common.exception.ResourceNotFoundException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.backend.user.enums.UserRole;

@Repository
@RequiredArgsConstructor
public class ChatRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public Participants eligibleApplication(long applicationId) {
        return jdbc.query("""
                SELECT p.employer_id,a.candidate_id,p.company_id,a.id
                FROM applications a JOIN employer_posts p ON p.id=a.post_id
                JOIN companies c ON c.id=p.company_id AND c.owner_user_id=p.employer_id
                JOIN users e ON e.id=p.employer_id JOIN users u ON u.id=a.candidate_id
                WHERE a.id=:id AND NOT a.is_deleted AND NOT p.is_deleted AND NOT c.is_deleted
                  AND NOT e.is_deleted AND e.active AND e.email_verified AND e.role='EMPLOYER'
                  AND NOT u.is_deleted AND u.active AND u.email_verified AND u.role='JOB_SEEKER'
                """,args("id",applicationId),(r,n)->new Participants(r.getLong(1),r.getLong(2),r.getLong(3),r.getLong(4)))
                .stream().findFirst().orElseThrow(ResourceNotFoundException::new);
    }

    public long open(Participants p) {
        var args=args("employer",p.employerId()).addValue("candidate",p.candidateId())
                .addValue("company",p.companyId()).addValue("application",p.applicationId());
        jdbc.update("""
                INSERT INTO recruitment_chat_conversations(employer_id,candidate_id,company_id,source_application_id)
                VALUES(:employer,:candidate,:company,:application) ON CONFLICT(employer_id,candidate_id) DO NOTHING
                """,args);
        return jdbc.query("""
                SELECT id FROM recruitment_chat_conversations
                WHERE employer_id=:employer AND candidate_id=:candidate AND company_id=:company
                """,args,(r,n)->r.getLong(1)).stream().findFirst().orElseThrow(ResourceNotFoundException::new);
    }

    public State state(long id, long actor, boolean lock) {
        return jdbc.query("""
                SELECT id,employer_id,candidate_id,company_id,last_sequence,employer_read_sequence,candidate_read_sequence
                FROM recruitment_chat_conversations WHERE id=:id AND (employer_id=:actor OR candidate_id=:actor)
                """+(lock?" FOR UPDATE":""),args("id",id).addValue("actor",actor),
                (r,n)->new State(r.getLong(1),r.getLong(2),r.getLong(3),r.getLong(4),r.getLong(5),r.getLong(6),r.getLong(7)))
                .stream().findFirst().orElseThrow(ResourceNotFoundException::new);
    }

    public boolean canSend(State s) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM companies c JOIN users e ON e.id=c.owner_user_id
                JOIN users u ON u.id=:candidate WHERE c.id=:company AND c.owner_user_id=:employer
                AND NOT c.is_deleted AND NOT e.is_deleted AND e.active AND e.email_verified AND e.role='EMPLOYER'
                AND NOT u.is_deleted AND u.active AND u.email_verified AND u.role='JOB_SEEKER')
                """,args("candidate",s.candidateId()).addValue("company",s.companyId()).addValue("employer",s.employerId()),Boolean.class));
    }

    private static final String SUMMARY="""
            SELECT c.*,co.name AS company_name,u.id AS peer_id,u.full_name AS peer_name,
                   u.role AS peer_role,u.avatar_file_id AS peer_avatar,
                   (CASE WHEN c.employer_id=:actor THEN c.employer_read_sequence ELSE c.candidate_read_sequence END) AS my_read,
                   (CASE WHEN c.employer_id=:actor THEN c.candidate_read_sequence ELSE c.employer_read_sequence END) AS peer_read,
                   (SELECT count(*) FROM recruitment_chat_messages x WHERE x.conversation_id=c.id AND x.sender_id<>:actor
                     AND x.sequence>(CASE WHEN c.employer_id=:actor THEN c.employer_read_sequence ELSE c.candidate_read_sequence END)) AS unread,
                   m.id AS message_id,m.sequence,m.sender_id,m.client_message_id,m.content,m.created_at AS message_created_at
            FROM recruitment_chat_conversations c JOIN companies co ON co.id=c.company_id
            JOIN users u ON u.id=(CASE WHEN c.employer_id=:actor THEN c.candidate_id ELSE c.employer_id END)
            LEFT JOIN recruitment_chat_messages m ON m.conversation_id=c.id AND m.sequence=c.last_sequence
            WHERE (c.employer_id=:actor OR c.candidate_id=:actor)
            """;

    public Conversation conversation(long id,long actor) {
        return jdbc.query(SUMMARY+" AND c.id=:id",args("id",id).addValue("actor",actor),this::summary)
                .stream().findFirst().orElseThrow(ResourceNotFoundException::new);
    }
    public Inbox inbox(long actor,int page,int size) {
        var args=args("actor",actor).addValue("limit",size).addValue("offset",(long)page*size);
        var items=jdbc.query(SUMMARY+" ORDER BY c.updated_at DESC,c.id DESC LIMIT :limit OFFSET :offset",args,this::summary);
        long total=jdbc.queryForObject("SELECT count(*) FROM recruitment_chat_conversations WHERE employer_id=:actor OR candidate_id=:actor",args,Long.class);
        var unread=jdbc.queryForMap("""
                SELECT count(*) AS messages,count(DISTINCT c.id) AS conversations
                FROM recruitment_chat_conversations c JOIN recruitment_chat_messages m ON m.conversation_id=c.id
                WHERE (c.employer_id=:actor OR c.candidate_id=:actor) AND m.sender_id<>:actor
                AND m.sequence>(CASE WHEN c.employer_id=:actor THEN c.employer_read_sequence ELSE c.candidate_read_sequence END)
                """,args);
        return new Inbox(items,page,size,total,((Number)unread.get("messages")).longValue(),((Number)unread.get("conversations")).longValue());
    }
    public List<Long> peers(long actor) {
        return jdbc.queryForList("""
                SELECT CASE WHEN employer_id=:actor THEN candidate_id ELSE employer_id END
                FROM recruitment_chat_conversations WHERE employer_id=:actor OR candidate_id=:actor
                """,args("actor",actor),Long.class);
    }

    public List<Message> messages(long id,Long before,Long after,int limit) {
        var args=args("id",id).addValue("cursor",after!=null?after:before).addValue("limit",limit);
        String filter=after!=null?" AND sequence>:cursor":before!=null?" AND sequence<:cursor":"";
        return jdbc.query("SELECT * FROM recruitment_chat_messages WHERE conversation_id=:id"+filter
                +" ORDER BY sequence "+(after!=null?"ASC":"DESC")+" LIMIT :limit",args,this::message);
    }
    public Message retry(long id,long actor,UUID clientId) {
        return jdbc.query("SELECT * FROM recruitment_chat_messages WHERE conversation_id=:id AND sender_id=:actor AND client_message_id=:client",
                args("id",id).addValue("actor",actor).addValue("client",clientId),this::message).stream().findFirst().orElse(null);
    }
    public Message insert(State s,long actor,UUID clientId,String content) {
        var args=args("id",s.id()).addValue("sequence",s.lastSequence()+1).addValue("actor",actor)
                .addValue("client",clientId).addValue("content",content);
        Message message=jdbc.queryForObject("""
                INSERT INTO recruitment_chat_messages(conversation_id,sequence,sender_id,client_message_id,content)
                VALUES(:id,:sequence,:actor,:client,:content) RETURNING *
                """,args,this::message);
        jdbc.update("UPDATE recruitment_chat_conversations SET last_sequence=:sequence,updated_at=clock_timestamp() WHERE id=:id",args);
        return message;
    }
    public ReadReceipt read(State s,long actor,long through) {
        String column=actor==s.employerId()?"employer_read_sequence":"candidate_read_sequence";
        long sequence=Math.max(s.readSequence(actor),through);
        var args=args("id",s.id()).addValue("actor",actor).addValue("through",sequence);
        jdbc.update("UPDATE recruitment_chat_conversations SET "+column+"=:through WHERE id=:id",args);
        long unread=jdbc.queryForObject("SELECT count(*) FROM recruitment_chat_messages WHERE conversation_id=:id AND sender_id<>:actor AND sequence>:through",args,Long.class);
        return new ReadReceipt(s.id(),actor,sequence,unread);
    }
    private Conversation summary(ResultSet r,int n) throws SQLException {
        long messageId=r.getLong("message_id");
        Message last=messageId==0?null:new Message(messageId,r.getLong("id"),r.getLong("sequence"),r.getLong("sender_id"),
                r.getObject("client_message_id",UUID.class),r.getString("content"),instant(r,"message_created_at"));
        return new Conversation(r.getLong("id"),r.getLong("company_id"),r.getString("company_name"),r.getLong("source_application_id"),
                r.getLong("peer_id"),r.getString("peer_name"),UserRole.valueOf(r.getString("peer_role")),
                (Long)r.getObject("peer_avatar"),false,r.getLong("last_sequence"),r.getLong("my_read"),r.getLong("peer_read"),
                r.getLong("unread"),last,instant(r,"created_at"),instant(r,"updated_at"));
    }
    private Message message(ResultSet r,int n) throws SQLException {
        return new Message(r.getLong("id"),r.getLong("conversation_id"),r.getLong("sequence"),r.getLong("sender_id"),
                r.getObject("client_message_id",UUID.class),r.getString("content"),instant(r,"created_at"));
    }
    private static Instant instant(ResultSet r,String key) throws SQLException { return r.getTimestamp(key).toInstant(); }
    private static MapSqlParameterSource args(String key,Object value) { return new MapSqlParameterSource(key,value); }
}
