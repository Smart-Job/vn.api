package org.backend.application.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.application.config.ApplicationProperties;
import org.backend.application.dto.request.ApplicationFilterRequest;
import org.backend.application.dto.request.ChangeApplicationResumeRequest;
import org.backend.application.dto.request.RespondOfferRequest;
import org.backend.application.dto.request.SubmitApplicationRequest;
import org.backend.application.dto.request.WithdrawApplicationRequest;
import org.backend.application.dto.response.ApplicationHistoryResponse;
import org.backend.application.dto.response.ApplicationAiAssessmentResponse;
import org.backend.application.dto.response.ApplicationOfferResponse;
import org.backend.application.dto.response.ApplicationResponse;
import org.backend.application.dto.response.ApplyEligibilityResponse;
import org.backend.application.entity.Application;
import org.backend.application.entity.ApplicationOffer;
import org.backend.application.entity.ApplicationStatusHistory;
import org.backend.application.enums.ApplicationActorType;
import org.backend.application.enums.ApplicationHistoryAction;
import org.backend.application.enums.ApplicationStatus;
import org.backend.application.enums.ApplyIneligibleReason;
import org.backend.application.event.ApplicationEvent;
import org.backend.application.repository.ApplicationOfferRepository;
import org.backend.application.repository.ApplicationAiAssessmentRepository;
import org.backend.application.repository.ApplicationRepository;
import org.backend.application.repository.ApplicationStatusHistoryRepository;
import org.backend.application.service.ApplicationService;
import org.backend.application.service.ApplicationStatusService;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.cache.CacheConfig;
import org.backend.common.response.PageResponse;
import org.backend.post.entity.EmployerPost;
import org.backend.post.enums.PostStatus;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.post.repository.RecruitmentRoundRepository;
import org.backend.post.service.PostPublicationPolicy;
import org.backend.resume.dto.response.ResumeSummaryResponse;
import org.backend.resume.dto.response.ResumeContentResponse;
import org.backend.resume.entity.Resume;
import org.backend.resume.repository.ResumeRepository;
import org.backend.resume.service.ResumeService;
import org.backend.user.entity.User;
import org.backend.user.service.UserService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ApplicationServiceImpl implements ApplicationService {
    private static final String DECLINED_OFFER_REASON = "CANDIDATE_DECLINED_OFFER";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy")
            .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final PostPublicationPolicy publication;
    private final ApplicationRepository applicationRepository;
    private final ApplicationStatusHistoryRepository historyRepository;
    private final EmployerPostRepository postRepository;
    private final ResumeRepository resumeRepository;
    private final ResumeService resumeService;
    private final UserService userService;
    private final ApplicationProperties properties;
    private final ApplicationEventPublisher eventPublisher;
    private final ApplicationStatusService statusService;
    private final ApplicationOfferRepository offerRepository;
    private final RecruitmentRoundRepository recruitmentRoundRepository;
    private final ApplicationAiAssessmentRepository aiAssessmentRepository;

    @Override
    @Transactional(readOnly = true)
    public ApplyEligibilityResponse checkEligibility(Long postId) {
        User candidate = userService.getCurrentUserLogin();
        EmployerPost post = publicPost(postId);
        Application latest = latestApplication(postId, post.getRecruitmentRound(), candidate.getId());
        List<Resume> resumes = resumeRepository.findByUser_IdOrderByLastModifiedAtDesc(candidate.getId());
        ApplyIneligibleReason reason = ineligibleReason(post, latest, Instant.now());
        if (reason == null && resumes.isEmpty()) reason = ApplyIneligibleReason.NO_READY_RESUME;
        Resume prefill = resumes.stream().filter(Resume::isPrimary).findFirst()
                .or(() -> resumes.stream().findFirst()).orElse(null);
        return ApplyEligibilityResponse.builder()
                .canApply(reason == null).reason(reason).recruitmentRound(post.getRecruitmentRound())
                .existingApplicationId(latest == null ? null : latest.getId())
                .reapplyAvailableAt(reason == ApplyIneligibleReason.REAPPLY_COOLDOWN ? reapplyAvailableAt(Objects.requireNonNull(latest)) : null)
                .resumes(resumes.stream().map(ResumeSummaryResponse::from).toList())
                .fullName(prefill == null || prefill.getFullName() == null ? candidate.getFullName() : prefill.getFullName())
                .email(prefill == null || prefill.getEmail() == null ? candidate.getEmail() : prefill.getEmail())
                .phone(prefill == null || prefill.getPhone() == null || prefill.getPhone().isBlank()
                        ? candidate.getPhone() : prefill.getPhone())
                .build();
    }

    @Override
    @Transactional
    public ApplicationResponse submit(Long postId, SubmitApplicationRequest request) {
        User candidate = userService.getCurrentUserLogin();
        EmployerPost post = publication.lockPost(postId);
        if (!post.isPubliclyVisible(Instant.now()) || !publication.isContentCurrent(post)) throw new ResourceNotFoundException(ErrorMessage.EMPLOYER_POST_NOT_FOUND);
        Application latest = latestApplication(postId, post.getRecruitmentRound(), candidate.getId());
        Instant now = Instant.now();
        ApplyIneligibleReason reason = ineligibleReason(post, latest, now);
        if (reason != null) {
            throw switch (reason) {
                case POST_NOT_OPEN -> new BadRequestException(ErrorMessage.APPLICATION_POST_NOT_OPEN);
                case POSITIONS_FILLED -> new BadRequestException(ErrorMessage.APPLICATION_POSITIONS_FILLED);
                case ALREADY_HIRED -> new BadRequestException(ErrorMessage.APPLICATION_ALREADY_HIRED);
                case REAPPLY_COOLDOWN -> new BadRequestException(ErrorMessage.APPLICATION_REAPPLY_TOO_SOON,
                        DATE.format(reapplyAvailableAt(latest)));
                default -> new ConflictException(ErrorMessage.APPLICATION_ALREADY_EXISTS);
            };
        }
        Resume resume = ownedResume(request.getResumeId(), candidate.getId());
        Application application = Application.builder()
                .post(post).candidate(candidate)
                .recruitmentRound(post.getRecruitmentRound())
                .resumeId(resume.getId())
                .resumeSnapshot(resumeService.snapshot(resume))
                .fullName(request.getFullName().trim()).email(request.getEmail().trim()).phone(request.getPhone().trim())
                .coverLetter(request.getCoverLetter() == null || request.getCoverLetter().isBlank()
                        ? null : request.getCoverLetter().trim())
                .status(ApplicationStatus.APPLIED).statusChangedAt(now).build();
        application = applicationRepository.saveAndFlush(application);
        saveHistory(application, ApplicationHistoryAction.SUBMITTED, null, candidate, null);
        eventPublisher.publishEvent(new ApplicationEvent(application.getId(), ApplicationHistoryAction.SUBMITTED));
        return detail(application);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ApplicationResponse> search(ApplicationFilterRequest request) {
        ApplicationFilterRequest filter = request == null ? new ApplicationFilterRequest() : request;
        filter.setCandidateId(userService.getCurrentUserLogin().getId());
        Page<Application> page = applicationRepository.findAll(filter.toSpecification(), filter.toPageable());
        Map<Long, ApplicationAiAssessmentResponse> assessments = page.isEmpty() ? Map.of()
                : aiAssessmentRepository.findByApplicationIdIn(page.getContent().stream().map(Application::getId).toList())
                .stream().collect(Collectors.toMap(a -> a.getApplicationId(),
                        a -> ApplicationAiAssessmentResponse.from(a, false)));
        return PageResponse.from(page.map(application -> ApplicationResponse.from(application).toBuilder()
                .aiAssessment(assessments.get(application.getId())).build()));
    }

    @Override
    @Transactional(readOnly = true)
    public ApplicationResponse get(Long id) {
        return detail(owned(id));
    }

    @Override
    @Transactional(readOnly = true)
    public ResumeContentResponse resume(Long id) {
        return resumeService.renderSnapshot(owned(id).getResumeSnapshot());
    }

    @Override
    @Transactional
    public ApplicationResponse changeResume(Long id, ChangeApplicationResumeRequest request) {
        Application application = owned(id);
        requireVersion(application, request.getVersion());
        if (application.getStatus() != ApplicationStatus.APPLIED || application.getEmployerViewedAt() != null) {
            throw new BadRequestException(ErrorMessage.APPLICATION_RESUME_CHANGE_NOT_ALLOWED);
        }
        Resume resume = ownedResume(request.getResumeId(), application.getCandidate().getId());
        application.setResumeId(resume.getId());
        application.setResumeSnapshot(resumeService.snapshot(resume));
        saveHistory(application, ApplicationHistoryAction.RESUME_CHANGED, application.getStatus(),
                application.getCandidate(), null);
        application = applicationRepository.saveAndFlush(application);
        eventPublisher.publishEvent(new ApplicationEvent(application.getId(), ApplicationHistoryAction.RESUME_CHANGED));
        return detail(application);
    }

    @Override
    @Transactional
    public ApplicationResponse withdraw(Long id, WithdrawApplicationRequest request) {
        Application application = owned(id);
        requireVersion(application, request.getVersion());
        if (application.getStatus().isTerminal()) {
            throw new BadRequestException(ErrorMessage.APPLICATION_WITHDRAW_NOT_ALLOWED);
        }
        ApplicationStatus from = application.getStatus();
        String reason = request.getWithdrawReason() == null || request.getWithdrawReason().isBlank()
                ? null : request.getWithdrawReason().trim();
        if (from == ApplicationStatus.OFFER) {
            statusService.closePendingOffer(application, ApplicationStatus.WITHDRAWN, ApplicationActorType.CANDIDATE, reason);
        }
        application.setStatus(ApplicationStatus.WITHDRAWN);
        application.setStatusChangedAt(Instant.now());
        application.setWithdrawReason(reason);
        saveHistory(application, ApplicationHistoryAction.WITHDRAWN, from, application.getCandidate(), reason);
        application = applicationRepository.saveAndFlush(application);
        eventPublisher.publishEvent(new ApplicationEvent(application.getId(), ApplicationHistoryAction.WITHDRAWN));
        return detail(application);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_POST_SEARCH, CacheConfig.PUBLIC_POST_DETAIL,
            CacheConfig.HOME_SUMMARY, CacheConfig.HOME_AI_MATCH}, allEntries = true)
    public ApplicationResponse acceptOffer(Long id, RespondOfferRequest request) {
        Application application = owned(id);
        EmployerPost post = publication.lockPost(application.getPost().getId());
        ApplicationOffer offer = pendingOffer(application, request.getOfferVersion());
        if (offer.isExpired(Instant.now())) throw new BadRequestException(ErrorMessage.APPLICATION_OFFER_EXPIRED);
        application = statusService.change(application, ApplicationStatus.HIRED, ApplicationActorType.CANDIDATE,
                application.getCandidate(), null, null, false, false);
        boolean currentRound = Objects.equals(application.getRecruitmentRound(), post.getRecruitmentRound());
        Integer positions = post.getPositions();
        boolean filled = currentRound && positions != null
                && applicationRepository.countByPost_IdAndRecruitmentRoundAndStatus(
                        post.getId(), post.getRecruitmentRound(), ApplicationStatus.HIRED) >= positions;
        if (filled && post.getStatus() == PostStatus.ACTIVE) {
            post.setStatus(PostStatus.CLOSED);
            recruitmentRoundRepository.findByPost_IdAndNumber(post.getId(), post.getRecruitmentRound())
                    .ifPresent(round -> {
                        round.setClosedAt(Instant.now());
                        round.setCloseReason("FILLED");
                    });
            postRepository.save(post);
        }
        eventPublisher.publishEvent(new ApplicationEvent(id, ApplicationHistoryAction.OFFER_ACCEPTED));
        return detail(application).toBuilder().positionsFilled(filled).build();
    }

    @Override
    @Transactional
    public ApplicationResponse declineOffer(Long id, RespondOfferRequest request) {
        Application application = owned(id);
        pendingOffer(application, request.getOfferVersion());
        String reason = request.getReason() == null || request.getReason().isBlank() ? null : request.getReason().trim();
        // Không phát STATUS_CHANGED: email "hồ sơ chưa phù hợp" không đúng khi chính ứng viên từ chối.
        application = statusService.change(application, ApplicationStatus.REJECTED, ApplicationActorType.CANDIDATE,
                application.getCandidate(), DECLINED_OFFER_REASON, reason, true, false);
        eventPublisher.publishEvent(new ApplicationEvent(id, ApplicationHistoryAction.OFFER_DECLINED));
        return detail(application);
    }

    private ApplicationOffer pendingOffer(Application application, Long offerVersion) {
        ApplicationOffer offer = offerRepository.findByApplication_Id(application.getId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.APPLICATION_OFFER_NOT_FOUND));
        if (application.getStatus() != ApplicationStatus.OFFER || !offer.isPending()) {
            throw new BadRequestException(ErrorMessage.APPLICATION_OFFER_NOT_PENDING);
        }
        if (!Objects.equals(offer.getVersion(), offerVersion)) {
            throw new ConflictException(ErrorMessage.APPLICATION_OFFER_MODIFIED);
        }
        return offer;
    }

    private ApplicationResponse detail(Application application) {
        boolean shared = application.isRejectionShared();
        Instant now = Instant.now();
        ApplicationOffer offer = offerRepository.findByApplication_Id(application.getId()).orElse(null);
        return ApplicationResponse.from(application).toBuilder()
                .aiAssessment(ApplicationAiAssessmentResponse.from(
                        aiAssessmentRepository.findById(application.getId()).orElse(null), true))
                .coverLetter(application.getCoverLetter())
                .rejectionReasonCode(shared ? application.getRejectionReasonCode() : null)
                .rejectionNote(shared ? application.getRejectionNote() : null)
                .withdrawReason(application.getWithdrawReason())
                .reapplyAvailableAt(application.getStatus() == ApplicationStatus.REJECTED
                        ? reapplyAvailableAt(application) : null)
                .canChangeResume(application.getStatus() == ApplicationStatus.APPLIED
                        && application.getEmployerViewedAt() == null)
                .canWithdraw(!application.getStatus().isTerminal())
                .offer(offer == null ? null : ApplicationOfferResponse.from(offer, now))
                .canRespondOffer(application.getStatus() == ApplicationStatus.OFFER && offer != null
                        && offer.isPending() && !offer.isExpired(now))
                .histories(historyRepository.findByApplication_IdOrderByCreatedAtAscIdAsc(application.getId()).stream()
                        .map(history -> ApplicationHistoryResponse.from(history, false, shared)).toList())
                .build();
    }

    private ApplyIneligibleReason ineligibleReason(EmployerPost post, Application latest, Instant now) {
        if (latest != null && latest.getStatus() == ApplicationStatus.HIRED) return ApplyIneligibleReason.ALREADY_HIRED;
        if (latest != null && latest.getStatus() != ApplicationStatus.WITHDRAWN
                && latest.getStatus() != ApplicationStatus.REJECTED) return ApplyIneligibleReason.ALREADY_APPLIED;
        if (post.getRecruitmentRound() != null && post.getRecruitmentRound() > 0
                && post.getPositions() != null
                && applicationRepository.countByPost_IdAndRecruitmentRoundAndStatus(
                        post.getId(), post.getRecruitmentRound(), ApplicationStatus.HIRED) >= post.getPositions()) {
            return ApplyIneligibleReason.POSITIONS_FILLED;
        }
        if (!post.isOpenForApplications(now)) return ApplyIneligibleReason.POST_NOT_OPEN;
        if (latest == null || latest.getStatus() == ApplicationStatus.WITHDRAWN) return null;
        if (latest.getStatus() == ApplicationStatus.REJECTED) {
            return now.isBefore(reapplyAvailableAt(latest)) ? ApplyIneligibleReason.REAPPLY_COOLDOWN : null;
        }
        return null;
    }

    private Instant reapplyAvailableAt(Application rejected) {
        return rejected.getStatusChangedAt().plus(properties.getReapplyCooldownDays(), ChronoUnit.DAYS);
    }

    private Resume ownedResume(Long resumeId, Long candidateId) {
        return resumeRepository.findByIdAndUser_Id(resumeId, candidateId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.APPLICATION_RESUME_NOT_FOUND));
    }

    private void saveHistory(Application application, ApplicationHistoryAction action, ApplicationStatus from,
                             User actor, String note) {
        historyRepository.save(ApplicationStatusHistory.builder()
                .application(application).action(action).fromStatus(from).toStatus(application.getStatus())
                .actorType(ApplicationActorType.CANDIDATE).actor(actor).note(note).build());
    }

    private void requireVersion(Application application, Long version) {
        if (!Objects.equals(application.getVersion(), version)) {
            throw new ConflictException(ErrorMessage.APPLICATION_MODIFIED);
        }
    }

    private EmployerPost publicPost(Long postId) {
        return postRepository.findById(postId)
                .filter(post -> post.isPubliclyVisible(Instant.now()) && publication.isContentCurrent(post))
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.EMPLOYER_POST_NOT_FOUND));
    }

    private Application latestApplication(Long postId, Integer recruitmentRound, Long candidateId) {
        return applicationRepository.findFirstByPost_IdAndRecruitmentRoundAndCandidate_IdOrderByCreatedAtDesc(
                        postId, recruitmentRound, candidateId)
                .orElse(null);
    }

    private Application owned(Long id) {
        return applicationRepository.findByIdAndCandidate_Id(id, userService.getCurrentUserLogin().getId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.APPLICATION_NOT_FOUND));
    }
}
