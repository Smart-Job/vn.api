package org.backend.post.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.post.dto.response.AdminPostAdditionalFields;
import org.backend.post.dto.response.AdminPostReviewFields;
import org.backend.post.enums.PostModerationStatus;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
public class PostAdditionalContentReader {
    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public PostAdditionalContentReader(
            NamedParameterJdbcTemplate jdbc,
            ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    public record Content(AdminPostAdditionalFields fields, Map<String, Object> reviewed,
                          AdminPostReviewFields state, boolean contentCurrent, Map<String, Object> reviewContent) {}

    @Transactional(readOnly = true)
    public Content read(Long id) {
        Content result = readAll(List.of(id)).get(id);
        if (result == null) throw new ResourceNotFoundException(ErrorMessage.EMPLOYER_POST_NOT_FOUND);
        return result;
    }

    @Transactional(readOnly = true)
    public Map<Long, Content> readAll(Collection<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        Map<Long, Content> result = new LinkedHashMap<>();
        String sql = "SELECT r.* FROM (" + PostAdditionalSql.PROJECTION + ")r WHERE r.id IN (:ids)";
        jdbc.query(sql, Map.of("ids", ids), rs -> {
            try {
                var fields = mapper.readValue(rs.getString("fields"), AdminPostAdditionalFields.class);
                Map<String, Object> reviewed = mapper.readValue(rs.getString("reviewed"), new TypeReference<>() {});
                long revision = rs.getLong("content_revision");
                var status = PostModerationStatus.valueOf(rs.getString("moderation_status"));
                var time = rs.getTimestamp("last_reviewed_at");
                var state = new AdminPostReviewFields(rs.getLong("version"), revision, null,
                        status == PostModerationStatus.APPROVED ? revision : null, status, rs.getString("reason"),
                        null, time == null ? null : time.toInstant(), rs.getBoolean("publication_held"));
                result.put(rs.getLong("id"), new Content(fields, reviewed,
                        state, rs.getBoolean("content_current"),
                        mapper.readValue(rs.getString("review_content"), new TypeReference<>() {})));
            } catch (java.io.IOException e) {
                throw new org.springframework.dao.DataIntegrityViolationException("Cannot read additional post content", e);
            }
        });
        return result;
    }
}
