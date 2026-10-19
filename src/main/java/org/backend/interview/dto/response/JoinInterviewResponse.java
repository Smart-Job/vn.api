package org.backend.interview.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;

@Getter
@Builder
public class JoinInterviewResponse {
    private String roomId;
    private String token;
    private String participantId;
    private String displayName;
    private Instant joinClosesAt;
    private Instant serverTime;
}
