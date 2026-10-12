package org.backend.resume.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.resume.entity.Resume;

import java.time.Instant;

@Getter
@Builder
public class ResumeSummaryResponse {
    private Long id;
    private String title;
    private boolean primary;
    private String templateCode;
    private int currentVersionNo;
    private Instant lastSavedAt;

    public static ResumeSummaryResponse from(Resume resume) {
        return ResumeSummaryResponse.builder()
                .id(resume.getId()).title(resume.getTitle()).primary(resume.isPrimary())
                .templateCode(resume.getTemplateRevision().getTemplate().getCode())
                .currentVersionNo(resume.getVersionNo()).lastSavedAt(resume.getLastModifiedAt()).build();
    }
}
