package org.backend.company.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.company.dto.request.ApproveCompanyVerificationRequest;
import org.backend.company.dto.request.RejectCompanyVerificationRequest;
import org.backend.company.dto.response.CompanyVerificationHistoryResponse;
import org.backend.company.dto.response.CompanyVerificationRequestResponse;
import org.backend.company.service.CompanyService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/company-verification-requests")
@Tag(name = "[Admin] [Company Verification] APIs", description = "Company verification review endpoints for Admin")
public class AdminCompanyVerificationController {

    private final CompanyService companyService;

    @Operation(summary = "Approve company verification request", description = "Approve a pending company verification request")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Company verification request approved successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Request was already reviewed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Verification request not found")
    })
    @PostMapping("/{requestId}/approve")
    @PreAuthorize("hasAuthority('company_verification_review')")
    public ResponseEntity<ApiResponse<CompanyVerificationRequestResponse>> approve(
            @PathVariable Long requestId,
            @Valid @RequestBody(required = false) ApproveCompanyVerificationRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                companyService.approveCompanyVerificationRequest(requestId, request),
                "COMPANY_VERIFICATION_APPROVE_SUCCESS"));
    }

    @Operation(summary = "Reject company verification request", description = "Reject a pending company verification request")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Company verification request rejected successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request or request was already reviewed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Verification request not found")
    })
    @PostMapping("/{requestId}/reject")
    @PreAuthorize("hasAuthority('company_verification_review')")
    public ResponseEntity<ApiResponse<CompanyVerificationRequestResponse>> reject(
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
