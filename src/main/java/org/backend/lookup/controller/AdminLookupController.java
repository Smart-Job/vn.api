package org.backend.lookup.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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

@RestController @RequiredArgsConstructor
@RequestMapping("/api/v1/admin/lookups")
public class AdminLookupController {
    private final AdminLookupService lookups;

    @GetMapping("/types") @PreAuthorize("hasAuthority('lookup_admin_read')")
    public ResponseEntity<ApiResponse<List<AdminLookupService.Catalog>>> types() {
        return ResponseEntity.ok(ApiResponse.success(lookups.types(), "LOOKUP_LIST_SUCCESS"));
    }

    @GetMapping @PreAuthorize("hasAuthority('lookup_admin_read')")
    public ResponseEntity<ApiResponse<PageResponse<AdminLookupResponse>>> search(
            @RequestParam(required = false) String type, @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) String keyword, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success(lookups.search(type, active, keyword,
                PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)),
                        Sort.by("type", "displayOrder", "name", "id"))), "LOOKUP_LIST_SUCCESS"));
    }

    @GetMapping("/{id}") @PreAuthorize("hasAuthority('lookup_admin_read')")
    public ResponseEntity<ApiResponse<AdminLookupResponse>> detail(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(lookups.detail(id), "LOOKUP_DETAIL_SUCCESS"));
    }

    @PostMapping @PreAuthorize("hasAuthority('lookup_admin_manage')")
    public ResponseEntity<ApiResponse<AdminLookupResponse>> create(@Valid @RequestBody CreateLookupRequest request) {
        return ResponseEntity.ok(ApiResponse.success(lookups.create(request), "LOOKUP_CREATE_SUCCESS"));
    }

    @PutMapping("/{id}") @PreAuthorize("hasAuthority('lookup_admin_manage')")
    public ResponseEntity<ApiResponse<AdminLookupResponse>> update(@PathVariable Long id, @Valid @RequestBody UpdateLookupRequest request) {
        return ResponseEntity.ok(ApiResponse.success(lookups.update(id, request), "LOOKUP_UPDATE_SUCCESS"));
    }

    @PatchMapping("/{id}/status") @PreAuthorize("hasAuthority('lookup_admin_manage')")
    public ResponseEntity<ApiResponse<AdminLookupResponse>> status(@PathVariable Long id, @Valid @RequestBody LookupStatusRequest request) {
        return ResponseEntity.ok(ApiResponse.success(lookups.status(id, request), "LOOKUP_STATUS_SUCCESS"));
    }
}
