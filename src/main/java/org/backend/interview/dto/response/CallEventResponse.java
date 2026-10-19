package org.backend.interview.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;
import org.backend.application.enums.ApplicationActorType;
import org.backend.interview.entity.Interview;
import org.backend.interview.entity.InterviewCallEvent;
import org.backend.interview.enums.CallEventType;

import java.time.Instant;
import java.util.Objects;

@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CallEventResponse {
    private CallEventType type;
    private ApplicationActorType participant;
    private String reason;
    private Instant occurredAt;

    public static CallEventResponse from(InterviewCallEvent event, Interview interview) {
        Long user = event.getParticipantUserId();
        ApplicationActorType participant = user == null ? null
                : Objects.equals(user, interview.getEmployer().getId()) ? ApplicationActorType.EMPLOYER
                : ApplicationActorType.CANDIDATE;
        return CallEventResponse.builder()
                .type(event.getType())
                .participant(participant)
                .reason(event.getReason())
                .occurredAt(event.getOccurredAt())
                .build();
    }
}
