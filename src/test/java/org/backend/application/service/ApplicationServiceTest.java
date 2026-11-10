package org.backend.application.service;

import org.backend.application.config.ApplicationProperties;
import org.backend.application.dto.request.ApplicationFilterRequest;
import org.backend.application.dto.request.ChangeApplicationResumeRequest;
import org.backend.application.dto.request.SubmitApplicationRequest;
import org.backend.application.dto.request.UpdateApplicationStatusRequest;
import org.backend.application.entity.Application;
import org.backend.application.entity.ApplicationAiAssessment;
import org.backend.application.enums.ApplicationAiStatus;
import org.backend.application.enums.ApplicationStatus;
import org.backend.application.repository.ApplicationNoteRepository;
import org.backend.application.repository.ApplicationAiAssessmentRepository;
import org.backend.application.repository.ApplicationOfferRepository;
import org.backend.application.repository.ApplicationRepository;
import org.backend.application.repository.ApplicationStatusHistoryRepository;
import org.backend.application.enums.ApplicationActorType;
import org.backend.application.service.impl.ApplicationServiceImpl;
import org.backend.application.service.impl.ApplicationStatusServiceImpl;
import org.backend.application.service.impl.EmployerApplicationServiceImpl;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.file.entity.CommonFile;
import org.backend.file.enums.FileType;
import org.backend.company.entity.Company;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.interview.repository.InterviewFeedbackRepository;
import org.backend.interview.repository.InterviewRepository;
import org.backend.lookup.repository.LookupValueRepository;
import org.backend.post.entity.EmployerPost;
import org.backend.post.enums.PostStatus;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.resume.entity.Resume;
import org.backend.resume.entity.ResumeTemplate;
import org.backend.resume.entity.ResumeTemplateRevision;
import org.backend.resume.enums.ResumeSource;
import org.backend.resume.dto.response.ResumeContentResponse;
import org.backend.resume.repository.ResumeRepository;
import org.backend.resume.service.ResumeService;
import org.backend.user.entity.User;
import org.backend.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ApplicationServiceTest {
    @Test
    void explicitAdminHoldCannotReceiveANewApplication() {
        givenOpenPost();
        when(publication.isContentCurrent(any())).thenReturn(false);
        assertThrows(org.backend.common.exception.ResourceNotFoundException.class,
                () -> service.submit(1L, request));
        verify(applications, never()).saveAndFlush(any());
    }
    private final ApplicationRepository applications = mock(ApplicationRepository.class);
    private final ApplicationAiAssessmentRepository aiAssessments = mock(ApplicationAiAssessmentRepository.class);
    private final ApplicationStatusHistoryRepository histories = mock(ApplicationStatusHistoryRepository.class);
    private final EmployerPostRepository posts = mock(EmployerPostRepository.class);
    private final ResumeRepository resumes = mock(ResumeRepository.class);
    private final UserService users = mock(UserService.class);
    private final ResumeService resumeService = mock(ResumeService.class);
    private final ApplicationProperties properties = new ApplicationProperties();
    private final org.backend.post.service.PostPublicationPolicy publication = mock(org.backend.post.service.PostPublicationPolicy.class);
    private final ApplicationService service = new ApplicationServiceImpl(publication, applications, histories, posts, resumes,
            resumeService, users, properties, mock(ApplicationEventPublisher.class), mock(ApplicationStatusService.class),
            mock(ApplicationOfferRepository.class), mock(org.backend.post.repository.RecruitmentRoundRepository.class),
            aiAssessments);
    private final User candidate = User.builder().id(7L).fullName("A").email("a@mail.local").build();
    private final SubmitApplicationRequest request = new SubmitApplicationRequest(null, 3L, "A",
            "a@mail.local", "0912345678", null);

    @Test
    void employerTransitionsFollowPipelineAndTerminalStatusesAreClosed() {
        assertEquals(Set.of(ApplicationStatus.REVIEWING, ApplicationStatus.REJECTED),
                ApplicationStatus.APPLIED.employerTargets());
        assertEquals(Set.of(ApplicationStatus.REJECTED), ApplicationStatus.REVIEWING.employerTargets());
        // HIRED chỉ qua ứng viên chấp nhận đề nghị.
        assertEquals(Set.of(ApplicationStatus.REJECTED), ApplicationStatus.OFFER.employerTargets());
        for (ApplicationStatus status : Set.of(ApplicationStatus.HIRED, ApplicationStatus.REJECTED, ApplicationStatus.WITHDRAWN)) {
            assertTrue(status.isTerminal());
            assertTrue(status.employerTargets().isEmpty());
        }
    }

    @Test
    void submitRejectsReapplyInsideCooldownWithoutSaving() {
        givenOpenPost();
        when(applications.findFirstByPost_IdAndRecruitmentRoundAndCandidate_IdOrderByCreatedAtDesc(1L, 1, 7L)).thenReturn(Optional.of(
                Application.builder().status(ApplicationStatus.REJECTED)
                        .statusChangedAt(Instant.now().minus(13, ChronoUnit.DAYS)).build()));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> service.submit(1L, request));

        assertEquals(ErrorMessage.APPLICATION_REAPPLY_TOO_SOON, exception.getErrorMessage());
        verify(applications, never()).saveAndFlush(any());
    }

    @Test
    void submitLeavesConcurrentDuplicateToGlobalHandler() {
        givenOpenPost();
        when(applications.findFirstByPost_IdAndRecruitmentRoundAndCandidate_IdOrderByCreatedAtDesc(1L, 1, 7L)).thenReturn(Optional.of(
                Application.builder().status(ApplicationStatus.REJECTED)
                        .statusChangedAt(Instant.now().minus(15, ChronoUnit.DAYS)).build()));
        when(resumes.findByIdAndUser_Id(3L, 7L)).thenReturn(Optional.of(
                Resume.builder().id(3L).html("<div></div>").build()));
        when(applications.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate"));

        assertThrows(DataIntegrityViolationException.class, () -> service.submit(1L, request));

        verify(histories, never()).save(any());
    }

    @Test
    void submitStoresSnapshotOfTheResume() {
        givenOpenPost();
        Resume resume = Resume.builder().id(3L).html("<div></div>").build();
        when(resumes.findByIdAndUser_Id(3L, 7L)).thenReturn(Optional.of(resume));
        when(resumeService.snapshot(resume)).thenReturn("{\"html\":\"<div></div>\"}");
        when(applications.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.submit(1L, request);

        ArgumentCaptor<Application> saved = ArgumentCaptor.forClass(Application.class);
        verify(applications).saveAndFlush(saved.capture());
        assertEquals(3L, saved.getValue().getResumeId());
        assertEquals("{\"html\":\"<div></div>\"}", saved.getValue().getResumeSnapshot());
        assertEquals(3L, response.getResumeId());
        assertEquals(1, saved.getValue().getRecruitmentRound());
    }

    @Test
    void candidateSearchIncludesSummaryForOwnApplicationsOnly() {
        givenOpenPost();
        Application application = givenApplication();
        ApplicationFilterRequest filter = new ApplicationFilterRequest();
        filter.setCandidateId(999L);
        when(applications.findAll(any(org.springframework.data.jpa.domain.Specification.class),
                any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(application)));
        when(aiAssessments.findByApplicationIdIn(List.of(9L))).thenReturn(List.of(
                assessment(9L)));

        var response = service.search(filter);

        assertEquals(7L, filter.getCandidateId());
        assertEquals(84, response.getItems().getFirst().getAiAssessment().score());
        assertNull(response.getItems().getFirst().getAiAssessment().reviews());
        verify(aiAssessments).findByApplicationIdIn(List.of(9L));
    }

    @Test
    void candidateDetailIncludesCvReviewsOnlyAfterOwnershipCheck() {
        givenOpenPost();
        givenApplication();
        when(aiAssessments.findById(9L)).thenReturn(Optional.of(assessment(9L)));

        var response = service.get(9L);

        assertEquals("skills:0", response.getAiAssessment().reviews().getFirst().key());
        assertEquals("Improve Java examples", response.getAiAssessment().reviews().getFirst().suggestion());
        assertThrows(ResourceNotFoundException.class, () -> service.get(10L));
        verify(aiAssessments, never()).findById(10L);
    }

    private ApplicationAiAssessment assessment(Long applicationId) {
        return ApplicationAiAssessment.builder().applicationId(applicationId)
                .status(ApplicationAiStatus.COMPLETED).score(84).note("Good fit")
                .reviewsJson("[{\"key\":\"skills:0\",\"section\":\"SKILL\",\"title\":\"Java\","
                        + "\"score\":84,\"strengths\":\"Spring\",\"gaps\":\"Examples\","
                        + "\"suggestion\":\"Improve Java examples\"}]")
                .build();
    }

    @Test
    void closedPostRejectsNewApplication() {
        givenOpenPost();
        posts.findById(1L).orElseThrow().setStatus(PostStatus.CLOSED);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> service.submit(1L, request));

        assertEquals(ErrorMessage.APPLICATION_POST_NOT_OPEN, exception.getErrorMessage());
        verify(applications, never()).saveAndFlush(any());
    }

    @Test
    void filledRoundRejectsNewApplicationEvenIfPostIsStillActive() {
        givenOpenPost();
        posts.findById(1L).orElseThrow().setPositions(1);
        when(applications.countByPost_IdAndRecruitmentRoundAndStatus(1L, 1, ApplicationStatus.HIRED))
                .thenReturn(1L);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> service.submit(1L, request));

        assertEquals(ErrorMessage.APPLICATION_POSITIONS_FILLED, exception.getErrorMessage());
        verify(applications, never()).saveAndFlush(any());
    }

    @Test
    void oldRoundApplicationDoesNotBlockNewRound() {
        givenOpenPost();
        posts.findById(1L).orElseThrow().setRecruitmentRound(2);
        when(applications.findFirstByPost_IdAndRecruitmentRoundAndCandidate_IdOrderByCreatedAtDesc(1L, 1, 7L))
                .thenReturn(Optional.of(Application.builder().status(ApplicationStatus.HIRED).build()));
        Resume resume = Resume.builder().id(3L).build();
        when(resumes.findByIdAndUser_Id(3L, 7L)).thenReturn(Optional.of(resume));
        when(applications.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.submit(1L, request);

        assertEquals(2, response.getRecruitmentRound());
        verify(applications).findFirstByPost_IdAndRecruitmentRoundAndCandidate_IdOrderByCreatedAtDesc(1L, 2, 7L);
    }

    @Test
    void eligibilityIncludesUnsavedImportedResume() {
        givenOpenPost();
        candidate.setPhone("0912345678");
        Resume resume = Resume.builder().id(3L).title("Imported CV").resumeSource(ResumeSource.UPLOADED)
                .templateRevision(ResumeTemplateRevision.builder()
                        .template(ResumeTemplate.builder().code("basic").build()).build())
                .build();
        when(resumes.findByUser_IdOrderByLastModifiedAtDesc(7L)).thenReturn(List.of(resume));

        var eligibility = service.checkEligibility(1L);

        assertTrue(eligibility.isCanApply());
        assertNull(eligibility.getReason());
        assertEquals(3L, eligibility.getResumes().getFirst().getId());
        assertEquals("0912345678", eligibility.getPhone());
    }

    @Test
    void noResumeRemainsTheOnlyResumeRelatedEligibilityBlock() {
        givenOpenPost();
        when(resumes.findByUser_IdOrderByLastModifiedAtDesc(7L)).thenReturn(List.of());

        var eligibility = service.checkEligibility(1L);

        assertFalse(eligibility.isCanApply());
        assertEquals(org.backend.application.enums.ApplyIneligibleReason.NO_READY_RESUME, eligibility.getReason());
        assertTrue(eligibility.getResumes().isEmpty());
    }

    @Test
    void submitAcceptsResumeThatWasNeverSavedInEditor() {
        givenOpenPost();
        Resume resume = Resume.builder().id(3L).build();
        when(resumes.findByIdAndUser_Id(3L, 7L)).thenReturn(Optional.of(resume));
        when(resumeService.snapshot(resume)).thenReturn("{\"templateRevisionId\":3,\"html\":null}");
        when(applications.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.submit(1L, request);

        assertEquals(3L, response.getResumeId());
        ArgumentCaptor<Application> saved = ArgumentCaptor.forClass(Application.class);
        verify(applications).saveAndFlush(saved.capture());
        assertEquals("{\"templateRevisionId\":3,\"html\":null}", saved.getValue().getResumeSnapshot());
    }

    @Test
    void changeResumeTakesAFreshSnapshotEvenForTheSameResume() {
        givenOpenPost();
        Application application = givenApplication();
        Resume resume = Resume.builder().id(3L).html("<div>edited</div>").build();
        when(resumes.findByIdAndUser_Id(3L, 7L)).thenReturn(Optional.of(resume));
        when(resumeService.snapshot(resume)).thenReturn("{\"html\":\"<div>edited</div>\"}");
        when(applications.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.changeResume(application.getId(), new ChangeApplicationResumeRequest(3L, 0L));

        assertEquals("{\"html\":\"<div>edited</div>\"}", application.getResumeSnapshot());
        verify(histories).save(any());
    }

    @Test
    void employerSourceFileUsesSubmittedSnapshotAndApplicationOwnership() {
        EmployerApplicationServiceImpl employerService = employerService();
        when(users.getCurrentUserLogin()).thenReturn(User.builder().id(4L).build());
        Application application = Application.builder().id(9L).candidate(candidate)
                .resumeSnapshot("submitted-snapshot").build();
        when(applications.findByIdAndPost_Employer_Id(9L, 4L)).thenReturn(Optional.of(application));
        CommonFile source = CommonFile.builder().id(55L).ownerUserId(7L)
                .type(FileType.RESUME_SOURCE).fileName("submitted.pdf").build();
        when(resumeService.sourceFile("submitted-snapshot")).thenReturn(source);
        when(resumeService.renderSnapshot("submitted-snapshot"))
                .thenReturn(ResumeContentResponse.builder().resumeSource(ResumeSource.UPLOADED).build());

        assertEquals(source, employerService.sourceFile(9L));
        assertTrue(employerService.resume(9L).getSourceFile().getFilePath()
                .endsWith("/api/v1/employer/applications/9/resume/source-file"));

        source.setOwnerUserId(8L);
        assertThrows(ResourceNotFoundException.class, () -> employerService.sourceFile(9L));
        assertNull(employerService.resume(9L).getSourceFile());

        when(users.getCurrentUserLogin()).thenReturn(User.builder().id(5L).build());
        assertThrows(ResourceNotFoundException.class, () -> employerService.sourceFile(9L));
    }

    @Test
    void oldApplicationWithoutSourceFileReturnsNotFound() {
        EmployerApplicationServiceImpl employerService = employerService();
        when(users.getCurrentUserLogin()).thenReturn(User.builder().id(4L).build());
        when(applications.findByIdAndPost_Employer_Id(9L, 4L)).thenReturn(Optional.of(
                Application.builder().id(9L).candidate(candidate).resumeSnapshot("old-snapshot").build()));
        assertThrows(ResourceNotFoundException.class, () -> employerService.sourceFile(9L));
    }

    @Test
    void employerCannotSkipPipelineSteps() {
        EmployerApplicationServiceImpl employerService = employerService();
        when(users.getCurrentUserLogin()).thenReturn(User.builder().id(4L).build());
        when(applications.findByIdAndPost_Employer_Id(9L, 4L)).thenReturn(Optional.of(
                Application.builder().id(9L).status(ApplicationStatus.REVIEWING).version(2L).build()));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> employerService.updateStatus(9L,
                new UpdateApplicationStatusRequest(ApplicationStatus.HIRED, null, null, false, 2L)));

        assertEquals(ErrorMessage.APPLICATION_INVALID_STATUS_TRANSITION, exception.getErrorMessage());
        verify(histories, never()).save(any());
    }

    @Test
    void employerCannotMoveApplicationToInterviewWithoutScheduling() {
        EmployerApplicationServiceImpl employerService = employerService();
        when(users.getCurrentUserLogin()).thenReturn(User.builder().id(4L).build());
        when(applications.findByIdAndPost_Employer_Id(9L, 4L)).thenReturn(Optional.of(
                Application.builder().id(9L).status(ApplicationStatus.REVIEWING).version(2L).build()));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> employerService.updateStatus(9L,
                new UpdateApplicationStatusRequest(ApplicationStatus.INTERVIEW, null, null, false, 2L)));

        assertEquals(ErrorMessage.APPLICATION_INVALID_STATUS_TRANSITION, exception.getErrorMessage());
    }

    @Test
    void offerIsBlockedWhileAnInterviewIsOpen() {
        InterviewRepository interviews = mock(InterviewRepository.class);
        ApplicationStatusService statusService = new ApplicationStatusServiceImpl(applications, histories,
                mock(LookupValueRepository.class), interviews, mock(ApplicationEventPublisher.class),
                mock(InterviewFeedbackRepository.class), mock(ApplicationOfferRepository.class));
        Application application = Application.builder().id(9L).status(ApplicationStatus.INTERVIEW).version(2L).build();
        when(interviews.existsOpenByApplicationId(9L)).thenReturn(true);

        ConflictException exception = assertThrows(ConflictException.class, () -> statusService.change(application,
                ApplicationStatus.OFFER, ApplicationActorType.EMPLOYER, null, null, null, false, true));

        assertEquals(ErrorMessage.APPLICATION_HAS_OPEN_INTERVIEW, exception.getErrorMessage());
        assertEquals(ApplicationStatus.INTERVIEW, application.getStatus());
        verify(histories, never()).save(any());
    }

    private EmployerApplicationServiceImpl employerService() {
        return new EmployerApplicationServiceImpl(applications, histories, mock(ApplicationNoteRepository.class),
                mock(ApplicationStatusService.class), mock(InterviewRepository.class),
                resumeService, users,
                mock(ApplicationEventPublisher.class), mock(ApplicationOfferRepository.class),
                mock(org.backend.application.repository.ApplicationAiAssessmentRepository.class));
    }

    private Application givenApplication() {
        Application application = Application.builder().id(9L).candidate(candidate)
                .post(posts.findById(1L).orElseThrow()).status(ApplicationStatus.APPLIED)
                .resumeId(3L).resumeSnapshot("{}").version(0L).build();
        when(applications.findByIdAndCandidate_Id(9L, 7L)).thenReturn(Optional.of(application));
        return application;
    }

    private void givenOpenPost() {
        when(users.getCurrentUserLogin()).thenReturn(candidate);
        when(publication.isContentCurrent(any())).thenReturn(true);
        when(publication.lockPost(1L)).thenAnswer(i -> posts.findById(1L).orElseThrow());
        when(posts.findById(1L)).thenReturn(Optional.of(EmployerPost.builder().id(1L).status(PostStatus.ACTIVE)
                .recruitmentRound(1)
                .company(Company.builder().verificationStatus(CompanyVerificationStatus.VERIFIED).build()).build()));
    }
}
