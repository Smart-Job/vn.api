package org.backend.company.controller;

import org.backend.common.response.PageResponse;
import org.backend.company.enums.CompanyVerificationRequestStatus;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.backend.common.response.ApiResponse;
import org.backend.company.dto.request.ApproveCompanyVerificationRequest;
import org.backend.company.dto.request.RejectCompanyVerificationRequest;
import org.backend.company.dto.response.CompanyVerificationHistoryResponse;
import org.backend.company.dto.response.admin.AdminCompanyVerificationRequestResponse;
import org.backend.company.service.CompanyService;
import org.backend.company.service.AdminCompanyReadService;
import org.backend.company.dto.response.admin.AdminCompanyVerificationDossierResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.time.Instant;

@RestController
@RequestMapping("/api/v1/admin/company-verification-requests")
@Tag(name = "[Admin] [Company Verification] APIs", description = "Company verification review endpoints for Admin")
public class AdminCompanyVerificationController {

    private final CompanyService companyService;
    private final AdminCompanyReadService adminRead;

    public AdminCompanyVerificationController(
            CompanyService companyService,
            AdminCompanyReadService adminRead) {
        this.companyService = companyService;
        this.adminRead = adminRead;
    }

    @Operation(summary = "Search company verification requests", description = "Pending queue by default; filter status, companyId and keyword; page starts at zero")
    @GetMapping
    @PreAuthorize("hasAuthority('company_verification_read')")
    public ResponseEntity<ApiResponse<PageResponse<AdminCompanyVerificationRequestResponse>>> search(
            @RequestParam(defaultValue = "PENDING") CompanyVerificationRequestStatus status,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Instant submittedFrom,
            @RequestParam(required = false) Instant submittedTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)),
                Sort.by("submittedAt").ascending().and(Sort.by("id")));
        return ResponseEntity.ok(ApiResponse.success(companyService.getAdminVerificationRequests(status, companyId, keyword,
                submittedFrom, submittedTo, pageable), "COMPANY_VERIFICATION_QUEUE_SUCCESS"));
    }

    @Operation(summary = "Get verification dossier", description = "Company, submitted document reference and request version. Load decision history separately at /{requestId}/histories; download documents using the protected File API")
    @GetMapping("/{requestId}")
    @PreAuthorize("hasAuthority('company_verification_read')")
    public ResponseEntity<ApiResponse<AdminCompanyVerificationDossierResponse>> detail(@PathVariable Long requestId) {
        return ResponseEntity.ok(ApiResponse.success(adminRead.dossier(requestId), "COMPANY_VERIFICATION_DETAIL_SUCCESS"));
    }

    @Operation(summary = "Approve company verification request", description = "Approve a pending company verification request")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Company verification request approved successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Stale version or request was already reviewed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Verification request not found")
    })
    @PostMapping("/{requestId}/approve")
    @PreAuthorize("hasAuthority('company_verification_review')")
    public ResponseEntity<ApiResponse<AdminCompanyVerificationRequestResponse>> approve(
            @PathVariable Long requestId,
            @Valid @RequestBody ApproveCompanyVerificationRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                companyService.approveCompanyVerificationRequest(requestId, request),
                "COMPANY_VERIFICATION_APPROVE_SUCCESS"));
    }

    @Operation(summary = "Reject company verification request", description = "Reject a pending company verification request")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Company verification request rejected successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request or missing rejection reason"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Stale version or request was already reviewed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Verification request not found")
    })
    @PostMapping("/{requestId}/reject")
    @PreAuthorize("hasAuthority('company_verification_review')")
    public ResponseEntity<ApiResponse<AdminCompanyVerificationRequestResponse>> reject(
            @PathVariable Long requestId,
            @Valid @RequestBody RejectCompanyVerificationRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                companyService.rejectCompanyVerificationRequest(requestId, request),
                "COMPANY_VERIFICATION_REJECT_SUCCESS"));
    }

    @Operation(summary = "Get company verification request histories", description = "Get audit history for a company verification request")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Company verification request histories retrieved successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Verification request not found")
    })
    @GetMapping("/{requestId}/histories")
    @PreAuthorize("hasAuthority('company_verification_read')")
    public ResponseEntity<ApiResponse<List<CompanyVerificationHistoryResponse>>> getHistories(@PathVariable Long requestId) {
        return ResponseEntity.ok(ApiResponse.success(
                companyService.getCompanyVerificationRequestHistories(requestId),
                "COMPANY_VERIFICATION_HISTORY_LIST_SUCCESS"));
    }
}
