package org.backend.company.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.company.dto.request.SubmitCompanyVerificationRequest;
import org.backend.company.dto.request.UpdateCompanyRequest;
import org.backend.company.dto.response.CompanyResponse;
import org.backend.company.dto.response.CompanyVerificationRequestResponse;
import org.backend.company.service.CompanyService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/employer/company")
@Tag(name = "[Employer] [Company] APIs", description = "Employer company profile endpoints")
public class CompanyController {

    private final CompanyService companyService;

    @Operation(summary = "Get current employer company", description = "Get the company attached to the current employer account")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Company retrieved successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Not an employer account")
    })
    @GetMapping
    @PreAuthorize("hasRole('EMPLOYER')")
    public ResponseEntity<ApiResponse<CompanyResponse>> getCurrentEmployerCompany() {
        return ResponseEntity.ok(ApiResponse.success(
                companyService.getCurrentEmployerCompany(),
                "COMPANY_DETAIL_SUCCESS"));
    }

    @Operation(summary = "Update current employer company", description = "Update company profile shown on employer job posts")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Company updated successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid input"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Not an employer account")
    })
    @PutMapping
    @PreAuthorize("hasRole('EMPLOYER')")
    public ResponseEntity<ApiResponse<CompanyResponse>> updateCurrentEmployerCompany(
            @Valid @RequestBody UpdateCompanyRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                companyService.updateCurrentEmployerCompany(request),
                "COMPANY_UPDATE_SUCCESS"));
    }

    @Operation(summary = "Submit business registration", description = "Submit business registration document for company verification")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Business registration submitted successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Company profile is incomplete or invalid input"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Not an employer account"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "A pending verification request already exists")
    })
    @PostMapping("/business-registration")
    @PreAuthorize("hasRole('EMPLOYER')")
    public ResponseEntity<ApiResponse<CompanyVerificationRequestResponse>> submitBusinessRegistration(
            @Valid @RequestBody SubmitCompanyVerificationRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                companyService.submitBusinessRegistration(request),
                "COMPANY_VERIFICATION_REQUEST_SUBMIT_SUCCESS"));
    }
}
