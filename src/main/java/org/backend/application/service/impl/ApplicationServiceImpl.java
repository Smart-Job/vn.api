package org.backend.application.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.application.config.ApplicationProperties;
import org.backend.application.dto.request.ApplicationFilterRequest;
import org.backend.application.dto.request.ChangeApplicationResumeRequest;
import org.backend.application.dto.request.SubmitApplicationRequest;
import org.backend.application.dto.request.WithdrawApplicationRequest;
import org.backend.application.dto.response.ApplicationHistoryResponse;
import org.backend.application.dto.response.ApplicationResponse;
import org.backend.application.dto.response.ApplyEligibilityResponse;
import org.backend.application.entity.Application;
import org.backend.application.entity.ApplicationStatusHistory;
import org.backend.application.enums.ApplicationActorType;
import org.backend.application.enums.ApplicationHistoryAction;
import org.backend.application.enums.ApplicationStatus;
import org.backend.application.enums.ApplyIneligibleReason;
import org.backend.application.event.ApplicationEvent;
import org.backend.application.repository.ApplicationRepository;
import org.backend.application.repository.ApplicationStatusHistoryRepository;
import org.backend.application.service.ApplicationService;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.response.PageResponse;
import org.backend.post.entity.EmployerPost;
import org.backend.post.enums.PostStatus;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.resume.dto.response.ResumeSummaryResponse;
import org.backend.resume.dto.response.ResumeVersionResponse;
import org.backend.resume.entity.Resume;
import org.backend.resume.entity.ResumeVersion;
import org.backend.resume.repository.ResumeRepository;
import org.backend.resume.service.ResumeService;
import org.backend.user.entity.User;
import org.backend.user.service.UserService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class ApplicationServiceImpl implements ApplicationService {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy")
            .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final ApplicationRepository applicationRepository;
    private final ApplicationStatusHistoryRepository historyRepository;
    private final EmployerPostRepository postRepository;
    private final ResumeRepository resumeRepository;
    private final ResumeService resumeService;
    private final UserService userService;
    private final ApplicationProperties properties;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional(readOnly = true)
    public ApplyEligibilityResponse checkEligibility(Long postId) {
        User candidate = userService.getCurrentUserLogin();
        EmployerPost post = publicPost(postId);
        Application latest = latestApplication(postId, candidate.getId());
        List<Resume> resumes = resumeRepository.findByUser_IdOrderByLastModifiedAtDesc(candidate.getId()).stream()
                .filter(resume -> resume.getCurrentVersion().getHtml() != null).toList();
        ApplyIneligibleReason reason = ineligibleReason(post, latest, Instant.now());
        if (reason == null && resumes.isEmpty()) reason = ApplyIneligibleReason.NO_READY_RESUME;
        ResumeVersion prefill = resumes.stream().filter(Resume::isPrimary).findFirst()
                .or(() -> resumes.stream().findFirst()).map(Resume::getCurrentVersion).orElse(null);
        return ApplyEligibilityResponse.builder()
                .canApply(reason == null).reason(reason)
                .existingApplicationId(latest == null ? null : latest.getId())
                .reapplyAvailableAt(reason == ApplyIneligibleReason.REAPPLY_COOLDOWN ? reapplyAvailableAt(latest) : null)
                .resumes(resumes.stream().map(ResumeSummaryResponse::from).toList())
                .fullName(prefill == null || prefill.getFullName() == null ? candidate.getFullName() : prefill.getFullName())
                .email(prefill == null || prefill.getEmail() == null ? candidate.getEmail() : prefill.getEmail())
                .phone(prefill == null ? null : prefill.getPhone())
                .build();
    }

    @Override
    @Transactional
    public ApplicationResponse submit(Long postId, SubmitApplicationRequest request) {
        User candidate = userService.getCurrentUserLogin();
        EmployerPost post = publicPost(postId);
        Application latest = latestApplication(postId, candidate.getId());
        Instant now = Instant.now();
        ApplyIneligibleReason reason = ineligibleReason(post, latest, now);
        if (reason != null) {
            throw switch (reason) {
                case POST_NOT_OPEN -> new BadRequestException(ErrorMessage.APPLICATION_POST_NOT_OPEN);
                case ALREADY_HIRED -> new BadRequestException(ErrorMessage.APPLICATION_ALREADY_HIRED);
                case REAPPLY_COOLDOWN -> new BadRequestException(ErrorMessage.APPLICATION_REAPPLY_TOO_SOON,
                        DATE.format(reapplyAvailableAt(latest)));
                default -> new ConflictException(ErrorMessage.APPLICATION_ALREADY_EXISTS);
            };
        }
        ResumeVersion version = readyVersion(request.getResumeId(), candidate.getId(), request.getVersionNo());
        Application application = Application.builder()
                .post(post).candidate(candidate)
                .resumeId(request.getResumeId()).resumeVersionId(version.getId())
                .fullName(request.getFullName().trim()).email(request.getEmail().trim()).phone(request.getPhone().trim())
                .coverLetter(request.getCoverLetter() == null || request.getCoverLetter().isBlank()
                        ? null : request.getCoverLetter().trim())
                .status(ApplicationStatus.APPLIED).statusChangedAt(now).build();
        try {
            application = applicationRepository.saveAndFlush(application);
        } catch (DataIntegrityViolationException exception) {
            throw new ConflictException(ErrorMessage.APPLICATION_ALREADY_EXISTS);
        }
        saveHistory(application, ApplicationHistoryAction.SUBMITTED, null, candidate, null);
        eventPublisher.publishEvent(new ApplicationEvent(application.getId(), ApplicationHistoryAction.SUBMITTED));
        return detail(application);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ApplicationResponse> search(ApplicationFilterRequest request) {
        ApplicationFilterRequest filter = request == null ? new ApplicationFilterRequest() : request;
        filter.setCandidateId(userService.getCurrentUserLogin().getId());
        return PageResponse.from(applicationRepository.findAll(filter.toSpecification(), filter.toPageable())
                .map(ApplicationResponse::from));
    }

    @Override
    @Transactional(readOnly = true)
    public ApplicationResponse get(Long id) {
        return detail(owned(id));
    }

    @Override
    @Transactional(readOnly = true)
    public ResumeVersionResponse resume(Long id) {
        return resumeService.versionSnapshot(owned(id).getResumeVersionId());
    }

    @Override
    @Transactional
    public ApplicationResponse changeResume(Long id, ChangeApplicationResumeRequest request) {
        Application application = owned(id);
        requireVersion(application, request.getVersion());
        if (application.getStatus() != ApplicationStatus.APPLIED || application.getEmployerViewedAt() != null) {
            throw new BadRequestException(ErrorMessage.APPLICATION_RESUME_CHANGE_NOT_ALLOWED);
        }
        ResumeVersion version = readyVersion(request.getResumeId(), application.getCandidate().getId(),
                request.getVersionNo());
        if (version.getId().equals(application.getResumeVersionId())) {
            throw new BadRequestException(ErrorMessage.APPLICATION_RESUME_UNCHANGED);
        }
        application.setResumeId(request.getResumeId());
        application.setResumeVersionId(version.getId());
        saveHistory(application, ApplicationHistoryAction.RESUME_CHANGED, application.getStatus(),
                application.getCandidate(), "v" + version.getVersionNo());
        return detail(applicationRepository.saveAndFlush(application));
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
        application.setStatus(ApplicationStatus.WITHDRAWN);
        application.setStatusChangedAt(Instant.now());
        application.setWithdrawReason(reason);
        saveHistory(application, ApplicationHistoryAction.WITHDRAWN, from, application.getCandidate(), reason);
        application = applicationRepository.saveAndFlush(application);
        eventPublisher.publishEvent(new ApplicationEvent(application.getId(), ApplicationHistoryAction.WITHDRAWN));
        return detail(application);
    }

    private ApplicationResponse detail(Application application) {
        boolean shared = application.isRejectionShared();
        boolean hasNewer = resumeRepository.findById(application.getResumeId())
                .map(resume -> !resume.getCurrentVersion().getId().equals(application.getResumeVersionId()))
                .orElse(false);
        return ApplicationResponse.from(application).toBuilder()
                .coverLetter(application.getCoverLetter())
                .rejectionReasonCode(shared ? application.getRejectionReasonCode() : null)
                .rejectionNote(shared ? application.getRejectionNote() : null)
                .withdrawReason(application.getWithdrawReason())
                .reapplyAvailableAt(application.getStatus() == ApplicationStatus.REJECTED
                        ? reapplyAvailableAt(application) : null)
                .hasNewerResumeVersion(hasNewer)
                .canChangeResume(application.getStatus() == ApplicationStatus.APPLIED
                        && application.getEmployerViewedAt() == null)
                .canWithdraw(!application.getStatus().isTerminal())
                .histories(historyRepository.findByApplication_IdOrderByCreatedAtAscIdAsc(application.getId()).stream()
                        .map(history -> ApplicationHistoryResponse.from(history, false, shared)).toList())
                .build();
    }

    private ApplyIneligibleReason ineligibleReason(EmployerPost post, Application latest, Instant now) {
        if (!post.isOpenForApplications(now)) return ApplyIneligibleReason.POST_NOT_OPEN;
        if (latest == null || latest.getStatus() == ApplicationStatus.WITHDRAWN) return null;
        if (latest.getStatus() == ApplicationStatus.HIRED) return ApplyIneligibleReason.ALREADY_HIRED;
        if (latest.getStatus() == ApplicationStatus.REJECTED) {
            return now.isBefore(reapplyAvailableAt(latest)) ? ApplyIneligibleReason.REAPPLY_COOLDOWN : null;
        }
        return ApplyIneligibleReason.ALREADY_APPLIED;
    }

    private Instant reapplyAvailableAt(Application rejected) {
        return rejected.getStatusChangedAt().plus(properties.getReapplyCooldownDays(), ChronoUnit.DAYS);
    }

    private ResumeVersion readyVersion(Long resumeId, Long candidateId, int versionNo) {
        ResumeVersion version = resumeRepository.findByIdAndUser_Id(resumeId, candidateId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.APPLICATION_RESUME_NOT_FOUND))
                .getCurrentVersion();
        if (version.getHtml() == null) throw new BadRequestException(ErrorMessage.APPLICATION_RESUME_NOT_READY);
        if (version.getVersionNo() != versionNo) {
            throw new ConflictException(ErrorMessage.APPLICATION_RESUME_VERSION_CHANGED);
        }
        return version;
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
                .filter(post -> post.getStatus() != PostStatus.DRAFT)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.EMPLOYER_POST_NOT_FOUND));
    }

    private Application latestApplication(Long postId, Long candidateId) {
        return applicationRepository.findFirstByPost_IdAndCandidate_IdOrderByCreatedAtDesc(postId, candidateId)
                .orElse(null);
    }

    private Application owned(Long id) {
        return applicationRepository.findByIdAndCandidate_Id(id, userService.getCurrentUserLogin().getId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.APPLICATION_NOT_FOUND));
    }
}
