package org.backend.lookup.service;

import lombok.RequiredArgsConstructor;
import org.backend.audit.AdminAuditService;
import org.backend.common.exception.*;
import org.backend.common.response.PageResponse;
import org.backend.lookup.constant.LookupTypes;
import org.backend.lookup.dto.request.*;
import org.backend.lookup.dto.response.AdminLookupResponse;
import org.backend.lookup.entity.LookupValue;
import org.backend.lookup.permissions.LookupPermission;
import org.backend.lookup.repository.LookupValueRepository;
import org.backend.role.service.AdminAccessPolicy;
import org.backend.user.entity.User;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import java.util.*;

@Service @RequiredArgsConstructor
public class AdminLookupService {
    private final LookupValueRepository values;
    private final AdminAccessPolicy access;
    private final AdminAuditService audit;
    private final jakarta.persistence.EntityManager entities;

    public record Catalog(String type, boolean managed) {}

    @Transactional(readOnly = true)
    public List<Catalog> types() {
        access.requireAdmin(LookupPermission.LOOKUP_ADMIN_READ);
        return LookupTypes.ALL.stream().sorted().map(t -> new Catalog(t, LookupTypes.isManaged(t))).toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminLookupResponse> search(String type, Boolean active, String keyword,
            java.time.Instant createdFrom, java.time.Instant createdTo, Pageable pageable) {
        org.backend.common.dto.BaseFilter.validateRange(createdFrom, createdTo, "createdFrom/createdTo");
        access.requireAdmin(LookupPermission.LOOKUP_ADMIN_READ);
        String normalizedType = StringUtils.hasText(type) ? LookupTypes.requireKnown(type) : null;
        if (keyword != null && keyword.length() > 100) throw new BadRequestException(ErrorMessage.LOOKUP_INVALID);
        Specification<LookupValue> spec = (root, query, cb) -> {
            var predicates = new ArrayList<jakarta.persistence.criteria.Predicate>();
            if (normalizedType != null) predicates.add(cb.equal(root.get("type"), normalizedType));
            if (active != null) predicates.add(cb.equal(root.get("active"), active));
            if (createdFrom != null) predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), createdFrom));
            if (createdTo != null) predicates.add(cb.lessThan(root.get("createdAt"), createdTo));
            if (StringUtils.hasText(keyword)) {
                String pattern = "%" + keyword.trim().toLowerCase(Locale.ROOT)
                        .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
                predicates.add(cb.or(cb.like(cb.lower(root.get("code")), pattern, '\\'),
                        cb.like(cb.lower(root.get("name")), pattern, '\\'), cb.like(cb.lower(root.get("nameEn")), pattern, '\\')));
            }
            return cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        return PageResponse.from(values.findAll(spec, pageable).map(this::response));
    }

    public PageResponse<AdminLookupResponse> search(String type, Boolean active, String keyword, Pageable pageable) {
        return search(type, active, keyword, null, null, pageable);
    }

    @Transactional(readOnly = true)
    public AdminLookupResponse detail(Long id) {
        access.requireAdmin(LookupPermission.LOOKUP_ADMIN_READ);
        return response(values.findById(id).orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.LOOKUP_NOT_FOUND)));
    }

    @Transactional
    public AdminLookupResponse create(CreateLookupRequest request) {
        User actor = access.beginMutation(LookupPermission.LOOKUP_ADMIN_MANAGE);
        String type = LookupTypes.requireManaged(request.getType());
        String code = request.getCode() == null ? "" : request.getCode().trim().toUpperCase(Locale.ROOT);
        if (!code.matches("[A-Z][A-Z0-9_]{0,49}")) throw new BadRequestException(ErrorMessage.LOOKUP_INVALID);
        // Includes soft-deleted rows: a retired identifier must never acquire a new meaning.
        if (values.identifierExists(type, code)) throw new ConflictException(ErrorMessage.LOOKUP_DUPLICATE);
        LookupValue value = LookupValue.builder().type(type).code(code).active(true).build();
        apply(value, request);
        values.saveAndFlush(value);
        entities.refresh(value);
        audit.record(actor, "LOOKUP_CREATE", "LOOKUP", value.getId(), Map.of(), state(value));
        return response(value);
    }

    @Transactional
    public AdminLookupResponse update(Long id, UpdateLookupRequest request) {
        User actor = access.beginMutation(LookupPermission.LOOKUP_ADMIN_MANAGE);
        LookupValue value = locked(id, request.getExpectedVersion());
        Map<String, Object> before = state(value);
        apply(value, request);
        if (before.equals(state(value))) return response(value);
        flushMutation(value);
        audit.record(actor, "LOOKUP_UPDATE", "LOOKUP", id, before, state(value));
        return response(value);
    }

    @Transactional
    public AdminLookupResponse status(Long id, LookupStatusRequest request) {
        User actor = access.beginMutation(LookupPermission.LOOKUP_ADMIN_MANAGE);
        LookupValue value = locked(id, request.getExpectedVersion());
        if (request.getActive() == null || !StringUtils.hasText(request.getReason()) || request.getReason().length() > 500)
            throw new BadRequestException(ErrorMessage.LOOKUP_INVALID);
        if (!request.getActive() && LookupTypes.isRequiredCode(value.getType(), value.getCode()))
            throw new BadRequestException(ErrorMessage.LOOKUP_PROTECTED);
        if (value.isActive() == request.getActive()) throw new ConflictException(ErrorMessage.LOOKUP_MODIFIED);
        Map<String, Object> before = state(value);
        value.setActive(request.getActive());
        flushMutation(value);
        Map<String, Object> after = state(value);
        after.put("reason", request.getReason().trim());
        audit.record(actor, value.isActive() ? "LOOKUP_REACTIVATE" : "LOOKUP_RETIRE", "LOOKUP", id, before, after);
        return response(value);
    }

    private LookupValue locked(Long id, Long version) {
        LookupValue v = values.findForUpdate(id).orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.LOOKUP_NOT_FOUND));
        entities.refresh(v, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        LookupTypes.requireManaged(v.getType());
        if (version == null || version != AdminLookupVersion.from(v)) throw new ConflictException(ErrorMessage.LOOKUP_MODIFIED);
        return v;
    }

    private void flushMutation(LookupValue value) {
        values.saveAndFlush(value);
        entities.refresh(value);
    }

    private void apply(LookupValue v, LookupFieldsRequest r) {
        if (!StringUtils.hasText(r.getName()) || r.getName().length() > 100 || r.getDisplayOrder() == null
                || r.getDisplayOrder() < 0 || r.getDisplayOrder() > 1000000
                || tooLong(r.getNameEn(), 100) || tooLong(r.getDescription(), 255) || tooLong(r.getDescriptionEn(), 255))
            throw new BadRequestException(ErrorMessage.LOOKUP_INVALID);
        v.setName(r.getName().trim()); v.setNameEn(clean(r.getNameEn()));
        v.setDescription(clean(r.getDescription())); v.setDescriptionEn(clean(r.getDescriptionEn()));
        v.setDisplayOrder(r.getDisplayOrder());
    }
    private boolean tooLong(String v, int max) { return v != null && v.length() > max; }
    private String clean(String v) { return StringUtils.hasText(v) ? v.trim() : null; }
    private AdminLookupResponse response(LookupValue value) {
        return AdminLookupResponse.from(value, AdminLookupVersion.from(value));
    }
    private Map<String, Object> state(LookupValue v) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("type", v.getType()); result.put("code", v.getCode()); result.put("name", v.getName());
        result.put("nameEn", v.getNameEn()); result.put("description", v.getDescription());
        result.put("descriptionEn", v.getDescriptionEn()); result.put("active", v.isActive());
        result.put("displayOrder", v.getDisplayOrder()); result.put("version", AdminLookupVersion.from(v));
        return result;
    }
}
