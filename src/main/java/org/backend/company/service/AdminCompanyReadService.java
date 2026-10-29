package org.backend.company.service;

import lombok.RequiredArgsConstructor;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.company.dto.response.admin.*;
import org.backend.company.permissions.CompanyPermission;
import org.backend.company.repository.CompanyRepository;
import org.backend.company.repository.CompanyVerificationRequestRepository;
import org.backend.post.enums.PostStatus;
import org.backend.post.permissions.PostPermission;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.role.service.AdminAccessPolicy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.time.Instant;
import java.util.EnumMap;

/** Dedicated Admin read composition. No change to the shared CompanyService implementation. */
@Service @RequiredArgsConstructor
public class AdminCompanyReadService {
    private final AdminAccessPolicy access;
    private final CompanyRepository companies;
    private final CompanyVerificationRequestRepository requests;
    private final EmployerPostRepository posts;
    private final CompanyService companyService;
    private final CompanyAdminProjection projection;

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public AdminCompanyOverviewSummary overview(Long companyId) {
        var actor=access.requireAdmin(CompanyPermission.COMPANY_VERIFICATION_READ);
        if(!companies.existsById(companyId))throw new ResourceNotFoundException(ErrorMessage.COMMON_RESOURCE_NOT_FOUND);
        if(!access.permissionNames(actor).contains(PostPermission.POST_ADMIN_READ.getValue()))
            return new AdminCompanyOverviewSummary(companyId,null,null,Instant.now());
        var counts=new EnumMap<PostStatus,Long>(PostStatus.class);
        for(var status:PostStatus.values())counts.put(status,0L);
        for(var row:posts.countByStatusForCompany(companyId))counts.put((PostStatus)row[0],((Number)row[1]).longValue());
        return new AdminCompanyOverviewSummary(companyId,posts.countByCompany_Id(companyId),counts,Instant.now());
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public AdminCompanyVerificationDossierResponse dossier(Long requestId) {
        access.requireAdmin(CompanyPermission.COMPANY_VERIFICATION_READ);
        var request=requests.findById(requestId)
                .orElseThrow(()->new ResourceNotFoundException(ErrorMessage.COMPANY_VERIFICATION_REQUEST_NOT_FOUND));
        return new AdminCompanyVerificationDossierResponse(companyService.getAdminCompanyById(request.getCompany().getId()),
                AdminCompanyVerificationRequestResponse.from(request,projection.request(requestId)));
    }
}
