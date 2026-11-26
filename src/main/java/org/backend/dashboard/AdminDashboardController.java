package org.backend.dashboard;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.backend.common.response.ApiResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/admin/dashboard")
@Tag(name = "[Admin] Dashboard", description = "Read-only platform statistics, scoped by existing resource permissions")
public class AdminDashboardController {
    private final AdminDashboardService service;

    public AdminDashboardController(AdminDashboardService service) {
        this.service = service;
    }

    @GetMapping("/accounts")
    @PreAuthorize("hasAuthority('internal_user_read')")
    @Operation(summary = "Account totals and accounts created per day/month")
    public ResponseEntity<ApiResponse<DashboardResponse<DashboardResponse.Accounts>>> accounts(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "DAY") DashboardPeriod.GroupBy groupBy) {
        return response(service.accounts(from, to, groupBy));
    }

    @GetMapping("/companies")
    @PreAuthorize("hasAuthority('company_verification_read')")
    @Operation(summary = "Company totals, creation trend and current verification backlog")
    public ResponseEntity<ApiResponse<DashboardResponse<DashboardResponse.Companies>>> companies(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "DAY") DashboardPeriod.GroupBy groupBy,
            @RequestParam(defaultValue = "5") int pendingLimit) {
        return response(service.companies(from, to, groupBy, pendingLimit));
    }

    @GetMapping("/posts")
    @PreAuthorize("hasAuthority('post_admin_read')")
    @Operation(summary = "Post totals, visible posts, creation trend and current moderation backlog",
            description = "newInPeriod and series count newly created posts, including drafts. Reopening a recruitment round does not create a post. visibleHighRiskNow counts public posts assessed HIGH; open /admin/posts/search with visibleHighRiskOnly=true.")
    public ResponseEntity<ApiResponse<DashboardResponse<DashboardResponse.Posts>>> posts(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "DAY") DashboardPeriod.GroupBy groupBy,
            @RequestParam(defaultValue = "5") int pendingLimit) {
        return response(service.posts(from, to, groupBy, pendingLimit));
    }

    @GetMapping("/applications")
    @PreAuthorize("hasAuthority('application_admin_read')")
    @Operation(summary = "Application totals, creation trend and current status of the selected creation cohort")
    public ResponseEntity<ApiResponse<DashboardResponse<DashboardResponse.Applications>>> applications(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "DAY") DashboardPeriod.GroupBy groupBy) {
        return response(service.applications(from, to, groupBy));
    }

    private <T> ResponseEntity<ApiResponse<T>> response(T data) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.success(data));
    }
}
