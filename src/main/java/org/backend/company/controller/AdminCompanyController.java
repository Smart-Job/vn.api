package org.backend.company.controller;

import org.backend.company.dto.request.admin.AdminUpdateCompanyRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.backend.company.dto.request.admin.AdminUpdateCompanyVerificationStatusRequest;
import org.backend.company.dto.response.CompanyVerificationHistoryResponse;
import org.backend.company.dto.response.admin.AdminCompanyDetailResponse;
import org.backend.company.dto.response.admin.AdminCompanyOverviewResponse;
import org.backend.company.dto.response.admin.AdminCompanySummaryResponse;
import org.backend.company.enums.CompanyType;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.company.service.CompanyService;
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

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/companies")
@Tag(name = "[Admin] [Company] APIs", description = "Company management endpoints for Admin")
public class AdminCompanyController {

    private static final int MAX_PAGE_SIZE = 100;

    private final CompanyService companyService;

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
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDirection) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDirection);

        return ResponseEntity.ok(ApiResponse.success(
                companyService.getAdminCompanies(keyword, verificationStatus, companyType, ownerUserId, provinceCode, pageable),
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

    @Operation(summary = "Get company overview", description = "Get admin overview counters for a company")
    @GetMapping("/{companyId}/overview")
    @PreAuthorize("hasAuthority('company_verification_read')")
    public ResponseEntity<ApiResponse<AdminCompanyOverviewResponse>> getCompanyOverview(@PathVariable Long companyId) {
        return ResponseEntity.ok(ApiResponse.success(
                companyService.getAdminCompanyOverview(companyId),
                "COMPANY_OVERVIEW_SUCCESS"));
    }

    @Operation(summary = "Update company", description = "Update company profile for admin")
    @PatchMapping("/{companyId}")
    @PreAuthorize("hasAuthority('company_profile_update')")
    public ResponseEntity<ApiResponse<AdminCompanyDetailResponse>> updateCompany(
            @PathVariable Long companyId,
            @Valid @RequestBody AdminUpdateCompanyRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                companyService.updateAdminCompany(companyId, request),
                "COMPANY_UPDATE_SUCCESS"));
    }

    @Operation(summary = "Update company verification status", description = "Revoke VERIFIED to REJECTED only; requires expectedVersion and a nonblank note. Approve through a verification request.")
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
