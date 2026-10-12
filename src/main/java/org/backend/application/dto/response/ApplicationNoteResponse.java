package org.backend.application.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.application.entity.ApplicationNote;

import java.time.Instant;

@Getter
@Builder
public class ApplicationNoteResponse {
    private Long id;
    private String content;
    private Long authorId;
    private String authorName;
    private Instant createdAt;
    private Instant lastModifiedAt;

    public static ApplicationNoteResponse from(ApplicationNote note) {
        return ApplicationNoteResponse.builder()
                .id(note.getId())
                .content(note.getContent())
                .authorId(note.getAuthor().getId())
                .authorName(note.getAuthor().getFullName())
                .createdAt(note.getCreatedAt())
                .lastModifiedAt(note.getLastModifiedAt())
                .build();
    }
}
