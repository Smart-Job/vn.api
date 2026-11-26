package org.backend.dashboard;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.backend.common.response.ApiResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDate;
import org.backend.common.response.PageResponse;

@RestController
@RequestMapping("/api/v1/employer/dashboard")
@PreAuthorize("hasRole('EMPLOYER')")
@Tag(name = "[Employer] [Dashboard] APIs", description = "Dashboard summary for the authenticated employer")
public class EmployerDashboardController {
    private final EmployerDashboardService service;
    private final EmployerDashboardReadService details;

    public EmployerDashboardController(
            EmployerDashboardService service,
            EmployerDashboardReadService details) {
        this.service = service;
        this.details = details;
    }

    @GetMapping("/tasks")
    @Operation(summary = "Việc tuyển dụng cần xử lý hiện tại",
            description = "Current company-owned APPLIED applications, future OPEN interviews and public posts expiring within 7 days. Counts are independent of previewLimit (1..20, default 5). Includes previous recruitment rounds that still need handling. This endpoint has no chart date filter. Requires an employer with a company.")
    public ResponseEntity<ApiResponse<EmployerDashboardDetails.Tasks>> tasks(
            @RequestParam(defaultValue="5") int previewLimit) {
        return readResponse(details.tasks(previewLimit));
    }

    @GetMapping("/applications")
    @Operation(summary = "Hồ sơ nhận được trong khoảng ngày đã chọn",
            description = "Vietnam calendar dates from/to are inclusive; default last 30 days, maximum 366, no future end date. DAY/MONTH series includes zero buckets. Optional postId must belong to the caller; recruitmentRound>=1 requires postId. Omitted round means all rounds. Counts applications by submission time, including rejected/withdrawn applications; it counts submissions rather than unique people.")
    public ResponseEntity<ApiResponse<EmployerDashboardDetails.Applications>> applications(
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue="DAY") DashboardPeriod.GroupBy groupBy,
            @RequestParam(required=false) Long postId,
            @RequestParam(required=false) Integer recruitmentRound) {
        return readResponse(details.applications(from,to,groupBy,postId,recruitmentRound));
    }

    @GetMapping("/posts")
    @Operation(summary = "Hiệu quả từng bài và đợt tuyển",
            description = "Company-owned posts, page>=0 and size=1..100. One row per post using its latest recruitment round by default; round is null for an unpublished draft. Select postId and recruitmentRound to inspect a historical round. Application and HIRED totals cover the whole selected round and are independent of chart dates. Remaining positions never go below zero. Accepting applications also checks publication holds, verification and deadlines. Historical rows do not expose the current round's expiry date.")
    public ResponseEntity<ApiResponse<PageResponse<EmployerDashboardDetails.Performance>>> posts(
            @RequestParam(required=false) Long postId,
            @RequestParam(required=false) Integer recruitmentRound,
            @RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size) {
        return readResponse(details.performance(postId,recruitmentRound,page,size));
    }

    private <T> ResponseEntity<ApiResponse<T>> readResponse(T value) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.success(value));
    }

    @GetMapping("/overview")
    @Operation(summary = "Get the current employer dashboard overview",
            description = "Returns this employer's company verification state, job post counts, application counts by status, and upcoming interview count.")
    public ResponseEntity<ApiResponse<EmployerDashboardOverviewResponse>> overview() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(service.overview(), "EMPLOYER_DASHBOARD_OVERVIEW_SUCCESS"));
    }
}
