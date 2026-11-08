package org.backend.company.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.company.dto.response.PublicCompanyResponse;
import org.backend.company.dto.response.PublicCompanyCardResponse;
import org.backend.company.service.PublicCompanyService;
import org.backend.post.dto.response.EmployerPostResponse;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.time.Instant;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/companies")
@Tag(name = "[Public] [Company] APIs", description = "Public company pages")
public class PublicCompanyController {
    private final PublicCompanyService publicCompanyService;

    @Operation(summary = "Featured hiring companies", description = "Verified companies with open jobs, ordered by current plan priority then open job count. Default 8, maximum 20.")
    @GetMapping("/featured")
    public ResponseEntity<ApiResponse<List<PublicCompanyCardResponse>>> featured(
            @RequestParam(required = false) Integer limit) {
        return ResponseEntity.ok(ApiResponse.success(publicCompanyService.featured(limit), "PUBLIC_COMPANY_LIST_SUCCESS"));
    }

    @Operation(summary = "Search companies", description = "Verified companies matching registered or trade name, ordered by current plan priority then open job count. Default page 0, size 20, maximum size 100.")
    @GetMapping("/search")
    public ResponseEntity<ApiResponse<Page<PublicCompanyCardResponse>>> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Instant createdFrom,
            @RequestParam(required = false) Instant createdTo,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ResponseEntity.ok(ApiResponse.success(publicCompanyService.search(keyword, createdFrom, createdTo, page, size),
                "PUBLIC_COMPANY_LIST_SUCCESS"));
    }

    @Operation(summary = "Get public company page", description = "Verified company profile and number of open jobs")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<PublicCompanyResponse>> getCompany(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(publicCompanyService.getCompany(id), "COMPANY_DETAIL_SUCCESS"));
    }

    @Operation(summary = "Get company jobs", description = "Open jobs of a verified company, newest first")
    @GetMapping("/{id}/posts")
    public ResponseEntity<ApiResponse<Page<EmployerPostResponse>>> getOpenPosts(
            @PathVariable Long id,
            @RequestParam(required = false) Instant createdFrom,
            @RequestParam(required = false) Instant createdTo,
            @RequestParam(required = false) Instant postedFrom,
            @RequestParam(required = false) Instant postedTo,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ResponseEntity.ok(ApiResponse.success(
                publicCompanyService.getOpenPosts(id, createdFrom, createdTo, postedFrom, postedTo, page, size), "PUBLIC_POST_LIST_SUCCESS"));
    }
}
