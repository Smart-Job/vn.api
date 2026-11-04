package org.backend.dashboard;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/employer/dashboard")
@PreAuthorize("hasRole('EMPLOYER')")
@Tag(name = "[Employer] [Dashboard] APIs", description = "Dashboard summary for the authenticated employer")
public class EmployerDashboardController {
    private final EmployerDashboardService service;

    @GetMapping("/overview")
    @Operation(summary = "Get the current employer dashboard overview",
            description = "Returns this employer's company verification state, job post counts, application counts by status, and upcoming interview count.")
    public ResponseEntity<ApiResponse<EmployerDashboardOverviewResponse>> overview() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(service.overview(), "EMPLOYER_DASHBOARD_OVERVIEW_SUCCESS"));
    }
}
