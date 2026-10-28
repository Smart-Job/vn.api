package org.backend.resume;

import jakarta.persistence.*;
import org.backend.audit.AdminAuditService;
import org.backend.common.exception.ConflictException;
import org.backend.resume.dto.request.admin.*;
import org.backend.resume.entity.*;
import org.backend.resume.repository.ResumeTemplateRepository;
import org.backend.resume.service.*;
import org.backend.role.service.AdminAccessPolicy;
import org.backend.user.entity.User;
import org.junit.jupiter.api.*;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class AdminResumeTemplateSafetyTest {
    final ResumeCatalogService catalog=mock(ResumeCatalogService.class);
    final ResumeTemplateRepository repo=mock(ResumeTemplateRepository.class);
    final EntityManager em=mock(EntityManager.class);
    final AdminAccessPolicy access=mock(AdminAccessPolicy.class);
    final AdminAuditService audit=mock(AdminAuditService.class);
    final AdminResumeTemplateService service=new AdminResumeTemplateService(catalog,repo,em,access,audit);
    ResumeTemplate template;
    @BeforeEach void setup(){
        template=ResumeTemplate.builder().id(5L).code("BASIC").name("Current name").active(true)
            .currentRevision(ResumeTemplateRevision.builder().id(8L).revisionNo(2).templateHtml("<div>Current content</div>").build()).build();
        when(repo.findForUpdate(5L)).thenReturn(Optional.of(template));
        when(access.beginMutation(any())).thenReturn(User.builder().id(1L).build());
    }
    @Test void staleContentFormCannotRevertNewRevision(){
        long old=AdminResumeTemplateService.version(template);
        template.setCurrentRevision(ResumeTemplateRevision.builder().id(9L).revisionNo(3).templateHtml("<div>Newer content</div>").build());
        var request=new AdminUpdateResumeTemplateRequest();request.setExpectedVersion(old);
        assertThrows(ConflictException.class,()->service.updateTemplate(5L,request));
        verifyNoInteractions(catalog,audit);assertEquals(9L,template.getCurrentRevision().getId());
    }
    @Test void statusUsesFreshLockedEntityAndAuditsWithoutReplacingRevision(){
        var request=new AdminUpdateResumeTemplateActiveRequest();request.setExpectedVersion(AdminResumeTemplateService.version(template));request.setActive(false);
        when(catalog.setTemplateActive(5L,false)).thenAnswer(i->{template.setActive(false);return null;});
        var result=service.setTemplateActive(5L,request);
        var order=inOrder(em,catalog,audit);
        order.verify(em).refresh(template,LockModeType.PESSIMISTIC_WRITE);
        order.verify(catalog).setTemplateActive(5L,false);
        order.verify(em).refresh(template);
        order.verify(audit).record(any(),eq("RESUME_TEMPLATE_STATUS_UPDATE"),eq("RESUME_TEMPLATE"),eq(5L),argThat(s->Boolean.TRUE.equals(s.get("active"))),argThat(s->Boolean.FALSE.equals(s.get("active"))));
        assertFalse(result.template().isActive());assertEquals(8L,result.template().getRevisionId());
    }
    @Test void currentContentUpdateKeepsPreviousRevisionInAuditAndPropagatesAuditFailure(){
        var request=new AdminUpdateResumeTemplateRequest();request.setExpectedVersion(AdminResumeTemplateService.version(template));
        when(catalog.updateTemplate(5L,request)).thenAnswer(i->{template.setName("Changed");template.setCurrentRevision(ResumeTemplateRevision.builder().id(9L).revisionNo(3).templateHtml("new").build());return null;});
        doThrow(new IllegalStateException("Audit unavailable")).when(audit).record(any(),anyString(),anyString(),anyLong(),anyMap(),anyMap());
        assertThrows(IllegalStateException.class,()->service.updateTemplate(5L,request));
        verify(audit).record(any(),eq("RESUME_TEMPLATE_UPDATE"),eq("RESUME_TEMPLATE"),eq(5L),argThat(s->"Current name".equals(s.get("name"))&&Long.valueOf(8).equals(s.get("revisionId"))),argThat(s->"Changed".equals(s.get("name"))&&Long.valueOf(9).equals(s.get("revisionId"))));
    }
}
