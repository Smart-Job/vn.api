package org.backend.resume.dto.response;

import org.backend.resume.entity.ResumeTemplate;
import org.backend.resume.entity.ResumeTemplateRevision;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** List item for template search; omits templateHtml, which is only returned by the detail API. */
@Getter
@AllArgsConstructor
public class ResumeTemplateSummaryResponse implements java.io.Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;

    private String code;

    private String name;

    private String nameEn;

    private String description;

    private String descriptionEn;

    private boolean active;

    private Long revisionId;

    private Integer revisionNo;

    private Long thumbnailFileId;

    private String thumbnailUrl;

    private Instant createdAt;

    public static ResumeTemplateSummaryResponse from(ResumeTemplate template) {
        ResumeTemplateRevision revision = template.getCurrentRevision();
        return new ResumeTemplateSummaryResponse(template.getId(), template.getCode(), template.getName(),
                template.getNameEn(), template.getDescription(), template.getDescriptionEn(),
                template.isActive(), revision == null ? null : revision.getId(),
                revision == null ? null : revision.getRevisionNo(),
                revision == null ? null : revision.getThumbnailFileId(),
                revision == null ? null : ResumeTemplatePreviewUrl.resolve(template.getCode(), revision.getRevisionNo(), revision.getThumbnailFileId()),
                template.getCreatedAt());
    }
}
