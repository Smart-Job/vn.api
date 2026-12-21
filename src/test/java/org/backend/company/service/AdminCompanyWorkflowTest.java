package org.backend.company.service;

import org.backend.audit.AdminAuditService;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ConflictException;
import org.backend.company.dto.request.ApproveCompanyVerificationRequest;
import org.backend.company.dto.request.RejectCompanyVerificationRequest;
import org.backend.company.dto.request.admin.AdminUpdateCompanyVerificationStatusRequest;
import org.backend.company.entity.Company;
import org.backend.company.entity.CompanyVerificationHistory;
import org.backend.company.entity.CompanyVerificationRequest;
import org.backend.company.enums.CompanyVerificationRequestStatus;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.company.permissions.CompanyPermission;
import org.backend.company.repository.*;
import org.backend.company.service.impl.CompanyServiceImpl;
import org.backend.file.entity.CommonFile;
import org.backend.file.enums.FileType;
import org.backend.file.repository.CommonFileRepository;
import org.backend.lookup.constant.LookupTypes;
import org.backend.lookup.entity.LookupValue;
import org.backend.lookup.repository.LookupValueRepository;
import org.backend.role.service.AdminAccessPolicy;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminCompanyWorkflowTest {
    @Test void verificationQueueUsesOneMetadataBatchAndPreservesPageAndReviewerFields() {
        var second = CompanyVerificationRequest.builder().id(6L).company(company).build();
        var pageable = org.springframework.data.domain.PageRequest.of(1, 2);
        when(requests.findAll(any(org.springframework.data.jpa.domain.Specification.class), eq(pageable)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(java.util.List.of(dossier, second), pageable, 6));
        when(projection.requests(java.util.List.of(5L, 6L))).thenReturn(java.util.Map.of(
                5L, new CompanyAdminProjection.RequestMetadata(105L, 21L, "Reviewer A", "First note"),
                6L, new CompanyAdminProjection.RequestMetadata(106L, null, null, null)));

        var response = service.getAdminVerificationRequests(CompanyVerificationRequestStatus.PENDING, null, null, pageable);

        assertEquals(1, response.getPage());
        assertEquals(6L, response.getTotalItems());
        assertEquals(java.util.List.of(5L, 6L), response.getItems().stream().map(r -> r.getId()).toList());
        assertEquals(105L, response.getItems().getFirst().getVersion());
        assertEquals("Reviewer A", response.getItems().getFirst().getReviewerName());
        assertEquals("First note", response.getItems().getFirst().getNote());
        assertEquals(106L, response.getItems().getLast().getVersion());
        verify(projection).requests(java.util.List.of(5L, 6L));
        verify(projection, never()).request(anyLong());
    }

    @Test void detailReturnsFileIdsNeededToPreserveExistingImagesDuringProfileEdit() {
        var images = new java.util.ArrayList<Long>(java.util.List.of(41L, 42L));
        var entity = Company.builder().id(3L).logoFileId(40L).imageFileIds(images).build();
        var response = org.backend.company.dto.response.admin.AdminCompanyDetailResponse.from(entity, null);
        images.clear();
        assertEquals(40L, response.getLogoFileId());
        assertEquals(java.util.List.of(41L, 42L), response.getImageFileIds());
    }
    private final CompanyRepository companies = mock(CompanyRepository.class);
    private final CompanyVerificationRequestRepository requests = mock(CompanyVerificationRequestRepository.class);
    private final CompanyVerificationHistoryRepository histories = mock(CompanyVerificationHistoryRepository.class);
    private final CommonFileRepository files = mock(CommonFileRepository.class);
    private final AdminAccessPolicy access = mock(AdminAccessPolicy.class);
    private final AdminAuditService audit = mock(AdminAuditService.class);
    private final CompanyAdminProjection projection = mock(CompanyAdminProjection.class);
    private final User actor = User.builder().id(1L).role(UserRole.ADMIN).fullName("Reviewer").build();
    private final User owner = User.builder().id(7L).role(UserRole.EMPLOYER).build();
    private Company company;
    private CompanyVerificationRequest dossier;
    private CompanyService service;
    private final LookupValueRepository lookups = mock(LookupValueRepository.class);

    @Test void adminDetailsLocalizeCompanyCodesWithoutChangingStoredValues() {
        when(companies.findWithOwnerAndAddressById(3L)).thenReturn(Optional.of(company));
        company.setMarket("DOMESTIC");
        company.setTargetCustomers("B2C");
        when(lookups.findByTypeAndCodeIn(LookupTypes.COMPANY_MARKET, List.of("DOMESTIC")))
                .thenReturn(List.of(LookupValue.builder().name("Trong nước").nameEn("Domestic").build()));
        when(lookups.findByTypeAndCodeIn(LookupTypes.COMPANY_TARGET_CUSTOMER, List.of("B2C")))
                .thenReturn(List.of(LookupValue.builder().name("Người tiêu dùng").nameEn("Consumers").build()));
        var previous = LocaleContextHolder.getLocaleContext();
        try {
            LocaleContextHolder.setLocale(Locale.forLanguageTag("vi"));
            var detail = service.getAdminCompanyById(3L);
            assertEquals("Trong nước", detail.getMarket());
            assertEquals("Người tiêu dùng", detail.getTargetCustomers());
            LocaleContextHolder.setLocale(Locale.ENGLISH);
            var english = service.getAdminCompanyOverview(3L).getCompany();
            assertEquals("Domestic", english.getMarket());
            assertEquals("Consumers", english.getTargetCustomers());
            assertEquals("DOMESTIC", company.getMarket());
            assertEquals("B2C", company.getTargetCustomers());
        } finally {
            LocaleContextHolder.setLocaleContext(previous);
        }
    }

    @Test void missingLookupPreservesLegacyValueAndNull() {
        when(companies.findWithOwnerAndAddressById(3L)).thenReturn(Optional.of(company));
        company.setMarket("LEGACY");
        var detail = service.getAdminCompanyById(3L);
        assertEquals("LEGACY", detail.getMarket());
        assertNull(detail.getTargetCustomers());
    }

    @BeforeEach
    void setup() {
        service = new CompanyServiceImpl(access, audit, companies, lookups, requests, histories,
                mock(org.backend.user.service.UserService.class), mock(org.backend.address.service.AddressService.class),
                files, mock(org.backend.post.repository.EmployerPostRepository.class), mock(org.backend.application.repository.ApplicationRepository.class), projection);
        company = Company.builder().id(3L).owner(owner).verificationStatus(CompanyVerificationStatus.PENDING).build();
        dossier = CompanyVerificationRequest.builder().id(5L).company(company).businessRegistrationDocumentFileId(9L).build();
        when(access.beginMutation(any())).thenReturn(actor);
        when(access.requireAdmin(any())).thenReturn(actor);
        when(companies.findForUpdate(3L)).thenReturn(Optional.of(company));
        when(companies.save(any())).thenAnswer(i -> i.getArgument(0));
        when(companies.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        when(requests.findCompanyId(5L)).thenReturn(Optional.of(3L));
        when(requests.findForUpdate(5L)).thenReturn(Optional.of(dossier));
        when(requests.findFirstByCompanyIdOrderBySubmittedAtDescIdDesc(3L)).thenReturn(Optional.of(dossier));
        when(requests.save(any())).thenAnswer(i -> i.getArgument(0));
        when(projection.company(3L)).thenReturn(new CompanyAdminProjection.CompanyMetadata(0L, null));
        when(projection.request(5L)).thenReturn(new CompanyAdminProjection.RequestMetadata(0L, null, null, null));
        doAnswer(invocation -> {
            CompanyVerificationHistory history = invocation.getArgument(0);
            when(projection.request(5L)).thenReturn(new CompanyAdminProjection.RequestMetadata(
                    1L, history.getReviewer().getId(), history.getReviewer().getFullName(), history.getNote()));
            return history;
        }).when(histories).save(any());
        when(files.findById(9L)).thenReturn(Optional.of(CommonFile.builder().id(9L).type(FileType.BUSINESS_REGISTRATION).ownerUserId(7L).build()));
    }

    private ApproveCompanyVerificationRequest approve() {
        return ApproveCompanyVerificationRequest.builder().expectedVersion(0L).note("Checked document").build();
    }

    private AdminUpdateCompanyVerificationStatusRequest revoke() {
        var request = new AdminUpdateCompanyVerificationStatusRequest();
        request.setExpectedVersion(0L);
        request.setVerificationStatus(CompanyVerificationStatus.REJECTED);
        request.setNote("Registration no longer valid");
        return request;
    }

    @Test void approvalStoresReviewerReasonAndTransactionalAudit() {
        var response = service.approveCompanyVerificationRequest(5L, approve());
        assertEquals(CompanyVerificationStatus.VERIFIED, company.getVerificationStatus());
        assertEquals(CompanyVerificationRequestStatus.APPROVED, response.getStatus());
        assertEquals(1L, response.getReviewerUserId());
        assertEquals("Checked document", response.getNote());
        verify(projection).lockContent(company);
        verify(histories).save(argThat(h -> h.getPreviousRequestStatus() == CompanyVerificationRequestStatus.PENDING
                && h.getNewCompanyStatus() == CompanyVerificationStatus.VERIFIED && h.getReviewer() == actor));
        verify(audit).record(eq(actor), eq("COMPANY_VERIFICATION_APPROVED"), eq("COMPANY_VERIFICATION_REQUEST"), eq(5L), anyMap(), anyMap());
    }

    @Test void secondDecisionCannotOverwriteApproval() {
        service.approveCompanyVerificationRequest(5L, approve());
        assertThrows(ConflictException.class, () -> service.rejectCompanyVerificationRequest(5L,
                RejectCompanyVerificationRequest.builder().expectedVersion(0L).rejectionReason("Invalid").build()));
        verify(histories, times(1)).save(any());
    }

    @Test void staleDossierVersionIsRejectedBeforeMutation() {
        when(projection.request(5L)).thenReturn(new CompanyAdminProjection.RequestMetadata(2L, null, null, null));
        assertThrows(ConflictException.class, () -> service.approveCompanyVerificationRequest(5L, approve()));
        verify(histories, never()).save(any());
        verifyNoInteractions(audit);
    }

    @Test void approvalRequiresVersion() {
        var request = approve(); request.setExpectedVersion(null);
        assertThrows(BadRequestException.class, () -> service.approveCompanyVerificationRequest(5L, request));
    }

    @Test void oldPendingDossierCannotApproveOverNewSubmission() {
        when(requests.findFirstByCompanyIdOrderBySubmittedAtDescIdDesc(3L))
                .thenReturn(Optional.of(CompanyVerificationRequest.builder().id(6L).company(company).build()));
        assertThrows(ConflictException.class, () -> service.approveCompanyVerificationRequest(5L, approve()));
        verify(histories, never()).save(any());
    }

    @Test void foreignDocumentCannotBeApproved() {
        when(files.findById(9L)).thenReturn(Optional.of(CommonFile.builder().id(9L).type(FileType.BUSINESS_REGISTRATION).ownerUserId(99L).build()));
        assertThrows(BadRequestException.class, () -> service.approveCompanyVerificationRequest(5L, approve()));
        assertEquals(CompanyVerificationRequestStatus.PENDING, dossier.getStatus());
    }

    @Test void wrongFileTypeCannotBeApproved() {
        when(files.findById(9L)).thenReturn(Optional.of(CommonFile.builder().id(9L).type(FileType.IMAGE).ownerUserId(7L).build()));
        assertThrows(BadRequestException.class, () -> service.approveCompanyVerificationRequest(5L, approve()));
    }

    @Test void legacyUrlWithoutFileReferenceIsNotApprovalEvidence() {
        dossier.setBusinessRegistrationDocumentFileId(null);
        assertThrows(BadRequestException.class, () -> service.approveCompanyVerificationRequest(5L, approve()));
    }

    @Test void rejectReasonIsEnforcedEvenForServiceCallers() {
        var request = RejectCompanyVerificationRequest.builder().expectedVersion(0L).rejectionReason("  ").build();
        assertThrows(BadRequestException.class, () -> service.rejectCompanyVerificationRequest(5L, request));
        verify(histories, never()).save(any());
    }

    @Test void invalidEvidenceCanBeRejectedWithRecordedReason() {
        dossier.setBusinessRegistrationDocumentFileId(null);
        var response = service.rejectCompanyVerificationRequest(5L,
                RejectCompanyVerificationRequest.builder().expectedVersion(0L).rejectionReason(" Missing document ").build());
        assertEquals("Missing document", response.getRejectionReason());
        assertEquals(CompanyVerificationStatus.REJECTED, company.getVerificationStatus());
    }

    @Test void revocationIsAuditedAtCompanyWithoutRewritingOldDossier() {
        company.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        dossier.setStatus(CompanyVerificationRequestStatus.APPROVED);
        doAnswer(invocation -> {
            when(projection.company(3L)).thenReturn(new CompanyAdminProjection.CompanyMetadata(1L, "Registration no longer valid"));
            return null;
        }).when(audit).record(eq(actor), eq("COMPANY_VERIFICATION_REVOKE"), eq("COMPANY"), eq(3L), anyMap(), anyMap());
        var response = service.updateAdminCompanyVerificationStatus(3L, revoke());
        assertEquals(CompanyVerificationStatus.REJECTED, response.getVerificationStatus());
        assertEquals("Registration no longer valid", response.getVerificationNote());
        assertEquals(CompanyVerificationRequestStatus.APPROVED, dossier.getStatus());
        verify(histories, never()).save(any());
        verify(audit).record(eq(actor), eq("COMPANY_VERIFICATION_REVOKE"), eq("COMPANY"), eq(3L), anyMap(), anyMap());
        verify(projection).lockContent(company);
    }

    @Test void statusPatchApprovesLatestPendingDossierUsingCompanyVersion() {
        when(projection.request(5L)).thenReturn(new CompanyAdminProjection.RequestMetadata(42L, null, null, null));
        var request = revoke();
        request.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        request.setNote(" Checked ");
        var result = service.updateAdminCompanyVerificationStatus(3L, request);
        assertEquals(CompanyVerificationStatus.VERIFIED, result.getVerificationStatus());
        assertEquals(CompanyVerificationRequestStatus.APPROVED, result.getLatestVerificationRequestStatus());
        verify(access).requireAdmin(CompanyPermission.COMPANY_VERIFICATION_READ);
        verify(histories).save(argThat(h -> h.getReviewer() == actor && "Checked".equals(h.getNote())
                && h.getPreviousCompanyStatus() == CompanyVerificationStatus.PENDING
                && h.getNewCompanyStatus() == CompanyVerificationStatus.VERIFIED));
        verify(audit).record(eq(actor), eq("COMPANY_VERIFICATION_APPROVED"),
                eq("COMPANY_VERIFICATION_REQUEST"), eq(5L), anyMap(), anyMap());
    }

    @Test void statusPatchRejectsPendingDossierUsingNoteAsReason() {
        var result = service.updateAdminCompanyVerificationStatus(3L, revoke());
        assertEquals(CompanyVerificationStatus.REJECTED, result.getVerificationStatus());
        assertEquals(CompanyVerificationRequestStatus.REJECTED, result.getLatestVerificationRequestStatus());
        assertEquals("Registration no longer valid", dossier.getRejectionReason());
        verify(histories).save(argThat(h -> h.getVerificationRequest() == dossier
                && dossier.getRejectionReason().equals(h.getRejectionReason())));
        verify(audit).record(eq(actor), eq("COMPANY_VERIFICATION_REJECTED"),
                eq("COMPANY_VERIFICATION_REQUEST"), eq(5L), anyMap(), anyMap());
    }

    @Test void statusPatchRejectsStaleCompanyOrMissingDossier() {
        var request = revoke();
        request.setExpectedVersion(1L);
        assertThrows(ConflictException.class, () -> service.updateAdminCompanyVerificationStatus(3L, request));
        verify(requests, never()).findForUpdate(anyLong());
        when(requests.findFirstByCompanyIdOrderBySubmittedAtDescIdDesc(3L)).thenReturn(Optional.empty());
        assertThrows(ConflictException.class, () -> service.updateAdminCompanyVerificationStatus(3L, revoke()));
        verifyNoInteractions(histories, audit);
    }

    @Test void statusPatchCannotApproveForeignDocumentOrReviewedDossier() {
        var request = revoke();
        request.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        when(files.findById(9L)).thenReturn(Optional.of(CommonFile.builder()
                .id(9L).type(FileType.BUSINESS_REGISTRATION).ownerUserId(99L).build()));
        assertThrows(BadRequestException.class, () -> service.updateAdminCompanyVerificationStatus(3L, request));
        dossier.setStatus(CompanyVerificationRequestStatus.REJECTED);
        assertThrows(ConflictException.class, () -> service.updateAdminCompanyVerificationStatus(3L, request));
        assertEquals(CompanyVerificationStatus.PENDING, company.getVerificationStatus());
        verifyNoInteractions(histories, audit);
    }

    @Test void companyPatchReconsidersRejectionAndAppendsNewDecision() {
        company.setVerificationStatus(CompanyVerificationStatus.REJECTED);
        dossier.setStatus(CompanyVerificationRequestStatus.REJECTED);
        dossier.setRejectionReason("Previous reason");
        var request = revoke();
        request.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        request.setNote("ok");
        var result = service.updateAdminCompanyVerificationStatus(3L, request);
        assertEquals(CompanyVerificationStatus.VERIFIED, result.getVerificationStatus());
        assertEquals(CompanyVerificationRequestStatus.APPROVED, result.getLatestVerificationRequestStatus());
        assertNull(dossier.getRejectionReason());
        verify(histories).save(argThat(h -> h.getPreviousCompanyStatus() == CompanyVerificationStatus.REJECTED
                && h.getPreviousRequestStatus() == CompanyVerificationRequestStatus.REJECTED
                && h.getNewRequestStatus() == CompanyVerificationRequestStatus.APPROVED
                && h.getNewCompanyStatus() == CompanyVerificationStatus.VERIFIED
                && "ok".equals(h.getNote()) && h.getReviewer() == actor));
        verify(audit).record(eq(actor), eq("COMPANY_VERIFICATION_APPROVED"),
                eq("COMPANY_VERIFICATION_REQUEST"), eq(5L), anyMap(), anyMap());
    }

    @Test void reconsiderationRequiresLatestRejectedEvidenceAndCompanyEndpoint() {
        company.setVerificationStatus(CompanyVerificationStatus.REJECTED);
        dossier.setStatus(CompanyVerificationRequestStatus.REJECTED);
        assertThrows(ConflictException.class, () -> service.approveCompanyVerificationRequest(5L, approve()));
        var request = revoke();
        request.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        dossier.setBusinessRegistrationDocumentFileId(null);
        assertThrows(BadRequestException.class, () -> service.updateAdminCompanyVerificationStatus(3L, request));
        dossier.setStatus(CompanyVerificationRequestStatus.APPROVED);
        assertThrows(ConflictException.class, () -> service.updateAdminCompanyVerificationStatus(3L, request));
        assertEquals(CompanyVerificationStatus.REJECTED, company.getVerificationStatus());
        verifyNoInteractions(histories, audit);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "NOT_SUBMITTED, PENDING", "NOT_SUBMITTED, VERIFIED", "NOT_SUBMITTED, REJECTED",
            "REJECTED, PENDING", "REJECTED, NOT_SUBMITTED",
            "VERIFIED, PENDING", "VERIFIED, NOT_SUBMITTED", "PENDING, NOT_SUBMITTED"
    })
    void unsupportedTransitionsExplainCurrentStateWithoutWriting(
            CompanyVerificationStatus from, CompanyVerificationStatus to) {
        company.setVerificationStatus(from);
        var request = revoke();
        request.setVerificationStatus(to);
        var error = assertThrows(BadRequestException.class,
                () -> service.updateAdminCompanyVerificationStatus(3L, request));
        assertEquals("COMPANY_VERIFICATION_FROM_" + from, error.getErrorMessage().name());
        assertEquals(from, company.getVerificationStatus());
        verify(companies, never()).saveAndFlush(any());
        verifyNoInteractions(requests, histories, audit);
    }

    @Test void revocationRejectsBlankReasonAndStaleVersion() {
        company.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        var request = revoke(); request.setNote(" ");
        assertThrows(BadRequestException.class, () -> service.updateAdminCompanyVerificationStatus(3L, request));
        request.setNote("Reason"); request.setExpectedVersion(4L);
        assertThrows(ConflictException.class, () -> service.updateAdminCompanyVerificationStatus(3L, request));
    }

    @Test void revocationCannotSkipPendingReview() {
        company.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        when(requests.existsByCompanyIdAndStatus(3L, CompanyVerificationRequestStatus.PENDING)).thenReturn(true);
        assertThrows(ConflictException.class, () -> service.updateAdminCompanyVerificationStatus(3L, revoke()));
    }

    @Test void profileUpdateUsesIndependentPermissionBeforeLoadingCompany() {
        doThrow(new org.backend.common.exception.ForbiddenException(org.backend.common.exception.ErrorMessage.COMMON_FORBIDDEN))
                .when(access).beginMutation(CompanyPermission.COMPANY_PROFILE_UPDATE);
        assertThrows(org.backend.common.exception.ForbiddenException.class, () -> service.updateAdminCompany(3L,
                new org.backend.company.dto.request.admin.AdminUpdateCompanyRequest()));
        verify(companies, never()).findForUpdate(anyLong());
    }

    @Test void legalIdentityCannotChangeWhileEvidenceIsPendingOrVerified() {
        var request = new org.backend.company.dto.request.admin.AdminUpdateCompanyRequest();
        request.setExpectedVersion(0L);
        request.setName("Different legal entity");
        for (var state : new CompanyVerificationStatus[]{CompanyVerificationStatus.PENDING, CompanyVerificationStatus.VERIFIED}) {
            company.setVerificationStatus(state);
            assertThrows(ConflictException.class, () -> service.updateAdminCompany(3L, request));
        }
        verifyNoInteractions(audit);
    }
}
