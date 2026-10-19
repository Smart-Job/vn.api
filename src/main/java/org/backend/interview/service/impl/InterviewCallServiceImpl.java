package org.backend.interview.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.backend.application.enums.ApplicationActorType;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.exception.ServiceUnavailableException;
import org.backend.interview.config.InterviewProperties;
import org.backend.interview.config.VideoSdkProperties;
import org.backend.interview.dto.response.JoinInterviewResponse;
import org.backend.interview.entity.Interview;
import org.backend.interview.enums.InterviewType;
import org.backend.interview.repository.InterviewCallEventRepository;
import org.backend.interview.repository.InterviewRepository;
import org.backend.interview.service.InterviewCallService;
import org.backend.interview.videosdk.CallIntervals;
import org.backend.interview.videosdk.VideoSdkClient;
import org.backend.interview.videosdk.VideoSdkException;
import org.backend.interview.videosdk.VideoSdkSession;
import org.backend.user.entity.User;
import org.backend.user.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
public class InterviewCallServiceImpl implements InterviewCallService {
    private final InterviewRepository interviewRepository;
    private final InterviewCallEventRepository eventRepository;
    private final VideoSdkClient videoSdkClient;
    private final VideoSdkProperties videoSdkProperties;
    private final InterviewProperties properties;
    private final UserService userService;
    private final TransactionTemplate transaction;

    public InterviewCallServiceImpl(InterviewRepository interviewRepository, InterviewCallEventRepository eventRepository,
                                    VideoSdkClient videoSdkClient, VideoSdkProperties videoSdkProperties,
                                    InterviewProperties properties, UserService userService,
                                    PlatformTransactionManager transactionManager) {
        this.interviewRepository = interviewRepository;
        this.eventRepository = eventRepository;
        this.videoSdkClient = videoSdkClient;
        this.videoSdkProperties = videoSdkProperties;
        this.properties = properties;
        this.userService = userService;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    private record JoinTarget(Long interviewId, String roomId, Instant joinClosesAt, String displayName) {
    }

    @Override
    public JoinInterviewResponse join(Long interviewId, ApplicationActorType side) {
        User user = userService.getCurrentUserLogin();
        Instant now = Instant.now();
        JoinTarget target = transaction.execute(status -> joinTarget(interviewId, side, user, now));
        if (!videoSdkProperties.isConfigured()) {
            throw new ServiceUnavailableException(ErrorMessage.INTERVIEW_VIDEO_UNAVAILABLE);
        }
        String roomId = target.roomId() != null ? target.roomId() : createRoom(target, now);
        // IR-46: ghi nhận người vào ngay ở API, không chờ webhook.
        transaction.executeWithoutResult(status -> {
            if (side == ApplicationActorType.EMPLOYER) interviewRepository.markEmployerJoined(interviewId, now);
            else interviewRepository.markCandidateJoined(interviewId, now);
        });
        String participantId = String.valueOf(user.getId());
        try {
            return JoinInterviewResponse.builder()
                    .roomId(roomId)
                    .token(videoSdkClient.participantToken(roomId, participantId, target.joinClosesAt()))
                    .participantId(participantId)
                    .displayName(target.displayName())
                    .joinClosesAt(target.joinClosesAt())
                    .serverTime(now)
                    .build();
        } catch (VideoSdkException exception) {
            log.error("Cannot sign VideoSDK token for interview {}", interviewId, exception);
            throw new ServiceUnavailableException(ErrorMessage.INTERVIEW_VIDEO_UNAVAILABLE);
        }
    }

    private JoinTarget joinTarget(Long interviewId, ApplicationActorType side, User user, Instant now) {
        Interview interview = (side == ApplicationActorType.EMPLOYER
                ? interviewRepository.findByIdAndEmployer_Id(interviewId, user.getId())
                : interviewRepository.findByIdAndCandidate_Id(interviewId, user.getId()))
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.INTERVIEW_NOT_FOUND));
        if (interview.getType() != InterviewType.ONLINE) {
            throw new BadRequestException(ErrorMessage.INTERVIEW_NOT_ONLINE);
        }
        if (!interview.getStatus().canJoin()) throw InterviewSupport.invalidTransition();
        Instant closesAt = properties.joinClosesAt(interview.getEndsAt());
        if (now.isBefore(properties.joinOpensAt(interview.getScheduledAt()))) {
            throw new BadRequestException(ErrorMessage.INTERVIEW_JOIN_TOO_EARLY);
        }
        if (!now.isBefore(closesAt)) throw new BadRequestException(ErrorMessage.INTERVIEW_JOIN_CLOSED);
        String displayName = side == ApplicationActorType.CANDIDATE
                ? interview.getApplication().getFullName()
                : interview.getEmployer().getFullName() + " – " + interview.getApplication().getPost().getCompany().getName();
        return new JoinTarget(interview.getId(), interview.getVideosdkRoomId(), closesAt, displayName);
    }

    /**
     * IR-44: tạo phòng ngoài transaction rồi ghi bằng UPDATE có điều kiện. Thua cuộc đua thì vô hiệu phòng thừa
     * và dùng phòng của bên thắng.
     */
    private String createRoom(JoinTarget target, Instant now) {
        long autoCloseMinutes = Math.max(1, (Duration.between(now, target.joinClosesAt()).toSeconds() + 59) / 60);
        String created;
        try {
            created = videoSdkClient.createRoom(autoCloseMinutes);
        } catch (VideoSdkException exception) {
            log.error("Cannot create VideoSDK room for interview {}", target.interviewId(), exception);
            throw new ServiceUnavailableException(ErrorMessage.INTERVIEW_VIDEO_UNAVAILABLE);
        }
        Integer attached = transaction.execute(status -> interviewRepository.attachRoom(target.interviewId(), created));
        if (attached != null && attached == 1) return created;
        try {
            videoSdkClient.deactivateRoom(created);
        } catch (VideoSdkException exception) {
            log.warn("Cannot deactivate redundant VideoSDK room {}", created, exception);
        }
        String winner = transaction.execute(status -> interviewRepository.findById(target.interviewId())
                .map(Interview::getVideosdkRoomId).orElse(null));
        if (winner == null) throw new ConflictException(ErrorMessage.INTERVIEW_MODIFIED);
        return winner;
    }

    @Override
    public void closeRooms(Collection<String> roomIds) {
        if (roomIds.isEmpty() || !videoSdkProperties.isConfigured()) return;
        for (String roomId : roomIds) {
            try {
                videoSdkClient.endSession(roomId);
            } catch (VideoSdkException exception) {
                // Phòng chưa có phiên nào đang chạy cũng trả lỗi; vẫn vô hiệu phòng.
                log.info("End VideoSDK session of room {} failed: {}", roomId, exception.getMessage());
            }
            try {
                videoSdkClient.deactivateRoom(roomId);
                transaction.executeWithoutResult(status -> interviewRepository.markRoomClosed(roomId, Instant.now()));
            } catch (VideoSdkException exception) {
                log.warn("Cannot deactivate VideoSDK room {}, will retry", roomId, exception);
            }
        }
    }

    @Override
    public void syncCallStats(Long interviewId) {
        if (!videoSdkProperties.isConfigured()) return;
        record Target(Long employerId, Long candidateId, Set<String> roomIds) {
        }
        Target target = transaction.execute(status -> interviewRepository.findById(interviewId).map(interview -> {
            Set<String> rooms = new LinkedHashSet<>();
            if (interview.getVideosdkRoomId() != null) rooms.add(interview.getVideosdkRoomId());
            rooms.addAll(eventRepository.findRoomIds(interviewId));
            return new Target(interview.getEmployer().getId(), interview.getCandidate().getId(), rooms);
        }).orElse(null));
        if (target == null || target.roomIds().isEmpty()) return;
        List<VideoSdkSession> sessions = new ArrayList<>();
        try {
            for (String roomId : target.roomIds()) sessions.addAll(videoSdkClient.listSessions(roomId));
        } catch (VideoSdkException exception) {
            log.warn("Cannot sync VideoSDK sessions of interview {}", interviewId, exception);
            return;
        }
        Instant now = Instant.now();
        CallIntervals.SessionStats stats = CallIntervals.fromSessions(sessions, target.employerId(),
                target.candidateId(), now);
        transaction.executeWithoutResult(status -> {
            interviewRepository.updateSyncedStats(interviewId, stats.durationSeconds(),
                    stats.attendance().employerSeconds(), stats.attendance().candidateSeconds(),
                    stats.attendance().bothSeconds(), now);
            if (stats.firstStart() != null && stats.lastEnd() != null) {
                interviewRepository.updateCallWindow(interviewId, stats.firstStart(), stats.lastEnd());
            }
        });
    }

    @Override
    public void closeExpiredRooms() {
        if (!videoSdkProperties.isConfigured()) return;
        Instant threshold = Instant.now().minus(Duration.ofMinutes(properties.getJoinLateMinutes()));
        List<Interview> expired = transaction.execute(status -> interviewRepository.findExpiredOpenRooms(threshold));
        if (expired == null) return;
        for (Interview interview : expired) {
            closeRooms(List.of(interview.getVideosdkRoomId()));
            syncCallStats(interview.getId());
        }
    }
}
