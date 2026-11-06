package org.backend.resume.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.file.service.FileUrlResolver;
import org.backend.resume.entity.Resume;
import org.backend.resume.enums.ResumeSource;

import java.time.Instant;

@Getter
@Builder
public class ResumeSummaryResponse {
    private Long id;
    private String title;
    private boolean primary;
    private String templateCode;
    private ResumeSource resumeSource;
    private Long avatarFileId;
    private String avatarUrl;
    private Instant lastSavedAt;

    public static ResumeSummaryResponse from(Resume resume) {
        return ResumeSummaryResponse.builder()
                .id(resume.getId()).title(resume.getTitle()).primary(resume.isPrimary())
                .templateCode(resume.getResumeSource() == ResumeSource.UPLOADED ? null
                        : resume.getTemplateRevision().getTemplate().getCode())
                .resumeSource(resume.getResumeSource())
                .avatarFileId(resume.getAvatarFileId())
                .avatarUrl(FileUrlResolver.forFileId(resume.getAvatarFileId()))
                .lastSavedAt(resume.getLastModifiedAt()).build();
    }
}
