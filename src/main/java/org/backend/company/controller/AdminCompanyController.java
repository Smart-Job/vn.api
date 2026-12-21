package org.backend.company.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.backend.company.dto.request.admin.AdminUpdateCompanyVerificationStatusRequest;
import org.backend.company.dto.response.CompanyVerificationHistoryResponse;
import org.backend.company.dto.response.admin.AdminCompanyDetailResponse;
import org.backend.company.dto.response.admin.AdminCompanySummaryResponse;
import org.backend.company.enums.CompanyType;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.company.service.CompanyService;
import org.backend.company.service.AdminCompanyReadService;
import org.backend.company.dto.response.admin.AdminCompanyOverviewSummary;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.time.Instant;

@RestController
@RequestMapping("/api/v1/admin/companies")
@Tag(name = "[Admin] [Company] APIs", description = "Company management endpoints for Admin")
public class AdminCompanyController {

    private static final int MAX_PAGE_SIZE = 100;

    private final CompanyService companyService;
    private final AdminCompanyReadService adminRead;

    public AdminCompanyController(
            CompanyService companyService,
            AdminCompanyReadService adminRead) {
        this.companyService = companyService;
        this.adminRead = adminRead;
    }

    @Operation(summary = "Get companies", description = "Search, filter and paginate companies for admin")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Companies retrieved successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied")
    })
    @GetMapping
    @PreAuthorize("hasAuthority('company_verification_read')")
    public ResponseEntity<ApiResponse<PageResponse<AdminCompanySummaryResponse>>> getCompanies(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) CompanyVerificationStatus verificationStatus,
            @RequestParam(required = false) CompanyType companyType,
            @RequestParam(required = false) Long ownerUserId,
            @RequestParam(required = false) Long provinceCode,
            @RequestParam(required = false) Instant createdFrom,
            @RequestParam(required = false) Instant createdTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDirection) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDirection);

        return ResponseEntity.ok(ApiResponse.success(
                companyService.getAdminCompanies(keyword, verificationStatus, companyType, ownerUserId, provinceCode,
                        createdFrom, createdTo, pageable),
                "COMPANY_LIST_SUCCESS"));
    }

    @Operation(summary = "Get company detail", description = "Get one company detail for admin")
    @GetMapping("/{companyId}")
    @PreAuthorize("hasAuthority('company_verification_read')")
    public ResponseEntity<ApiResponse<AdminCompanyDetailResponse>> getCompanyById(@PathVariable Long companyId) {
        return ResponseEntity.ok(ApiResponse.success(
                companyService.getAdminCompanyById(companyId),
                "COMPANY_DETAIL_SUCCESS"));
    }

    @Operation(summary = "Get company overview", description = "Return companyId and post statistics only when the caller also has post_admin_read. Does not duplicate the company profile or expose application counts.")
    @GetMapping("/{companyId}/overview")
    @PreAuthorize("hasAuthority('company_verification_read')")
    public ResponseEntity<ApiResponse<AdminCompanyOverviewSummary>> getCompanyOverview(@PathVariable Long companyId) {
        return ResponseEntity.ok(ApiResponse.success(
                adminRead.overview(companyId),
                "COMPANY_OVERVIEW_SUCCESS"));
    }

    @Operation(summary = "Update company verification status", description = "Review the latest PENDING dossier (VERIFIED or REJECTED), reconsider the latest REJECTED dossier (REJECTED to VERIFIED), or revoke VERIFIED to REJECTED. Requires the company expectedVersion and a nonblank note, used as the rejection reason when rejecting. Unsupported transitions return 400 with guidance for the current state. A stale version returns 409.")
    @PatchMapping("/{companyId}/verification-status")
    @PreAuthorize("hasAuthority('company_verification_review')")
    public ResponseEntity<ApiResponse<AdminCompanyDetailResponse>> updateVerificationStatus(
            @PathVariable Long companyId,
            @Valid @RequestBody AdminUpdateCompanyVerificationStatusRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                companyService.updateAdminCompanyVerificationStatus(companyId, request),
                "COMPANY_VERIFICATION_STATUS_UPDATE_SUCCESS"));
    }

    @Operation(summary = "Get company verification histories", description = "Get audit history for all verification reviews of a company")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Company verification histories retrieved successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Company not found")
    })
    @GetMapping("/{companyId}/verification-histories")
    @PreAuthorize("hasAuthority('company_verification_read')")
    public ResponseEntity<ApiResponse<List<CompanyVerificationHistoryResponse>>> getVerificationHistories(@PathVariable Long companyId) {
        return ResponseEntity.ok(ApiResponse.success(
                companyService.getCompanyVerificationHistories(companyId),
                "COMPANY_VERIFICATION_HISTORY_LIST_SUCCESS"));
    }

    private Pageable buildPageable(int page, int size, String sortBy, String sortDirection) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Sort.Direction direction = "asc".equalsIgnoreCase(sortDirection) ? Sort.Direction.ASC : Sort.Direction.DESC;
        return PageRequest.of(safePage, safeSize, Sort.by(direction, normalizeSortBy(sortBy)));
    }

    private String normalizeSortBy(String sortBy) {
        if (sortBy == null || sortBy.isBlank()) {
            return "createdAt";
        }
        return switch (sortBy) {
            case "name", "tradeName", "taxCode", "companyType", "verificationStatus", "createdAt", "lastModifiedAt" -> sortBy;
            case "updatedAt" -> "lastModifiedAt";
            default -> "createdAt";
        };
    }
}
