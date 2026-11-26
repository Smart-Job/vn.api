package org.backend.lookup.service;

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

@Service
public class AdminLookupService {
    private final LookupValueRepository values;
    private final AdminAccessPolicy access;
    private final AdminAuditService audit;
    private final jakarta.persistence.EntityManager entities;

    public AdminLookupService(
            LookupValueRepository values,
            AdminAccessPolicy access,
            AdminAuditService audit,
            jakarta.persistence.EntityManager entities) {
        this.values = values;
        this.access = access;
        this.audit = audit;
        this.entities = entities;
    }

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
        if (!code.matches("[A-Z][A-Z0-9_]{0,49}")) {
            throw new BadRequestException(ErrorMessage.LOOKUP_INVALID);
        }
        // Includes soft-deleted rows: a retired identifier must never acquire a new meaning.
        if (values.identifierExists(type, code)) {
            throw new ConflictException(ErrorMessage.LOOKUP_DUPLICATE);
        }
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
        if (before.equals(state(value))) {
            return response(value);
        }
        flushMutation(value);
        audit.record(actor, "LOOKUP_UPDATE", "LOOKUP", id, before, state(value));
        return response(value);
    }

    @Transactional
    public AdminLookupResponse status(Long id, LookupStatusRequest request) {
        User actor = access.beginMutation(LookupPermission.LOOKUP_ADMIN_MANAGE);
        LookupValue value = locked(id, request.getExpectedVersion());
        Boolean active = request.getActive();
        String reason = request.getReason();
        if (active == null || !StringUtils.hasText(reason) || reason.length() > 500) {
            throw new BadRequestException(ErrorMessage.LOOKUP_INVALID);
        }
        if (!active && LookupTypes.isRequiredCode(value.getType(), value.getCode())) {
            throw new BadRequestException(ErrorMessage.LOOKUP_PROTECTED);
        }
        if (value.isActive() == active) {
            throw new ConflictException(ErrorMessage.LOOKUP_MODIFIED);
        }
        Map<String, Object> before = state(value);
        value.setActive(active);
        flushMutation(value);
        Map<String, Object> after = state(value);
        after.put("reason", reason.trim());
        audit.record(actor, value.isActive() ? "LOOKUP_REACTIVATE" : "LOOKUP_RETIRE", "LOOKUP", id, before, after);
        return response(value);
    }

    private LookupValue locked(Long id, Long expectedVersion) {
        LookupValue value = values.findForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.LOOKUP_NOT_FOUND));
        entities.refresh(value, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        LookupTypes.requireManaged(value.getType());
        if (expectedVersion == null || expectedVersion != AdminLookupVersion.from(value)) {
            throw new ConflictException(ErrorMessage.LOOKUP_MODIFIED);
        }
        return value;
    }

    private void flushMutation(LookupValue value) {
        values.saveAndFlush(value);
        entities.refresh(value);
    }

    private void apply(LookupValue value, LookupFieldsRequest request) {
        String name = request.getName();
        Integer displayOrder = request.getDisplayOrder();
        boolean invalidName = !StringUtils.hasText(name) || name.length() > 100;
        boolean invalidDisplayOrder = displayOrder == null || displayOrder < 0 || displayOrder > 1_000_000;
        boolean invalidTranslation = tooLong(request.getNameEn(), 100)
                || tooLong(request.getDescription(), 255) || tooLong(request.getDescriptionEn(), 255);
        if (invalidName || invalidDisplayOrder || invalidTranslation) {
            throw new BadRequestException(ErrorMessage.LOOKUP_INVALID);
        }
        value.setName(name.trim());
        value.setNameEn(clean(request.getNameEn()));
        value.setDescription(clean(request.getDescription()));
        value.setDescriptionEn(clean(request.getDescriptionEn()));
        value.setDisplayOrder(displayOrder);
    }

    private boolean tooLong(String value, int maxLength) {
        return value != null && value.length() > maxLength;
    }

    private String clean(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private AdminLookupResponse response(LookupValue value) {
        return AdminLookupResponse.from(value, AdminLookupVersion.from(value));
    }
    private Map<String, Object> state(LookupValue value) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("type", value.getType());
        result.put("code", value.getCode());
        result.put("name", value.getName());
        result.put("nameEn", value.getNameEn());
        result.put("description", value.getDescription());
        result.put("descriptionEn", value.getDescriptionEn());
        result.put("active", value.isActive());
        result.put("displayOrder", value.getDisplayOrder());
        result.put("version", AdminLookupVersion.from(value));
        return result;
    }
}
