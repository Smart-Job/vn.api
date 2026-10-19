package org.backend.interview.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;
import org.backend.interview.entity.InterviewRescheduleRequest;
import org.backend.interview.enums.RescheduleRequestStatus;

import java.time.Instant;
import java.util.List;

@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class RescheduleRequestResponse {
    private Long id;
    private List<Instant> proposedTimes;
    private String reason;
    private Instant originalScheduledAt;
    private RescheduleRequestStatus status;
    private Instant selectedTime;
    private String responseNote;
    private Instant createdAt;
    private Instant respondedAt;

    public static RescheduleRequestResponse from(InterviewRescheduleRequest request) {
        if (request == null) return null;
        return RescheduleRequestResponse.builder()
                .id(request.getId())
                .proposedTimes(List.copyOf(request.getProposedTimes()))
                .reason(request.getReason())
                .originalScheduledAt(request.getOriginalScheduledAt())
                .status(request.getStatus())
                .selectedTime(request.getSelectedTime())
                .responseNote(request.getResponseNote())
                .createdAt(request.getCreatedAt())
                .respondedAt(request.getRespondedAt())
                .build();
    }
}
