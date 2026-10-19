package org.backend.application.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;
import org.backend.application.enums.ApplicationStatus;
import org.backend.interview.entity.Interview;
import org.backend.interview.enums.InterviewStatus;

import java.util.List;

@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApplicationInterviewSummaryResponse {
    private Integer currentRoundNo;
    private int completedRounds;
    private Long openInterviewId;
    private Long latestInterviewId;
    private InterviewStatus latestInterviewStatus;

    /**
     * @param interviews các buổi của đơn, cũ trước mới sau
     * @return null nếu đơn chưa từng có buổi phỏng vấn và không ở INTERVIEW
     */
    public static ApplicationInterviewSummaryResponse from(ApplicationStatus status, List<Interview> interviews) {
        if (interviews.isEmpty() && status != ApplicationStatus.INTERVIEW) return null;
        int completed = (int) interviews.stream()
                .filter(interview -> interview.getStatus() == InterviewStatus.COMPLETED).count();
        Interview open = interviews.stream().filter(interview -> interview.getStatus().isOpen()).findFirst().orElse(null);
        Interview latest = interviews.isEmpty() ? null : interviews.get(interviews.size() - 1);
        Interview current = open != null ? open : latest;
        return ApplicationInterviewSummaryResponse.builder()
                .currentRoundNo(current == null ? null : current.getRoundNo())
                .completedRounds(completed)
                .openInterviewId(open == null ? null : open.getId())
                .latestInterviewId(latest == null ? null : latest.getId())
                .latestInterviewStatus(latest == null ? null : latest.getStatus())
                .build();
    }
}
