package org.backend.application.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;
import org.backend.application.entity.Application;
import org.backend.application.enums.ApplicationStatus;
import org.backend.post.dto.response.EmployerPostCompanyResponse;
import org.backend.post.enums.PostStatus;

import java.time.Instant;
import java.util.List;
import java.util.Set;

@Getter
@Builder(toBuilder = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApplicationResponse {
    private Long id;
    private ApplicationStatus status;
    private Instant appliedAt;
    private Instant statusChangedAt;
    private boolean viewed;
    private Long version;

    private Long postId;
    private String postTitle;
    private PostStatus postStatus;
    private EmployerPostCompanyResponse company;

    private Long candidateId;
    private String fullName;
    private String email;
    private String phone;
    private Long resumeId;
    private Integer resumeVersionNo;

    private String coverLetter;
    private String rejectionReasonCode;
    private String rejectionNote;
    private Boolean rejectionShared;
    private String withdrawReason;
    private Instant reapplyAvailableAt;

    private Boolean hasNewerResumeVersion;
    private Boolean canChangeResume;
    private Boolean canWithdraw;
    private Set<ApplicationStatus> allowedNextStatuses;
    private Boolean positionsFilled;
    private List<ApplicationResponse> previousApplications;
    private List<ApplicationHistoryResponse> histories;

    public static ApplicationResponse from(Application application) {
        return ApplicationResponse.builder()
                .id(application.getId())
                .status(application.getStatus())
                .appliedAt(application.getCreatedAt())
                .statusChangedAt(application.getStatusChangedAt())
                .viewed(application.getEmployerViewedAt() != null)
                .version(application.getVersion())
                .postId(application.getPost().getId())
                .postTitle(application.getPost().getTitle())
                .postStatus(application.getPost().getStatus())
                .company(EmployerPostCompanyResponse.from(application.getPost().getCompany()))
                .candidateId(application.getCandidate().getId())
                .fullName(application.getFullName())
                .email(application.getEmail())
                .phone(application.getPhone())
                .resumeId(application.getResumeId())
                .resumeVersionNo(application.getResumeVersionNo())
                .build();
    }
}
