package org.backend.application.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.application.dto.request.ApplicationFilterRequest;
import org.backend.application.dto.request.ApplicationNoteRequest;
import org.backend.application.dto.request.SendOfferRequest;
import org.backend.application.dto.request.UpdateApplicationStatusRequest;
import org.backend.application.dto.response.ApplicationHistoryResponse;
import org.backend.application.dto.response.ApplicationAiAssessmentResponse;
import org.backend.application.dto.response.ApplicationInterviewSummaryResponse;
import org.backend.application.dto.response.ApplicationNoteResponse;
import org.backend.application.dto.response.ApplicationOfferResponse;
import org.backend.application.dto.response.ApplicationOverviewResponse;
import org.backend.application.dto.response.ApplicationResponse;
import org.backend.application.entity.Application;
import org.backend.application.entity.ApplicationNote;
import org.backend.application.entity.ApplicationOffer;
import org.backend.application.entity.ApplicationStatusHistory;
import org.backend.application.enums.ApplicationActorType;
import org.backend.application.enums.ApplicationHistoryAction;
import org.backend.application.enums.ApplicationStatus;
import org.backend.application.enums.OfferStatus;
import org.backend.application.event.ApplicationEvent;
import org.backend.application.repository.ApplicationNoteRepository;
import org.backend.application.repository.ApplicationAiAssessmentRepository;
import org.backend.application.repository.ApplicationOfferRepository;
import org.backend.application.repository.ApplicationRepository;
import org.backend.application.repository.ApplicationStatusHistoryRepository;
import org.backend.application.service.ApplicationStatusService;
import org.backend.application.service.EmployerApplicationService;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.response.PageResponse;
import org.backend.file.dto.response.FileResponse;
import org.backend.file.entity.CommonFile;
import org.backend.file.service.FileUrlResolver;
import org.backend.interview.entity.Interview;
import org.backend.interview.repository.InterviewRepository;
import org.backend.resume.dto.response.ResumeContentResponse;
import org.backend.resume.service.ResumeService;
import org.backend.user.entity.User;
import org.backend.user.service.UserService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class EmployerApplicationServiceImpl implements EmployerApplicationService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final ApplicationRepository applicationRepository;
    private final ApplicationStatusHistoryRepository historyRepository;
    private final ApplicationNoteRepository noteRepository;
    private final ApplicationStatusService statusService;
    private final InterviewRepository interviewRepository;
    private final ResumeService resumeService;
    private final UserService userService;
    private final ApplicationEventPublisher eventPublisher;
    private final ApplicationOfferRepository offerRepository;
    private final ApplicationAiAssessmentRepository aiAssessmentRepository;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ApplicationResponse> search(ApplicationFilterRequest request) {
        ApplicationFilterRequest filter = request == null ? new ApplicationFilterRequest() : request;
        filter.setEmployerId(userService.getCurrentUserLogin().getId());
        Page<Application> page = applicationRepository.findAll(filter.toSpecification(), filter.toPageable());
        Map<Long, ApplicationInterviewSummaryResponse> summaries = interviewSummaries(page.getContent());
        Map<Long, ApplicationAiAssessmentResponse> assessments = page.isEmpty() ? Map.of()
                : aiAssessmentRepository.findByApplicationIdIn(page.getContent().stream().map(Application::getId).toList())
                .stream().collect(Collectors.toMap(a -> a.getApplicationId(),
                        a -> ApplicationAiAssessmentResponse.from(a, false)));
        return PageResponse.from(page.map(application -> ApplicationResponse.from(application).toBuilder()
                .interviewSummary(summaries.get(application.getId()))
                .aiAssessment(assessments.get(application.getId())).build()));
    }

    @Override
    @Transactional(readOnly = true)
    public ApplicationOverviewResponse overview(Long postId, Integer recruitmentRound, String keyword,
                                                Instant appliedFrom, Instant appliedTo) {
        if (appliedFrom != null && appliedTo != null && appliedFrom.isAfter(appliedTo)) {
            throw new BadRequestException("appliedFrom/appliedTo must have from before or equal to to");
        }
        if (keyword != null && keyword.length() > 150) {
            throw new BadRequestException("APPLICATION_VALID_KEYWORD_MAX_150");
        }
        String searchTerm = StringUtils.hasText(keyword) ? "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%" : null;
        Map<ApplicationStatus, Long> byStatus = new EnumMap<>(ApplicationStatus.class);
        for (ApplicationStatus status : ApplicationStatus.values()) byStatus.put(status, 0L);
        applicationRepository.countByStatus(userService.getCurrentUserLogin().getId(), postId, recruitmentRound,
                        searchTerm, appliedFrom, appliedTo)
                .forEach(row -> byStatus.put(ApplicationStatus.valueOf((String) row[0]), ((Number) row[1]).longValue()));
        return ApplicationOverviewResponse.builder()
                .total(byStatus.values().stream().mapToLong(Long::longValue).sum())
                .byStatus(byStatus)
                .build();
    }

    @Override
    @Transactional
    public ApplicationResponse get(Long id) {
        Application application = owned(id);
        if (application.getEmployerViewedAt() == null) {
            Instant now = Instant.now();
            application.setEmployerViewedAt(now);
            if (application.getStatus() == ApplicationStatus.APPLIED) {
                application.setStatus(ApplicationStatus.REVIEWING);
                application.setStatusChangedAt(now);
                historyRepository.save(ApplicationStatusHistory.builder()
                        .application(application).action(ApplicationHistoryAction.STATUS_CHANGED)
                        .fromStatus(ApplicationStatus.APPLIED).toStatus(ApplicationStatus.REVIEWING)
                        .actorType(ApplicationActorType.SYSTEM).build());
                eventPublisher.publishEvent(new ApplicationEvent(id, ApplicationHistoryAction.STATUS_CHANGED));
            }
            application = applicationRepository.saveAndFlush(application);
        }
        return detail(application);
    }

    @Override
    @Transactional(readOnly = true)
    public ResumeContentResponse resume(Long id) {
        Application application = owned(id);
        ResumeContentResponse content = resumeService.renderSnapshot(application.getResumeSnapshot());
        CommonFile source = sourceFileOf(application);
        if (source == null) {
            return content.toBuilder().sourceFile(null).build();
        }
        String path = "/api/v1/employer/applications/" + id + "/resume/source-file";
        return content.toBuilder().sourceFile(FileResponse.from(source, FileUrlResolver.absolute(path))).build();
    }

    @Override
    @Transactional(readOnly = true)
    public CommonFile sourceFile(Long id) {
        CommonFile source = sourceFileOf(owned(id));
        if (source == null) {
            throw new ResourceNotFoundException(ErrorMessage.FILE_NOT_FOUND);
        }
        return source;
    }

    private CommonFile sourceFileOf(Application application) {
        CommonFile source = resumeService.sourceFile(application.getResumeSnapshot());
        return source != null && source.getOwnerUserId() != null
                && Objects.equals(source.getOwnerUserId(), application.getCandidate().getId()) ? source : null;
    }

    @Override
    @Transactional
    public ApplicationResponse updateStatus(Long id, UpdateApplicationStatusRequest request) {
        User employer = userService.getCurrentUserLogin();
        Application application = owned(id);
        if (!Objects.equals(application.getVersion(), request.getVersion())) {
            throw new ConflictException(ErrorMessage.APPLICATION_MODIFIED);
        }
        ApplicationStatus from = application.getStatus();
        ApplicationStatus target = request.getToStatus();
        if (!from.employerTargets().contains(target)) {
            throw new BadRequestException(ErrorMessage.APPLICATION_INVALID_STATUS_TRANSITION, from, target);
        }
        boolean rejecting = target == ApplicationStatus.REJECTED;
        application = statusService.change(application, target, ApplicationActorType.EMPLOYER, employer,
                rejecting ? request.getRejectionReasonCode() : null, rejecting ? request.getRejectionNote() : null,
                request.isShareReasonWithCandidate(), true);

        return detail(application);
    }

    @Override
    @Transactional
    public ApplicationResponse sendOffer(Long id, SendOfferRequest request) {
        User employer = userService.getCurrentUserLogin();
        Application application = owned(id);
        if (!Objects.equals(application.getVersion(), request.getVersion())) {
            throw new ConflictException(ErrorMessage.APPLICATION_MODIFIED);
        }
        Instant now = Instant.now();
        validateOffer(request, now);
        if (application.getStatus() == ApplicationStatus.INTERVIEW) {
            // change() kiểm tra buổi mở / buổi đạt; không phát STATUS_CHANGED vì ứng viên nhận email đề nghị ngay sau.
            application = statusService.change(application, ApplicationStatus.OFFER, ApplicationActorType.EMPLOYER,
                    employer, null, null, false, false);
        } else if (application.getStatus() != ApplicationStatus.OFFER) {
            throw new BadRequestException(ErrorMessage.APPLICATION_OFFER_NOT_ALLOWED);
        }
        // Đơn còn OFFER thì đề nghị (nếu có) luôn đang chờ: rời OFFER là đóng đề nghị (ApplicationStatusService).
        Application owner = application;
        ApplicationOffer offer = offerRepository.findByApplication_Id(id)
                .orElseGet(() -> ApplicationOffer.builder().application(owner).build());
        offer.setPosition(request.getPosition().trim());
        offer.setSalary(request.getSalary());
        offer.setStartDate(request.getStartDate());
        offer.setNote(request.getNote() == null || request.getNote().isBlank() ? null : request.getNote().trim());
        offer.setExpiresAt(request.getExpiresAt());
        offer.setStatus(OfferStatus.SENT);
        offer.setSentAt(now);
        offerRepository.saveAndFlush(offer);
        historyRepository.save(ApplicationStatusHistory.builder()
                .application(application).action(ApplicationHistoryAction.OFFER_SENT)
                .fromStatus(ApplicationStatus.OFFER).toStatus(ApplicationStatus.OFFER)
                .actorType(ApplicationActorType.EMPLOYER).actor(employer).build());
        eventPublisher.publishEvent(new ApplicationEvent(id, ApplicationHistoryAction.OFFER_SENT));
        return detail(application);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApplicationHistoryResponse> histories(Long id) {
        return historyRepository.findByApplication_IdOrderByCreatedAtAscIdAsc(owned(id).getId()).stream()
                .map(history -> ApplicationHistoryResponse.from(history, true, true)).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApplicationNoteResponse> notes(Long id) {
        return noteRepository.findByApplication_IdOrderByCreatedAtDescIdDesc(owned(id).getId()).stream()
                .map(ApplicationNoteResponse::from).toList();
    }

    @Override
    @Transactional
    public ApplicationNoteResponse createNote(Long id, ApplicationNoteRequest request) {
        return ApplicationNoteResponse.from(noteRepository.save(ApplicationNote.builder()
                .application(owned(id)).author(userService.getCurrentUserLogin())
                .content(request.getContent().trim()).build()));
    }

    @Override
    @Transactional
    public ApplicationNoteResponse updateNote(Long id, Long noteId, ApplicationNoteRequest request) {
        ApplicationNote note = ownedNote(id, noteId);
        note.setContent(request.getContent().trim());
        return ApplicationNoteResponse.from(noteRepository.saveAndFlush(note));
    }

    @Override
    @Transactional
    public void deleteNote(Long id, Long noteId) {
        noteRepository.delete(ownedNote(id, noteId));
    }

    private ApplicationResponse detail(Application application) {
        ApplicationOffer offer = offerRepository.findByApplication_Id(application.getId()).orElse(null);
        return ApplicationResponse.from(application).toBuilder()
                .aiAssessment(ApplicationAiAssessmentResponse.from(
                        aiAssessmentRepository.findById(application.getId()).orElse(null), true))
                .coverLetter(application.getCoverLetter())
                .rejectionReasonCode(application.getRejectionReasonCode())
                .rejectionNote(application.getRejectionNote())
                .rejectionShared(application.getStatus() == ApplicationStatus.REJECTED
                        ? application.isRejectionShared() : null)
                .withdrawReason(application.getWithdrawReason())
                .allowedNextStatuses(statusService.employerTargets(application))
                .canSendOffer(canSendOffer(application, offer))
                .offer(offer == null ? null : ApplicationOfferResponse.from(offer, Instant.now()))
                .interviewSummary(interviewSummaries(List.of(application)).get(application.getId()))
                .previousApplications(applicationRepository.findByPost_IdAndCandidate_IdAndIdNotOrderByCreatedAtDesc(
                                application.getPost().getId(), application.getCandidate().getId(), application.getId())
                        .stream().map(ApplicationResponse::from).toList())
                .histories(historyRepository.findByApplication_IdOrderByCreatedAtAscIdAsc(application.getId()).stream()
                        .map(history -> ApplicationHistoryResponse.from(history, true, true)).toList())
                .build();
    }

    private Map<Long, ApplicationInterviewSummaryResponse> interviewSummaries(List<Application> applications) {
        if (applications.isEmpty()) return Map.of();
        Map<Long, List<Interview>> byApplication = interviewRepository.findByApplication_IdInOrderByCreatedAtAscIdAsc(
                        applications.stream().map(Application::getId).toList()).stream()
                .collect(Collectors.groupingBy(interview -> interview.getApplication().getId()));
        Map<Long, ApplicationInterviewSummaryResponse> result = new HashMap<>();
        for (Application application : applications) {
            ApplicationInterviewSummaryResponse summary = ApplicationInterviewSummaryResponse.from(
                    application.getStatus(), byApplication.getOrDefault(application.getId(), List.of()));
            if (summary != null) result.put(application.getId(), summary);
        }
        return result;
    }

    private boolean canSendOffer(Application application, ApplicationOffer offer) {
        return switch (application.getStatus()) {
            case INTERVIEW -> statusService.canOffer(application);
            case OFFER -> offer == null || offer.isPending();
            default -> false;
        };
    }

    /** Ngày bắt đầu từ hôm nay (giờ Việt Nam); hạn phản hồi ở tương lai và không muộn hơn hết ngày bắt đầu. */
    private void validateOffer(SendOfferRequest request, Instant now) {
        if (request.getStartDate().isBefore(LocalDate.now(ZONE))) {
            throw new BadRequestException(ErrorMessage.APPLICATION_OFFER_START_DATE_INVALID);
        }
        Instant startDateEnd = request.getStartDate().plusDays(1).atStartOfDay(ZONE).toInstant();
        if (!request.getExpiresAt().isAfter(now) || !request.getExpiresAt().isBefore(startDateEnd)) {
            throw new BadRequestException(ErrorMessage.APPLICATION_OFFER_EXPIRES_AT_INVALID);
        }
    }

    private ApplicationNote ownedNote(Long id, Long noteId) {
        return noteRepository.findByIdAndApplication_IdAndAuthor_Id(noteId, owned(id).getId(),
                        userService.getCurrentUserLogin().getId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.APPLICATION_NOTE_NOT_FOUND));
    }

    private Application owned(Long id) {
        return applicationRepository.findByIdAndPost_Employer_Id(id, userService.getCurrentUserLogin().getId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.APPLICATION_NOT_FOUND));
    }
}
