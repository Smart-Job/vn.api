package org.backend.post.service;

import org.backend.audit.AdminAuditService;
import org.backend.common.exception.*;
import org.backend.company.entity.Company;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.post.dto.request.admin.PostModerateRequest;
import org.backend.post.dto.response.AdminPostReviewFields;
import org.backend.post.entity.*;
import org.backend.post.enums.*;
import org.backend.post.permissions.PostPermission;
import org.backend.post.repository.*;
import org.backend.role.service.AdminAccessPolicy;
import org.backend.user.entity.User;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.*;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminPostModerationTest {
    private final EmployerPostRepository posts=mock(EmployerPostRepository.class);
    private final PostModerationEventRepository events=mock(PostModerationEventRepository.class);
    private final PostPublicationPolicy publication=mock(PostPublicationPolicy.class);
    private final PostAdditionalContentReader content=mock(PostAdditionalContentReader.class);
    private final AdminAccessPolicy access=mock(AdminAccessPolicy.class);
    private final AdminAuditService audit=mock(AdminAuditService.class);
    private final AdminPostModerationService service=new AdminPostModerationService(posts,events,publication,
            new PostModerationHistory(events),content,access,audit);
    private final User actor=User.builder().id(4L).build();

    @Test void hideStoresReasonAndAnExplicitHoldWithoutChangingRecruitmentState() {
        var post=prepare(PostModerationStatus.NOT_SUBMITTED,PostModerationStatus.HIDDEN,PostStatus.ACTIVE);
        var result=service.hide(7L,request(12,"  Policy violation  "));
        assertTrue(result.isPublicationHeld());assertEquals(PostStatus.ACTIVE,post.getStatus());
        assertEquals("HIDE",recorded().getAction());assertEquals("Policy violation",recorded().getReason());
        verify(access).beginMutation(PostPermission.POST_ADMIN_MODERATE);
        verify(audit).record(eq(actor),eq("POST_HIDE"),eq("POST"),eq(7L),anyMap(),anyMap());
    }

    @Test void restoreHiddenContentDoesNotApproveActivateOrExtendIt() {
        var post=prepare(PostModerationStatus.HIDDEN,PostModerationStatus.NOT_SUBMITTED,PostStatus.CLOSED);
        post.setExpireDate(Instant.EPOCH);
        var result=service.restore(7L,request(12,"Violation resolved"));
        assertFalse(result.isPublicationHeld());assertEquals(PostStatus.CLOSED,result.getStatus());
        assertEquals(Instant.EPOCH,post.getExpireDate());
        assertEquals("RESTORE",recorded().getAction());assertEquals(PostModerationStatus.NOT_SUBMITTED,recorded().getNewStatus());
        verify(access,never()).requireAdmin(PostPermission.POST_ADMIN_REVIEW);
    }

    @Test void legacyRejectionCanBeReleasedExplicitlyWithoutAnApproveEndpoint() {
        prepare(PostModerationStatus.REJECTED,PostModerationStatus.NOT_SUBMITTED,PostStatus.ACTIVE);
        var result=service.restore(7L,request(12,"Legacy violation resolved"));
        assertFalse(result.isPublicationHeld());assertFalse(result.isLegacyRejectionHeld());
        verify(access).requireAdmin(PostPermission.POST_ADMIN_REVIEW);
        assertEquals(PostModerationStatus.NOT_SUBMITTED,recorded().getNewStatus());
    }

    @Test void moderationPermissionAloneCannotBypassTheOldRejectionPermission() {
        prepare(PostModerationStatus.REJECTED,PostModerationStatus.NOT_SUBMITTED,PostStatus.ACTIVE);
        when(access.requireAdmin(PostPermission.POST_ADMIN_REVIEW)).thenThrow(new ForbiddenException(ErrorMessage.COMMON_FORBIDDEN));
        assertThrows(ForbiddenException.class,()->service.restore(7L,request(12,"Resolve legacy hold")));
        verifyNoInteractions(events,audit);
    }

    @Test void hidingAnAlreadyHeldPostDoesNotReplaceItsReasonOrHistory() {
        prepare(PostModerationStatus.REJECTED,PostModerationStatus.HIDDEN,PostStatus.ACTIVE);
        assertThrows(ConflictException.class,()->service.hide(7L,request(12,"Different reason")));
        verifyNoInteractions(events,audit);
    }

    @Test void restoringAnUnheldPostDoesNotInventADecision() {
        prepare(PostModerationStatus.NOT_SUBMITTED,PostModerationStatus.NOT_SUBMITTED,PostStatus.ACTIVE);
        assertThrows(ConflictException.class,()->service.restore(7L,request(12,"No hold")));
        verifyNoInteractions(events,audit);
    }

    @Test void staleVersionCannotReleaseAChangedHold() {
        prepare(PostModerationStatus.HIDDEN,PostModerationStatus.NOT_SUBMITTED,PostStatus.ACTIVE);
        assertThrows(ConflictException.class,()->service.restore(7L,request(11,"Resolve")));
        verifyNoInteractions(events,audit);
    }

    @Test void blankReasonCannotSaveAHold() {
        prepare(PostModerationStatus.NOT_SUBMITTED,PostModerationStatus.HIDDEN,PostStatus.ACTIVE);
        assertThrows(BadRequestException.class,()->service.hide(7L,request(12,"   ")));
        verifyNoInteractions(events,audit);
    }

    @Test void historicalOrDraftContentCanBeHeldWithoutBecomingActive() {
        for(var status:List.of(PostStatus.DRAFT,PostStatus.CLOSED,PostStatus.EXPIRED)) {
            var post=prepare(PostModerationStatus.NOT_SUBMITTED,PostModerationStatus.HIDDEN,status);
            service.hide(7L,request(12,"Historical policy violation"));
            assertEquals(status,post.getStatus());
        }
    }

    @Test void legacyApprovalNotesRemainReadableAsHistory() {
        var post=prepare(PostModerationStatus.NOT_SUBMITTED,PostModerationStatus.HIDDEN,PostStatus.ACTIVE);
        var old=new PostModerationEvent(post,actor,"APPROVED","ADMIN",PostModerationStatus.PENDING,
                PostModerationStatus.APPROVED,8L,12L,"Checked",Map.of("note","Legacy note"));
        var pageable=PageRequest.of(0,20);
        when(posts.existsById(7L)).thenReturn(true);
        when(events.findByPostIdOrderByOccurredAtDescIdDesc(7L,pageable)).thenReturn(new PageImpl<>(List.of(old)));
        var result=service.histories(7L,pageable);
        assertSame(old,result.getItems().getFirst());assertEquals("Legacy note",old.getSnapshot().get("note"));
        verify(access).requireAdmin(PostPermission.POST_ADMIN_READ);
        verifyNoInteractions(audit);
    }

    private EmployerPost prepare(PostModerationStatus before,PostModerationStatus after,PostStatus status) {
        var salary=new EmployerPostSalary();salary.setSalaryMode(SalaryMode.NEGOTIABLE);
        var post=EmployerPost.builder().id(7L).title("Java developer").description("Develop services")
                .positions(1).status(status).salary(salary)
                .company(Company.builder().id(3L).verificationStatus(CompanyVerificationStatus.VERIFIED).build()).build();
        when(publication.lockPost(7L)).thenReturn(post);
        when(access.beginMutation(PostPermission.POST_ADMIN_MODERATE)).thenReturn(actor);
        when(content.read(7L)).thenReturn(state(before,12),state(after,13));
        return post;
    }
    private PostAdditionalContentReader.Content state(PostModerationStatus status,long version) {
        return new PostAdditionalContentReader.Content(null,Map.of(),new AdminPostReviewFields(version,8,null,null,
                status,"Reason",null,null,status==PostModerationStatus.HIDDEN||status==PostModerationStatus.REJECTED),false,Map.of("title","Java developer"));
    }
    private PostModerateRequest request(long version,String reason) {
        var r=new PostModerateRequest();r.setExpectedVersion(version);r.setReason(reason);return r;
    }
    private PostModerationEvent recorded() {
        var capture=ArgumentCaptor.forClass(PostModerationEvent.class);verify(events).saveAndFlush(capture.capture());return capture.getValue();
    }
}
