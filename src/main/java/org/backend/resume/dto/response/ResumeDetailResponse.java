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
    private ResumeVersionResponse version;

    public static ResumeDetailResponse from(Resume resume, ResumeVersionResponse version) {
        return ResumeDetailResponse.builder().id(resume.getId()).title(resume.getTitle())
                .primary(resume.isPrimary()).createdAt(resume.getCreatedAt()).version(version).build();
    }
}
