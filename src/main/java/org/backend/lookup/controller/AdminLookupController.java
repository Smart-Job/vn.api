package org.backend.lookup.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.backend.common.response.*;
import org.backend.lookup.dto.request.*;
import org.backend.lookup.dto.response.AdminLookupResponse;
import org.backend.lookup.service.AdminLookupService;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.time.Instant;

@RestController
@RequestMapping("/api/v1/admin/lookups")
@Tag(name = "[Admin] [Lookup] APIs", description = "Manage permitted catalog values without changing identifiers.")
public class AdminLookupController {
    private final AdminLookupService lookups;

    public AdminLookupController(AdminLookupService lookups) {
        this.lookups = lookups;
    }

    @Operation(summary = "List lookup types", description = "List known lookup types and whether Admin can manage their values.")
    @GetMapping("/types") @PreAuthorize("hasAuthority('lookup_admin_read')")
    public ResponseEntity<ApiResponse<List<AdminLookupService.Catalog>>> types() {
        return ResponseEntity.ok(ApiResponse.success(lookups.types(), "LOOKUP_LIST_SUCCESS"));
    }

    @Operation(summary = "Search lookup values", description = "Filter by type, active and keyword; includes inactive values. Page is zero-based; size is clamped to 1..100.")
    @GetMapping @PreAuthorize("hasAuthority('lookup_admin_read')")
    public ResponseEntity<ApiResponse<PageResponse<AdminLookupResponse>>> search(
            @RequestParam(required = false) String type, @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Instant createdFrom, @RequestParam(required = false) Instant createdTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success(lookups.search(type, active, keyword, createdFrom, createdTo,
                PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)),
                        Sort.by("type", "displayOrder", "name", "id"))), "LOOKUP_LIST_SUCCESS"));
    }

    @Operation(summary = "Get lookup value", description = "Read bilingual labels, management flags and the version required for updates.")
    @GetMapping("/{id}") @PreAuthorize("hasAuthority('lookup_admin_read')")
    public ResponseEntity<ApiResponse<AdminLookupResponse>> detail(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(lookups.detail(id), "LOOKUP_DETAIL_SUCCESS"));
    }

    @Operation(summary = "Create lookup value", description = "Create a code in a managed type. Codes are unique within the type, including retired records.")
    @PostMapping @PreAuthorize("hasAuthority('lookup_admin_manage')")
    public ResponseEntity<ApiResponse<AdminLookupResponse>> create(@Valid @RequestBody CreateLookupRequest request) {
        return ResponseEntity.ok(ApiResponse.success(lookups.create(request), "LOOKUP_CREATE_SUCCESS"));
    }

    @Operation(summary = "Update lookup value", description = "Requires expectedVersion. Update labels, descriptions and ordering; type and code cannot change.")
    @PutMapping("/{id}") @PreAuthorize("hasAuthority('lookup_admin_manage')")
    public ResponseEntity<ApiResponse<AdminLookupResponse>> update(@PathVariable Long id, @Valid @RequestBody UpdateLookupRequest request) {
        return ResponseEntity.ok(ApiResponse.success(lookups.update(id, request), "LOOKUP_UPDATE_SUCCESS"));
    }

    @Operation(summary = "Activate or retire lookup value", description = "Requires expectedVersion, active and reason. Retires without deleting references; required OTHER codes cannot be retired.")
    @PatchMapping("/{id}/status") @PreAuthorize("hasAuthority('lookup_admin_manage')")
    public ResponseEntity<ApiResponse<AdminLookupResponse>> status(@PathVariable Long id, @Valid @RequestBody LookupStatusRequest request) {
        return ResponseEntity.ok(ApiResponse.success(lookups.status(id, request), "LOOKUP_STATUS_SUCCESS"));
    }
}
