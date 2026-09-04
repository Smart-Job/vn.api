package org.backend.company.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.company.dto.response.CompanyVerificationHistoryResponse;
import org.backend.company.service.CompanyService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/companies")
@Tag(name = "[Admin] [Company] APIs", description = "Company management endpoints for Admin")
public class AdminCompanyController {

    private final CompanyService companyService;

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
}
