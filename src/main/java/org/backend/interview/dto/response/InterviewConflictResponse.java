package org.backend.interview.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;
import org.backend.interview.enums.ConflictSide;
import org.backend.interview.enums.InterviewStatus;
import org.backend.interview.enums.InterviewType;

import java.time.Instant;

/**
 * Buổi bị trùng lịch. Lịch của ứng viên ở công ty khác chỉ có khung giờ, không lộ công ty / vị trí (mục 5.9).
 */
@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class InterviewConflictResponse {
    private ConflictSide side;
    private Long interviewId;
    private Integer roundNo;
    private String candidateName;
    private String postTitle;
    private String companyName;
    private InterviewType type;
    private InterviewStatus status;
    private Instant startAt;
    private Instant endAt;
}
