package org.backend.lookup.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.lookup.dto.response.LookupValueResponse;
import org.backend.lookup.service.LookupService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/lookups")
@Tag(name = "[Lookup] APIs", description = "Common lookup values")
public class LookupController {

    private final LookupService lookupService;

    @Operation(summary = "Resolve existing lookup references", description = "Includes inactive codes for labels. Do not use as selectable options. Maximum 100 codes.")
    @GetMapping("/{type}/resolve")
    public ResponseEntity<ApiResponse<List<LookupValueResponse>>> resolveReferences(@PathVariable String type,
            @org.springframework.web.bind.annotation.RequestParam List<String> codes) {
        if (codes.isEmpty() || codes.size() > 100 || codes.stream().anyMatch(c -> c == null || !c.trim().matches("[A-Za-z][A-Za-z0-9_]{0,49}")))
            throw new org.backend.common.exception.BadRequestException(org.backend.common.exception.ErrorMessage.LOOKUP_INVALID);
        return ResponseEntity.ok(ApiResponse.success(lookupService.resolveReferences(type, codes), "LOOKUP_LIST_SUCCESS"));
    }

    @Operation(summary = "Get lookup values by type", description = "Get active lookup values for a lookup type")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Lookup values retrieved successfully")
    })
    @GetMapping("/{type}")
    public ResponseEntity<ApiResponse<List<LookupValueResponse>>> getActiveValues(@PathVariable String type) {
        return ResponseEntity.ok(ApiResponse.success(lookupService.getActiveValues(type), "LOOKUP_LIST_SUCCESS"));
    }
}
