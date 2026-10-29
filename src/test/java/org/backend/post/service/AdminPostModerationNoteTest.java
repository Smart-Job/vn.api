package org.backend.post.service;

import org.backend.audit.AdminAuditService;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ConflictException;
import org.backend.company.entity.Company;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.post.dto.request.admin.PostModerateRequest;
import org.backend.post.dto.request.admin.PostRejectRequest;
import org.backend.post.dto.request.admin.PostReviewRequest;
import org.backend.post.dto.response.AdminPostReviewFields;
import org.backend.post.entity.EmployerPost;
import org.backend.post.entity.EmployerPostSalary;
import org.backend.post.entity.PostModerationEvent;
import org.backend.post.enums.PostModerationStatus;
import org.backend.post.enums.PostStatus;
import org.backend.post.enums.SalaryMode;
import org.backend.post.permissions.PostPermission;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.post.repository.PostModerationEventRepository;
import org.backend.role.service.AdminAccessPolicy;
import org.backend.user.entity.User;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Map;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminPostModerationNoteTest {
    private final EmployerPostRepository posts=mock(EmployerPostRepository.class);
    private final PostModerationEventRepository events=mock(PostModerationEventRepository.class);
    private final PostPublicationPolicy publication=mock(PostPublicationPolicy.class);
    private final PostAdditionalContentReader content=mock(PostAdditionalContentReader.class);
    private final AdminAccessPolicy access=mock(AdminAccessPolicy.class);
    private final AdminAuditService audit=mock(AdminAuditService.class);
    private final AdminPostModerationService service=new AdminPostModerationService(posts,events,publication,
            new PostModerationHistory(events),content,access,audit);
    private final User actor=User.builder().id(4L).build();

    @Test void rejectionRetainsDistinctReasonAndNoteInHistoryAndAudit() {
        prepare(PostModerationStatus.PENDING,PostModerationStatus.REJECTED,"Inaccurate salary");
        var request=reject("Inaccurate salary","Confirmed in support case SUP-42");

        service.reject(7L,request);

        var event=recordedEvent();
        assertEquals("Inaccurate salary",event.getReason());
        assertEquals("Confirmed in support case SUP-42",event.getSnapshot().get("note"));
        assertEquals(PostModerationStatus.REJECTED,event.getNewStatus());
        assertEquals("Confirmed in support case SUP-42",auditAfter("POST_REJECTED").get("note"));
        assertEquals("Inaccurate salary",auditAfter("POST_REJECTED").get("reason"));
    }

    @Test void rejectionWithoutOptionalNoteKeepsLegacyReasonAndHistoryShape() {
        prepare(PostModerationStatus.PENDING,PostModerationStatus.REJECTED,"Missing job details");

        service.reject(7L,reject("Missing job details",null));

        assertEquals("Missing job details",recordedEvent().getReason());
        assertFalse(recordedEvent().getSnapshot().containsKey("note"));
        assertFalse(auditAfter("POST_REJECTED").containsKey("note"));
    }

    @Test void approvalKeepsExistingReasonAndAddsSeparateHistoryNote() {
        prepare(PostModerationStatus.PENDING,PostModerationStatus.APPROVED,"Content checked");
        var request=review("Content checked");

        service.approve(7L,request);

        assertEquals("Content checked",recordedEvent().getReason());
        assertEquals("Content checked",recordedEvent().getSnapshot().get("note"));
        assertEquals("Content checked",auditAfter("POST_APPROVED").get("note"));
    }

    @Test void reconsideringARejectionStillRequiresANoteBeforeRecordingAnyDecision() {
        prepare(PostModerationStatus.REJECTED,PostModerationStatus.APPROVED,null);

        assertThrows(BadRequestException.class,()->service.approve(7L,review(null)));

        verifyNoInteractions(events,audit);
    }

    @Test void staleContentCannotSaveARejectionOrItsNote() {
        prepare(PostModerationStatus.PENDING,PostModerationStatus.REJECTED,"Reason");
        var request=reject("Reason","Evidence");request.setExpectedContentRevision(999L);

        assertThrows(ConflictException.class,()->service.reject(7L,request));

        verifyNoInteractions(events,audit);
    }

    @Test void overlongNoteCannotSaveARejection() {
        prepare(PostModerationStatus.PENDING,PostModerationStatus.REJECTED,"Reason");

        assertThrows(BadRequestException.class,()->service.reject(7L,reject("Reason","x".repeat(501))));

        verifyNoInteractions(events,audit);
    }

    @Test void hideStillStoresOnlyItsRequiredReason() {
        prepare(PostModerationStatus.APPROVED,PostModerationStatus.HIDDEN,"Policy violation");

        service.hide(7L,moderate("Policy violation"));

        assertEquals("Policy violation",recordedEvent().getReason());
        assertEquals("HIDE",recordedEvent().getAction());
        assertFalse(recordedEvent().getSnapshot().containsKey("note"));
        assertFalse(auditAfter("POST_HIDE").containsKey("note"));
    }

    @Test void restoreStillStoresItsReasonWithoutInventingApproval() {
        prepare(PostModerationStatus.HIDDEN,PostModerationStatus.PENDING,null);

        service.restore(7L,moderate("Violation resolved"));

        assertEquals("Violation resolved",recordedEvent().getReason());
        assertEquals("RESTORE",recordedEvent().getAction());
        assertEquals(PostModerationStatus.NOT_SUBMITTED,recordedEvent().getNewStatus());
        assertFalse(recordedEvent().getSnapshot().containsKey("note"));
        assertFalse(auditAfter("POST_RESTORE").containsKey("note"));
    }

    @Test void pendingDecisionsCannotApproveClosedExpiredOrDraftContent() {
        for(var status:List.of(PostStatus.CLOSED,PostStatus.EXPIRED,PostStatus.DRAFT)) {
            var post=prepare(PostModerationStatus.PENDING,PostModerationStatus.APPROVED,null);
            post.setStatus(status);
            assertThrows(org.backend.common.exception.ConflictException.class,()->service.approve(7L,review(null)));
            verifyNoInteractions(events,audit);
        }
    }

    @Test void anActivePostPastItsDeadlineCannotBeApproved() {
        var post=prepare(PostModerationStatus.PENDING,PostModerationStatus.APPROVED,null);
        post.setExpireDate(java.time.Instant.EPOCH);
        assertThrows(org.backend.common.exception.ConflictException.class,()->service.approve(7L,review(null)));
        verifyNoInteractions(events,audit);
    }

    private EmployerPost prepare(PostModerationStatus before,PostModerationStatus after,String afterReason) {
        var salary=new EmployerPostSalary();salary.setSalaryMode(SalaryMode.NEGOTIABLE);
        var post=EmployerPost.builder().id(7L).title("Java developer").description("Develop services")
                .positions(1).status(PostStatus.ACTIVE).salary(salary)
                .company(Company.builder().id(3L).verificationStatus(CompanyVerificationStatus.VERIFIED).build()).build();
        when(publication.lockPost(7L)).thenReturn(post);
        when(access.beginMutation(any(PostPermission.class))).thenReturn(actor);
        when(content.read(7L)).thenReturn(state(before,null,12L),state(after,afterReason,13L));
        return post;
    }

    private PostAdditionalContentReader.Content state(PostModerationStatus status,String reason,long version) {
        return new PostAdditionalContentReader.Content(null,Map.of(),new AdminPostReviewFields(version,8L,null,null,
                status,reason,null,null,status==PostModerationStatus.HIDDEN||status==PostModerationStatus.REJECTED),
                false,Map.of("title","Java developer"));
    }
    private PostReviewRequest review(String note) {
        var r=new PostReviewRequest();r.setExpectedVersion(12L);r.setExpectedContentRevision(8L);r.setNote(note);return r;
    }
    private PostRejectRequest reject(String reason,String note) {
        var r=new PostRejectRequest();r.setExpectedVersion(12L);r.setExpectedContentRevision(8L);r.setReason(reason);r.setNote(note);return r;
    }
    private PostModerateRequest moderate(String reason) {
        var r=new PostModerateRequest();r.setExpectedVersion(12L);r.setReason(reason);return r;
    }
    private PostModerationEvent recordedEvent() {
        var capture=ArgumentCaptor.forClass(PostModerationEvent.class);
        verify(events).saveAndFlush(capture.capture());return capture.getValue();
    }
    @SuppressWarnings({"rawtypes","unchecked"})
    private Map<String,Object> auditAfter(String action) {
        ArgumentCaptor<Map<String,Object>> capture=(ArgumentCaptor)ArgumentCaptor.forClass(Map.class);
        verify(audit).record(eq(actor),eq(action),eq("POST"),eq(7L),anyMap(),capture.capture());return capture.getValue();
    }
}
