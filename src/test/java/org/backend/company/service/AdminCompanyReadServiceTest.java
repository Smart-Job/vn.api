package org.backend.company.service;

import org.backend.common.exception.*;
import org.backend.company.dto.response.admin.AdminCompanyDetailResponse;
import org.backend.company.entity.*;
import org.backend.company.permissions.CompanyPermission;
import org.backend.company.repository.*;
import org.backend.post.enums.PostStatus;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.role.service.AdminAccessPolicy;
import org.backend.user.entity.User;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class AdminCompanyReadServiceTest {
    private final AdminAccessPolicy access=mock(AdminAccessPolicy.class);
    private final CompanyRepository companies=mock(CompanyRepository.class);
    private final CompanyVerificationRequestRepository requests=mock(CompanyVerificationRequestRepository.class);
    private final EmployerPostRepository posts=mock(EmployerPostRepository.class);
    private final CompanyService shared=mock(CompanyService.class);
    private final CompanyAdminProjection projection=mock(CompanyAdminProjection.class);
    private final AdminCompanyReadService service=new AdminCompanyReadService(access,companies,requests,posts,shared,projection);

    @Test void overviewDoesNotGrantPostStatisticsWithOnlyCompanyRead(){
        var actor=User.builder().id(1L).build();
        when(access.requireAdmin(CompanyPermission.COMPANY_VERIFICATION_READ)).thenReturn(actor);
        when(access.permissionNames(actor)).thenReturn(Set.of("company_verification_read"));
        when(companies.existsById(3L)).thenReturn(true);
        var result=service.overview(3L);
        assertEquals(3L,result.companyId());assertNull(result.postCount());assertNull(result.postsByStatus());
        verifyNoInteractions(posts,shared,requests,projection);
    }
    @Test void overviewUsesExistingPostCountersWithoutLoadingCompanyProfileOrApplications(){
        var actor=User.builder().id(1L).build();
        when(access.requireAdmin(CompanyPermission.COMPANY_VERIFICATION_READ)).thenReturn(actor);
        when(access.permissionNames(actor)).thenReturn(Set.of("post_admin_read"));
        when(companies.existsById(3L)).thenReturn(true);
        when(posts.countByCompany_Id(3L)).thenReturn(4L);
        when(posts.countByStatusForCompany(3L)).thenReturn(Collections.singletonList(new Object[]{PostStatus.ACTIVE,4L}));
        var result=service.overview(3L);
        assertEquals(4L,result.postCount());assertEquals(4L,result.postsByStatus().get(PostStatus.ACTIVE));
        assertEquals(0L,result.postsByStatus().get(PostStatus.DRAFT));assertNotNull(result.generatedAt());
        verifyNoInteractions(shared,requests,projection);
    }
    @Test void missingCompanyDoesNotBecomeAnEmptyOverview(){
        assertThrows(ResourceNotFoundException.class,()->service.overview(3L));
        verifyNoInteractions(posts,shared,requests,projection);
    }
    @Test void dossierPreservesVersionAndReviewMetadataWithoutLoadingHistory(){
        var company=Company.builder().id(3L).name("Company").build();
        var request=CompanyVerificationRequest.builder().id(5L).company(company).build();
        when(requests.findById(5L)).thenReturn(Optional.of(request));
        when(projection.request(5L)).thenReturn(new CompanyAdminProjection.RequestMetadata(19L,6L,"Reviewer","Checked"));
        var detail=AdminCompanyDetailResponse.builder().id(3L).build();
        when(shared.getAdminCompanyById(3L)).thenReturn(detail);
        var result=service.dossier(5L);
        assertSame(detail,result.company());assertEquals(19L,result.verificationRequest().getVersion());
        assertEquals(6L,result.verificationRequest().getReviewerUserId());assertEquals("Checked",result.verificationRequest().getNote());
        verify(shared,never()).getCompanyVerificationRequestHistories(anyLong());
        verify(shared,never()).getAdminVerificationRequest(anyLong());
        verifyNoInteractions(posts);
    }
    @Test void missingDossierDoesNotLoadCompanyData(){
        assertThrows(ResourceNotFoundException.class,()->service.dossier(5L));
        verifyNoInteractions(shared,projection);
    }
    @Test void permissionIsCheckedBeforeAnyDataQuery(){
        when(access.requireAdmin(CompanyPermission.COMPANY_VERIFICATION_READ)).thenThrow(new ForbiddenException(ErrorMessage.COMMON_FORBIDDEN));
        assertThrows(ForbiddenException.class,()->service.overview(3L));
        assertThrows(ForbiddenException.class,()->service.dossier(5L));
        verifyNoInteractions(companies,requests,posts,shared,projection);
    }
}
