package org.backend.company.service;

import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.company.dto.response.admin.AdminCompanyOverviewSummary;
import org.backend.company.dto.response.admin.AdminCompanyVerificationDossierResponse;
import org.backend.company.dto.response.admin.AdminCompanyVerificationRequestResponse;
import org.backend.company.entity.CompanyVerificationRequest;
import org.backend.company.permissions.CompanyPermission;
import org.backend.company.repository.CompanyRepository;
import org.backend.company.repository.CompanyVerificationRequestRepository;
import org.backend.post.enums.PostStatus;
import org.backend.post.permissions.PostPermission;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.role.service.AdminAccessPolicy;
import org.backend.user.entity.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumMap;

/** Dedicated Admin read composition. No change to the shared CompanyService implementation. */
@Service
public class AdminCompanyReadService {
    private final AdminAccessPolicy access;
    private final CompanyRepository companies;
    private final CompanyVerificationRequestRepository requests;
    private final EmployerPostRepository posts;
    private final CompanyService companyService;
    private final CompanyAdminProjection projection;

    public AdminCompanyReadService(
            AdminAccessPolicy access,
            CompanyRepository companies,
            CompanyVerificationRequestRepository requests,
            EmployerPostRepository posts,
            CompanyService companyService,
            CompanyAdminProjection projection) {
        this.access = access;
        this.companies = companies;
        this.requests = requests;
        this.posts = posts;
        this.companyService = companyService;
        this.projection = projection;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AdminCompanyOverviewSummary overview(Long companyId) {
        User actor = access.requireAdmin(CompanyPermission.COMPANY_VERIFICATION_READ);
        if (!companies.existsById(companyId)) {
            throw new ResourceNotFoundException(ErrorMessage.COMMON_RESOURCE_NOT_FOUND);
        }
        if (!access.permissionNames(actor).contains(PostPermission.POST_ADMIN_READ.getValue())) {
            return new AdminCompanyOverviewSummary(companyId, null, null, Instant.now());
        }

        EnumMap<PostStatus, Long> countsByStatus = new EnumMap<>(PostStatus.class);
        for (PostStatus status : PostStatus.values()) {
            countsByStatus.put(status, 0L);
        }
        for (Object[] row : posts.countByStatusForCompany(companyId)) {
            countsByStatus.put((PostStatus) row[0], ((Number) row[1]).longValue());
        }
        return new AdminCompanyOverviewSummary(
                companyId, posts.countByCompany_Id(companyId), countsByStatus, Instant.now());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AdminCompanyVerificationDossierResponse dossier(Long requestId) {
        access.requireAdmin(CompanyPermission.COMPANY_VERIFICATION_READ);
        CompanyVerificationRequest request = requests.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.COMPANY_VERIFICATION_REQUEST_NOT_FOUND));
        return new AdminCompanyVerificationDossierResponse(
                companyService.getAdminCompanyById(request.getCompany().getId()),
                AdminCompanyVerificationRequestResponse.from(request, projection.request(requestId)));
    }
}
