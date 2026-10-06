package org.backend.resume.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.resume.entity.ResumeVersion;

import java.time.Instant;

@Getter
@Builder
public class ResumeVersionListResponse {
    private int versionNo;
    private Instant createdAt;
    private Long templateRevisionId;
    private boolean current;
    private Integer restoredFromVersionNo;

    public static ResumeVersionListResponse from(ResumeVersion version, boolean current) {
        return ResumeVersionListResponse.builder()
                .versionNo(version.getVersionNo()).createdAt(version.getCreatedAt())
                .templateRevisionId(version.getTemplateRevision().getId()).current(current)
                .restoredFromVersionNo(version.getRestoredFromVersionNo()).build();
    }
}
