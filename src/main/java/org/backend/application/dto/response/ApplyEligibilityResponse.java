package org.backend.application.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.application.enums.ApplyIneligibleReason;
import org.backend.resume.dto.response.ResumeSummaryResponse;

import java.time.Instant;
import java.util.List;

@Getter
@Builder
public class ApplyEligibilityResponse {
    private boolean canApply;
    private Integer recruitmentRound;
    private ApplyIneligibleReason reason;
    private Long existingApplicationId;
    private Instant reapplyAvailableAt;
    private List<ResumeSummaryResponse> resumes;
    private String fullName;
    private String email;
    private String phone;
}
