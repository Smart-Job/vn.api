package org.backend.resume.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.resume.entity.Resume;

import java.time.Instant;

@Getter
@Builder
public class ResumeDetailResponse {
    private Long id;
    private String title;
    private boolean primary;
    private Instant createdAt;
    private Instant lastSavedAt;
    private ResumeContentResponse version;

    public static ResumeDetailResponse from(Resume resume, ResumeContentResponse version) {
        return ResumeDetailResponse.builder().id(resume.getId()).title(resume.getTitle())
                .primary(resume.isPrimary()).createdAt(resume.getCreatedAt())
                .lastSavedAt(resume.getLastModifiedAt()).version(version).build();
    }
}
