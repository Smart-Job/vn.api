package org.backend.audit;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.persistence.criteria.Predicate;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.backend.common.exception.BadRequestException;
import java.time.Instant;
import java.util.ArrayList;

@RestController
@RequestMapping("/api/v1/admin/audit-logs")
@Tag(name = "[Admin] [Audit] APIs", description = "Read-only administrative audit trail.")
public class AdminAuditController {
    private final AdminAuditRepository repository;

    public AdminAuditController(AdminAuditRepository repository) {
        this.repository = repository;
    }

    @Operation(summary = "Search Admin audit logs", description = "Read successful Admin actions by actor, action, target and inclusive UTC timestamp range. Page is zero-based; size must be 1..100. No update/delete endpoints.")
    @GetMapping
    @PreAuthorize("hasAuthority('admin_audit_read')")
    public ResponseEntity<ApiResponse<PageResponse<AdminAuditEvent>>> search(
            @RequestParam(required = false) Long actorId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) Long targetId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100 || (from != null && to != null && from.isAfter(to)))
            throw new BadRequestException("Invalid audit search range");
        var result = repository.findAll((root, query, cb) -> {
            var predicates = new ArrayList<Predicate>();
            if (actorId != null) predicates.add(cb.equal(root.get("actorId"), actorId));
            if (action != null) predicates.add(cb.equal(root.get("action"), action));
            if (targetType != null) predicates.add(cb.equal(root.get("targetType"), targetType));
            if (targetId != null) predicates.add(cb.equal(root.get("targetId"), targetId));
            if (from != null) predicates.add(cb.greaterThanOrEqualTo(root.get("occurredAt"), from));
            if (to != null) predicates.add(cb.lessThanOrEqualTo(root.get("occurredAt"), to));
            return cb.and(predicates.toArray(Predicate[]::new));
        }, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "occurredAt", "id")));
        return ResponseEntity.ok(ApiResponse.success(PageResponse.from(result)));
    }
}
