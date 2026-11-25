package org.backend.resume.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.backend.resume.dto.ResumeChildrenDto;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class ResumeChildStore {
    private static final String NEXT_ID = "SELECT nextval('resume_child_item_id_seq')";

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    /** Assigns fresh IDs to already normalized rows and writes them as JSONB. */
    public void saveAll(Long resumeId, ResumeChildrenDto data) {
        assignIds(data);
        try {
            jdbc.update("UPDATE resumes SET content_json = ?::jsonb WHERE id = ?",
                    mapper.writeValueAsString(data), resumeId);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot serialize resume content", exception);
        }
    }

    public ResumeChildrenDto loadAll(Long resumeId) {
        String json = jdbc.queryForObject("SELECT content_json::text FROM resumes WHERE id = ?",
                String.class, resumeId);
        if (json == null) return new ResumeChildrenDto(List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of());
        try {
            return mapper.readValue(json, ResumeChildrenDto.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot deserialize resume content", exception);
        }
    }

    private void assignIds(ResumeChildrenDto data) {
        data.getLinks().forEach(row -> row.setId(nextId()));
        data.getExperiences().forEach(row -> row.setId(nextId()));
        data.getEducations().forEach(row -> row.setId(nextId()));
        data.getSkills().forEach(row -> row.setId(nextId()));
        data.getProjects().forEach(row -> row.setId(nextId()));
        data.getCertificates().forEach(row -> row.setId(nextId()));
        data.getLanguages().forEach(row -> row.setId(nextId()));
        data.getSectionItems().forEach(group -> group.getItems().forEach(row -> row.setId(nextId())));
    }

    private Long nextId() { return jdbc.queryForObject(NEXT_ID, Long.class); }
}
