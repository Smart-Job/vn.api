package org.backend.chat;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.backend.chat.ChatModels.*;
import org.backend.common.exception.ResourceNotFoundException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.backend.user.enums.UserRole;

@Repository
public class ChatRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public ChatRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Participants eligibleApplication(long applicationId) {
        return jdbc.query("""
                SELECT p.employer_id,a.candidate_id,p.company_id,a.id
                FROM applications a JOIN employer_posts p ON p.id=a.post_id
                JOIN companies c ON c.id=p.company_id AND c.owner_user_id=p.employer_id
                JOIN users e ON e.id=p.employer_id JOIN users u ON u.id=a.candidate_id
                WHERE a.id=:id AND NOT a.is_deleted AND NOT p.is_deleted AND NOT c.is_deleted
                  AND NOT e.is_deleted AND e.active AND e.email_verified AND e.role='EMPLOYER'
                  AND NOT u.is_deleted AND u.active AND u.email_verified AND u.role='JOB_SEEKER'
                """, parameters("id", applicationId), (row, rowNumber) ->
                new Participants(row.getLong(1), row.getLong(2), row.getLong(3), row.getLong(4)))
                .stream().findFirst().orElseThrow(ResourceNotFoundException::new);
    }

    public long open(Participants participants) {
        MapSqlParameterSource parameters = parameters("employer", participants.employerId())
                .addValue("candidate", participants.candidateId())
                .addValue("company", participants.companyId())
                .addValue("application", participants.applicationId());
        jdbc.update("""
                INSERT INTO recruitment_chat_conversations(employer_id,candidate_id,company_id,source_application_id)
                VALUES(:employer,:candidate,:company,:application) ON CONFLICT(employer_id,candidate_id) DO NOTHING
                """, parameters);
        return jdbc.query("""
                SELECT id FROM recruitment_chat_conversations
                WHERE employer_id=:employer AND candidate_id=:candidate AND company_id=:company
                """, parameters, (row, rowNumber) -> row.getLong(1))
                .stream().findFirst().orElseThrow(ResourceNotFoundException::new);
    }

    public State state(long conversationId, long actorId, boolean lock) {
        String lockClause = lock ? " FOR UPDATE" : "";
        MapSqlParameterSource parameters = parameters("id", conversationId).addValue("actor", actorId);
        return jdbc.query("""
                SELECT id,employer_id,candidate_id,company_id,last_sequence,employer_read_sequence,candidate_read_sequence
                FROM recruitment_chat_conversations WHERE id=:id AND (employer_id=:actor OR candidate_id=:actor)
                """ + lockClause, parameters, (row, rowNumber) -> new State(
                row.getLong("id"), row.getLong("employer_id"), row.getLong("candidate_id"),
                row.getLong("company_id"), row.getLong("last_sequence"),
                row.getLong("employer_read_sequence"), row.getLong("candidate_read_sequence")))
                .stream().findFirst().orElseThrow(ResourceNotFoundException::new);
    }

    public boolean canSend(State conversation) {
        MapSqlParameterSource parameters = parameters("candidate", conversation.candidateId())
                .addValue("company", conversation.companyId())
                .addValue("employer", conversation.employerId());
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM companies c JOIN users e ON e.id=c.owner_user_id
                JOIN users u ON u.id=:candidate WHERE c.id=:company AND c.owner_user_id=:employer
                AND NOT c.is_deleted AND NOT e.is_deleted AND e.active AND e.email_verified AND e.role='EMPLOYER'
                AND NOT u.is_deleted AND u.active AND u.email_verified AND u.role='JOB_SEEKER')
                """, parameters, Boolean.class));
    }

    private static final String SUMMARY = """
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

    public Conversation conversation(long conversationId, long actorId) {
        MapSqlParameterSource parameters = parameters("id", conversationId).addValue("actor", actorId);
        return jdbc.query(SUMMARY + " AND c.id=:id", parameters, this::summary)
                .stream().findFirst().orElseThrow(ResourceNotFoundException::new);
    }

    public Inbox inbox(long actorId, int page, int size) {
        MapSqlParameterSource parameters = parameters("actor", actorId)
                .addValue("limit", size)
                .addValue("offset", (long) page * size);
        List<Conversation> items = jdbc.query(
                SUMMARY + " ORDER BY c.updated_at DESC,c.id DESC LIMIT :limit OFFSET :offset",
                parameters, this::summary);
        long total = jdbc.queryForObject("""
                SELECT count(*) FROM recruitment_chat_conversations WHERE employer_id=:actor OR candidate_id=:actor
                """, parameters, Long.class);
        Map<String, Object> unread = jdbc.queryForMap("""
                SELECT count(*) AS messages,count(DISTINCT c.id) AS conversations
                FROM recruitment_chat_conversations c JOIN recruitment_chat_messages m ON m.conversation_id=c.id
                WHERE (c.employer_id=:actor OR c.candidate_id=:actor) AND m.sender_id<>:actor
                AND m.sequence>(CASE WHEN c.employer_id=:actor THEN c.employer_read_sequence ELSE c.candidate_read_sequence END)
                """, parameters);
        long unreadMessages = ((Number) unread.get("messages")).longValue();
        long unreadConversations = ((Number) unread.get("conversations")).longValue();
        return new Inbox(items, page, size, total, unreadMessages, unreadConversations);
    }

    public List<Long> peers(long actorId) {
        return jdbc.queryForList("""
                SELECT CASE WHEN employer_id=:actor THEN candidate_id ELSE employer_id END
                FROM recruitment_chat_conversations WHERE employer_id=:actor OR candidate_id=:actor
                """, parameters("actor", actorId), Long.class);
    }

    public List<Message> messages(long conversationId, Long before, Long after, int limit) {
        String sequenceFilter = "";
        String sequenceOrder = "DESC";
        Long cursor = before;
        if (after != null) {
            cursor = after;
            sequenceFilter = " AND sequence>:cursor";
            sequenceOrder = "ASC";
        } else if (before != null) {
            sequenceFilter = " AND sequence<:cursor";
        }
        MapSqlParameterSource parameters = parameters("id", conversationId)
                .addValue("cursor", cursor)
                .addValue("limit", limit);
        String sql = "SELECT * FROM recruitment_chat_messages WHERE conversation_id=:id"
                + sequenceFilter + " ORDER BY sequence " + sequenceOrder + " LIMIT :limit";
        return jdbc.query(sql, parameters, this::message);
    }

    public Message retry(long conversationId, long senderId, UUID clientMessageId) {
        MapSqlParameterSource parameters = parameters("id", conversationId)
                .addValue("actor", senderId)
                .addValue("client", clientMessageId);
        return jdbc.query("""
                SELECT * FROM recruitment_chat_messages
                WHERE conversation_id=:id AND sender_id=:actor AND client_message_id=:client
                """, parameters, this::message).stream().findFirst().orElse(null);
    }

    public Message insert(State conversation, long senderId, UUID clientMessageId, String content) {
        long nextSequence = conversation.lastSequence() + 1;
        MapSqlParameterSource parameters = parameters("id", conversation.id())
                .addValue("sequence", nextSequence)
                .addValue("actor", senderId)
                .addValue("client", clientMessageId)
                .addValue("content", content);
        Message message = jdbc.queryForObject("""
                INSERT INTO recruitment_chat_messages(conversation_id,sequence,sender_id,client_message_id,content)
                VALUES(:id,:sequence,:actor,:client,:content) RETURNING *
                """, parameters, this::message);
        jdbc.update("""
                UPDATE recruitment_chat_conversations SET last_sequence=:sequence,updated_at=clock_timestamp() WHERE id=:id
                """, parameters);
        return message;
    }

    public ReadReceipt read(State conversation, long readerId, long requestedSequence) {
        String readCursorColumn = readerId == conversation.employerId()
                ? "employer_read_sequence" : "candidate_read_sequence";
        long readThrough = Math.max(conversation.readSequence(readerId), requestedSequence);
        MapSqlParameterSource parameters = parameters("id", conversation.id())
                .addValue("actor", readerId)
                .addValue("through", readThrough);
        jdbc.update("UPDATE recruitment_chat_conversations SET " + readCursorColumn + "=:through WHERE id=:id", parameters);
        long unreadMessages = jdbc.queryForObject("""
                SELECT count(*) FROM recruitment_chat_messages
                WHERE conversation_id=:id AND sender_id<>:actor AND sequence>:through
                """, parameters, Long.class);
        return new ReadReceipt(conversation.id(), readerId, readThrough, unreadMessages);
    }
    private Conversation summary(ResultSet row, int rowNumber) throws SQLException {
        long conversationId = row.getLong("id");
        long messageId = row.getLong("message_id");
        Message lastMessage = messageId == 0 ? null : new Message(
                messageId, conversationId, row.getLong("sequence"), row.getLong("sender_id"),
                row.getObject("client_message_id", UUID.class), row.getString("content"), instant(row, "message_created_at"));
        return new Conversation(
                conversationId, row.getLong("company_id"), row.getString("company_name"), row.getLong("source_application_id"),
                row.getLong("peer_id"), row.getString("peer_name"), UserRole.valueOf(row.getString("peer_role")),
                (Long) row.getObject("peer_avatar"), false, row.getLong("last_sequence"), row.getLong("my_read"),
                row.getLong("peer_read"), row.getLong("unread"), lastMessage, instant(row, "created_at"),
                instant(row, "updated_at"));
    }

    private Message message(ResultSet row, int rowNumber) throws SQLException {
        return new Message(row.getLong("id"), row.getLong("conversation_id"), row.getLong("sequence"),
                row.getLong("sender_id"), row.getObject("client_message_id", UUID.class), row.getString("content"),
                instant(row, "created_at"));
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        return row.getTimestamp(column).toInstant();
    }

    private static MapSqlParameterSource parameters(String name, Object value) {
        return new MapSqlParameterSource(name, value);
    }
}
