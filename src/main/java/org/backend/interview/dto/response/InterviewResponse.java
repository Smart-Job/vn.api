package org.backend.interview.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;
import org.backend.address.dto.response.AddressResponse;
import org.backend.application.entity.Application;
import org.backend.application.enums.ApplicationActorType;
import org.backend.interview.config.InterviewProperties;
import org.backend.interview.entity.Interview;
import org.backend.interview.enums.InterviewStatus;
import org.backend.interview.enums.InterviewType;
import org.backend.post.dto.response.EmployerPostCompanyResponse;

import java.time.Instant;
import java.util.List;

/**
 * Một DTO cho cả hai vai trò; các trường riêng của NTD (số liệu gọi, nhật ký, đánh giá) chỉ được điền ở service NTD.
 */
@Getter
@Builder(toBuilder = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class InterviewResponse {
    private Long id;
    private Long applicationId;
    private Integer recruitmentRound;
    private Integer roundNo;
    private String roundTitle;
    private InterviewType type;
    private InterviewStatus status;
    private Instant scheduledAt;
    private Integer durationMinutes;
    private Instant endsAt;
    private AddressResponse address;
    private String contactInfo;
    private String noteForCandidate;
    private Instant confirmedAt;
    private String declineReason;
    private Boolean declinedAfterConfirm;
    private ApplicationActorType cancelledBy;
    private String cancelReason;
    private Instant endedAt;
    private Instant createdAt;

    private PostInfo post;
    private EmployerPostCompanyResponse company;
    private CandidateInfo candidate;

    private boolean canJoin;
    private Instant joinOpensAt;
    private Instant joinClosesAt;
    private Instant serverTime;
    private RescheduleRequestResponse pendingRescheduleRequest;
    private Integer rescheduleRequestsLeft;

    private Boolean needsAction;
    private List<RescheduleRequestResponse> rescheduleRequests;
    private Instant employerJoinedAt;
    private Instant candidateJoinedAt;
    private Instant callStartedAt;
    private Instant callEndedAt;
    private Long callDurationSeconds;
    private Long employerAttendedSeconds;
    private Long candidateAttendedSeconds;
    private Long bothAttendedSeconds;
    private Instant callSyncedAt;
    private List<CallEventResponse> callEvents;
    private InterviewFeedbackResponse feedback;

    public record PostInfo(Long id, String title) {
    }

    public record CandidateInfo(Long id, String fullName, String email, String phone) {
    }

    public static InterviewResponse from(Interview interview, InterviewProperties properties, Instant now) {
        Application application = interview.getApplication();
        boolean online = interview.getType() == InterviewType.ONLINE;
        Instant opensAt = online ? properties.joinOpensAt(interview.getScheduledAt()) : null;
        Instant closesAt = online ? properties.joinClosesAt(interview.getEndsAt()) : null;
        return InterviewResponse.builder()
                .id(interview.getId())
                .applicationId(application.getId())
                .recruitmentRound(application.getRecruitmentRound())
                .roundNo(interview.getRoundNo())
                .roundTitle(interview.getRoundTitle())
                .type(interview.getType())
                .status(interview.getStatus())
                .scheduledAt(interview.getScheduledAt())
                .durationMinutes(interview.getDurationMinutes())
                .endsAt(interview.getEndsAt())
                .address(AddressResponse.from(interview.getAddress()))
                .contactInfo(interview.getContactInfo())
                .noteForCandidate(interview.getNoteForCandidate())
                .confirmedAt(interview.getConfirmedAt())
                .declineReason(interview.getDeclineReason())
                .declinedAfterConfirm(interview.getStatus() == InterviewStatus.DECLINED
                        ? interview.isDeclinedAfterConfirm() : null)
                .cancelledBy(interview.getCancelledBy())
                .cancelReason(interview.getCancelReason())
                .endedAt(interview.getEndedAt())
                .createdAt(interview.getCreatedAt())
                .post(new PostInfo(application.getPost().getId(), application.getPost().getTitle()))
                .company(EmployerPostCompanyResponse.from(application.getPost().getCompany()))
                .candidate(new CandidateInfo(application.getCandidate().getId(), application.getFullName(),
                        application.getEmail(), application.getPhone()))
                .canJoin(online && interview.getStatus().canJoin()
                        && !now.isBefore(opensAt) && now.isBefore(closesAt))
                .joinOpensAt(opensAt)
                .joinClosesAt(closesAt)
                .serverTime(now)
                .build();
    }
}
