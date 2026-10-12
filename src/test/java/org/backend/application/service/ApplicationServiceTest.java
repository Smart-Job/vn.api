package org.backend.application.service;

import org.backend.application.config.ApplicationProperties;
import org.backend.application.dto.request.ChangeApplicationResumeRequest;
import org.backend.application.dto.request.SubmitApplicationRequest;
import org.backend.application.dto.request.UpdateApplicationStatusRequest;
import org.backend.application.entity.Application;
import org.backend.application.enums.ApplicationStatus;
import org.backend.application.repository.ApplicationNoteRepository;
import org.backend.application.repository.ApplicationRepository;
import org.backend.application.repository.ApplicationStatusHistoryRepository;
import org.backend.application.service.impl.ApplicationServiceImpl;
import org.backend.application.service.impl.EmployerApplicationServiceImpl;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.company.entity.Company;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.lookup.repository.LookupValueRepository;
import org.backend.post.entity.EmployerPost;
import org.backend.post.enums.PostStatus;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.resume.entity.Resume;
import org.backend.resume.repository.ResumeRepository;
import org.backend.resume.service.ResumeService;
import org.backend.user.entity.User;
import org.backend.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ApplicationServiceTest {
    private final ApplicationRepository applications = mock(ApplicationRepository.class);
    private final ApplicationStatusHistoryRepository histories = mock(ApplicationStatusHistoryRepository.class);
    private final EmployerPostRepository posts = mock(EmployerPostRepository.class);
    private final ResumeRepository resumes = mock(ResumeRepository.class);
    private final UserService users = mock(UserService.class);
    private final ResumeService resumeService = mock(ResumeService.class);
    private final ApplicationProperties properties = new ApplicationProperties();
    private final ApplicationService service = new ApplicationServiceImpl(applications, histories, posts, resumes,
            resumeService, users, properties, mock(ApplicationEventPublisher.class));
    private final User candidate = User.builder().id(7L).fullName("A").email("a@mail.local").build();
    private final SubmitApplicationRequest request = new SubmitApplicationRequest(null, 3L, 2, "A",
            "a@mail.local", "0912345678", null);

    @Test
    void employerTransitionsFollowPipelineAndTerminalStatusesAreClosed() {
        assertEquals(Set.of(ApplicationStatus.REVIEWING, ApplicationStatus.INTERVIEW, ApplicationStatus.REJECTED),
                ApplicationStatus.APPLIED.employerTargets());
        assertEquals(Set.of(ApplicationStatus.HIRED, ApplicationStatus.REJECTED), ApplicationStatus.OFFER.employerTargets());
        for (ApplicationStatus status : Set.of(ApplicationStatus.HIRED, ApplicationStatus.REJECTED, ApplicationStatus.WITHDRAWN)) {
            assertTrue(status.isTerminal());
            assertTrue(status.employerTargets().isEmpty());
        }
    }

    @Test
    void submitRejectsReapplyInsideCooldownWithoutSaving() {
        givenOpenPost();
        when(applications.findFirstByPost_IdAndCandidate_IdOrderByCreatedAtDesc(1L, 7L)).thenReturn(Optional.of(
                Application.builder().status(ApplicationStatus.REJECTED)
                        .statusChangedAt(Instant.now().minus(13, ChronoUnit.DAYS)).build()));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> service.submit(1L, request));

        assertEquals(ErrorMessage.APPLICATION_REAPPLY_TOO_SOON, exception.getErrorMessage());
        verify(applications, never()).saveAndFlush(any());
    }

    @Test
    void submitMapsConcurrentDuplicateToConflict() {
        givenOpenPost();
        when(applications.findFirstByPost_IdAndCandidate_IdOrderByCreatedAtDesc(1L, 7L)).thenReturn(Optional.of(
                Application.builder().status(ApplicationStatus.REJECTED)
                        .statusChangedAt(Instant.now().minus(15, ChronoUnit.DAYS)).build()));
        when(resumes.findByIdAndUser_Id(3L, 7L)).thenReturn(Optional.of(
                Resume.builder().id(3L).versionNo(2).html("<div></div>").build()));
        when(applications.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate"));

        ConflictException exception = assertThrows(ConflictException.class, () -> service.submit(1L, request));

        assertEquals(ErrorMessage.APPLICATION_ALREADY_EXISTS, exception.getErrorMessage());
        verify(histories, never()).save(any());
    }

    @Test
    void submitStoresSnapshotOfTheResumeVersionTheCandidateReviewed() {
        givenOpenPost();
        Resume resume = Resume.builder().id(3L).versionNo(2).html("<div></div>").build();
        when(resumes.findByIdAndUser_Id(3L, 7L)).thenReturn(Optional.of(resume));
        when(resumeService.snapshot(resume)).thenReturn("{\"versionNo\":2}");
        when(applications.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.submit(1L, request);

        ArgumentCaptor<Application> saved = ArgumentCaptor.forClass(Application.class);
        verify(applications).saveAndFlush(saved.capture());
        assertEquals(3L, saved.getValue().getResumeId());
        assertEquals(2, saved.getValue().getResumeVersionNo());
        assertEquals("{\"versionNo\":2}", saved.getValue().getResumeSnapshot());
        assertEquals(2, response.getResumeVersionNo());
        assertFalse(response.getHasNewerResumeVersion());
    }

    @Test
    void submitRejectsResumeSavedAfterCandidateOpenedTheForm() {
        givenOpenPost();
        when(resumes.findByIdAndUser_Id(3L, 7L)).thenReturn(Optional.of(
                Resume.builder().id(3L).versionNo(3).html("<div></div>").build()));

        ConflictException exception = assertThrows(ConflictException.class, () -> service.submit(1L, request));

        assertEquals(ErrorMessage.APPLICATION_RESUME_VERSION_CHANGED, exception.getErrorMessage());
        verify(applications, never()).saveAndFlush(any());
    }

    @Test
    void detailFlagsNewerResumeAfterCandidateSavesAgain() {
        givenOpenPost();
        Application application = givenApplication();
        when(resumes.findById(3L)).thenReturn(Optional.of(Resume.builder().id(3L).versionNo(3).build()));

        assertTrue(service.get(application.getId()).getHasNewerResumeVersion());
    }

    @Test
    void changeResumeRejectsTheSameResumeVersion() {
        givenOpenPost();
        Application application = givenApplication();
        when(resumes.findByIdAndUser_Id(3L, 7L)).thenReturn(Optional.of(
                Resume.builder().id(3L).versionNo(2).html("<div></div>").build()));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> service.changeResume(
                application.getId(), new ChangeApplicationResumeRequest(3L, 2, 0L)));

        assertEquals(ErrorMessage.APPLICATION_RESUME_UNCHANGED, exception.getErrorMessage());
        verify(resumeService, never()).snapshot(any());
    }

    @Test
    void employerCannotSkipPipelineSteps() {
        EmployerApplicationServiceImpl employerService = new EmployerApplicationServiceImpl(applications, histories,
                mock(ApplicationNoteRepository.class), mock(LookupValueRepository.class), mock(ResumeService.class),
                users, mock(ApplicationEventPublisher.class));
        when(users.getCurrentUserLogin()).thenReturn(User.builder().id(4L).build());
        when(applications.findByIdAndPost_Employer_Id(9L, 4L)).thenReturn(Optional.of(
                Application.builder().id(9L).status(ApplicationStatus.REVIEWING).version(2L).build()));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> employerService.updateStatus(9L,
                new UpdateApplicationStatusRequest(ApplicationStatus.HIRED, null, null, false, 2L)));

        assertEquals(ErrorMessage.APPLICATION_INVALID_STATUS_TRANSITION, exception.getErrorMessage());
        verify(histories, never()).save(any());
    }

    private Application givenApplication() {
        Application application = Application.builder().id(9L).candidate(candidate)
                .post(posts.findById(1L).orElseThrow()).status(ApplicationStatus.APPLIED)
                .resumeId(3L).resumeVersionNo(2).resumeSnapshot("{}").version(0L).build();
        when(applications.findByIdAndCandidate_Id(9L, 7L)).thenReturn(Optional.of(application));
        return application;
    }

    private void givenOpenPost() {
        when(users.getCurrentUserLogin()).thenReturn(candidate);
        when(posts.findById(1L)).thenReturn(Optional.of(EmployerPost.builder().id(1L).status(PostStatus.ACTIVE)
                .company(Company.builder().verificationStatus(CompanyVerificationStatus.VERIFIED).build()).build()));
    }
}
