package org.backend.application.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;
import org.backend.application.entity.ApplicationStatusHistory;
import org.backend.application.enums.ApplicationActorType;
import org.backend.application.enums.ApplicationHistoryAction;
import org.backend.application.enums.ApplicationStatus;

import java.time.Instant;

@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApplicationHistoryResponse {
    private Long id;
    private ApplicationHistoryAction action;
    private ApplicationStatus fromStatus;
    private ApplicationStatus toStatus;
    private ApplicationActorType actorType;
    private String actorName;
    private String reasonCode;
    private String note;
    private Instant createdAt;

    public static ApplicationHistoryResponse from(ApplicationStatusHistory history, boolean revealActor,
                                                  boolean revealRejection) {
        boolean hidden = history.getToStatus() == ApplicationStatus.REJECTED && !revealRejection;
        return ApplicationHistoryResponse.builder()
                .id(history.getId())
                .action(history.getAction())
                .fromStatus(history.getFromStatus())
                .toStatus(history.getToStatus())
                .actorType(history.getActorType())
                .actorName(revealActor && history.getActor() != null ? history.getActor().getFullName() : null)
                .reasonCode(hidden ? null : history.getReasonCode())
                .note(hidden ? null : history.getNote())
                .createdAt(history.getCreatedAt())
                .build();
    }
}
