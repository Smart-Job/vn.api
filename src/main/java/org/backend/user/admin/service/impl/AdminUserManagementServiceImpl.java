package org.backend.user.admin.service.impl;

import jakarta.persistence.criteria.Predicate;
import org.backend.audit.AdminAuditService;
import org.backend.auth.repository.RefreshTokenRepository;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.response.PageResponse;
import org.backend.company.entity.Company;
import org.backend.company.repository.CompanyRepository;
import org.backend.company.permissions.CompanyPermission;
import org.backend.post.permissions.PostPermission;
import org.backend.post.enums.PostStatus;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.role.service.AdminAccessPolicy;
import org.backend.permission.permissions.UserPermission;
import org.backend.user.admin.dto.request.AccountActionReason;
import org.backend.user.admin.dto.request.AdminUpdateUserStatusRequest;
import org.backend.user.admin.dto.response.AdminUserDetailResponse;
import org.backend.user.admin.dto.response.AdminUserOverviewResponse;
import org.backend.user.admin.dto.response.AdminUserSummaryResponse;
import org.backend.user.admin.service.AdminUserManagementService;
import org.backend.user.admin.service.AdminUserRelatedResources;
import org.backend.user.admin.service.AdminUserState;
import org.backend.user.admin.service.AdminUserReadToken;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
public class AdminUserManagementServiceImpl implements AdminUserManagementService {

    private static final Set<AccountActionReason> REACTIVATION_REASONS = Set.of(
            AccountActionReason.APPEAL_ACCEPTED, AccountActionReason.ACCOUNT_RECOVERED,
            AccountActionReason.USER_REQUEST);
    private static final Set<AccountActionReason> DEACTIVATION_REASONS = Set.of(
            AccountActionReason.POLICY_VIOLATION, AccountActionReason.SECURITY_INCIDENT,
            AccountActionReason.USER_REQUEST);

    private final UserRepository userRepository;
    private final AdminAccessPolicy access;
    private final AdminAuditService audit;
    private final CompanyRepository companyRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final EmployerPostRepository employerPostRepository;
    private final AdminUserState userState;

    public AdminUserManagementServiceImpl(
            UserRepository userRepository,
            AdminAccessPolicy access,
            AdminAuditService audit,
            CompanyRepository companyRepository,
            RefreshTokenRepository refreshTokenRepository,
            EmployerPostRepository employerPostRepository,
            AdminUserState userState) {
        this.userRepository = userRepository;
        this.access = access;
        this.audit = audit;
        this.companyRepository = companyRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.employerPostRepository = employerPostRepository;
        this.userState = userState;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminUserSummaryResponse> getUsers(
            String keyword,
            UserRole role,
            Boolean active,
            Boolean emailVerified,
            Pageable pageable) {
        return getUsers(keyword, role, active, emailVerified, null, null, null, null, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminUserSummaryResponse> getUsers(
            String keyword,
            UserRole role,
            Boolean active,
            Boolean emailVerified,
            Instant createdFrom,
            Instant createdTo,
            Instant lastLoginFrom,
            Instant lastLoginTo,
            Pageable pageable) {
        access.requireAdmin(UserPermission.INTERNAL_USER_READ);
        validateRange(createdFrom, createdTo, "createdFrom/createdTo");
        validateRange(lastLoginFrom, lastLoginTo, "lastLoginFrom/lastLoginTo");
        if (keyword != null && keyword.length() > 200) {
            throw new BadRequestException("keyword must not exceed 200 characters");
        }

        String normalizedKeyword = StringUtils.hasText(keyword) ? keyword.trim() : null;
        Specification<User> filters = buildUserSearchSpec(
                normalizedKeyword, role, active, emailVerified, createdFrom, createdTo, lastLoginFrom, lastLoginTo);
        Page<User> page = findUserPage(filters, pageable);
        Map<Long, CompanyRepository.AdminOwnerSummary> companies = loadPageCompanySummaries(page);

        return PageResponse.from(page.map(user -> {
            CompanyRepository.AdminOwnerSummary company = companies.get(user.getId());
            return AdminUserSummaryResponse.from(user, company == null ? null : company.getCompanyId(),
                    company == null ? null : company.getCompanyName());
        }));
    }

    private Page<User> findUserPage(Specification<User> filters, Pageable pageable) {
        Sort.Order loginOrder = pageable.getSort().getOrderFor("lastLoginAt");
        if (loginOrder == null) {
            return userRepository.findAll(filters, pageable);
        }

        // Criteria sorting needs an explicit expression to place null login times last.
        Specification<User> loginSort = (root, query, criteriaBuilder) -> {
            if (query != null && query.getResultType() != Long.class && query.getResultType() != long.class) {
                var missingLogin = criteriaBuilder.<Integer>selectCase()
                        .when(criteriaBuilder.isNull(root.get("lastLoginAt")), 1)
                        .otherwise(0);
                boolean ascending = loginOrder.isAscending();
                query.orderBy(
                        criteriaBuilder.asc(missingLogin),
                        ascending ? criteriaBuilder.asc(root.get("lastLoginAt")) : criteriaBuilder.desc(root.get("lastLoginAt")),
                        ascending ? criteriaBuilder.asc(root.get("id")) : criteriaBuilder.desc(root.get("id")));
            }
            return criteriaBuilder.conjunction();
        };
        Pageable pageWithoutSort = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return userRepository.findAll(filters.and(loginSort), pageWithoutSort);
    }

    private Map<Long, CompanyRepository.AdminOwnerSummary> loadPageCompanySummaries(Page<User> page) {
        List<Long> userIds = page.getContent().stream().map(User::getId).toList();
        if (userIds.isEmpty()) {
            return Map.of();
        }

        // Load role collections after pagination so the database can apply the page limit.
        userRepository.findAdminPageUsersWithRoles(userIds);
        Map<Long, CompanyRepository.AdminOwnerSummary> companies = new HashMap<>();
        for (CompanyRepository.AdminOwnerSummary company : companyRepository.findAdminSummariesByOwnerIds(userIds)) {
            companies.put(company.getOwnerId(), company);
        }
        return companies;
    }

    @Override
    @Transactional(readOnly = true)
    public AdminUserDetailResponse getUserById(Long userId) {
        access.requireAdmin(UserPermission.INTERNAL_USER_READ);
        User user = getUserWithRoles(userId);
        Optional<Company> company = companyRepository.findByOwnerId(user.getId());
        return AdminUserDetailResponse.from(
                user,
                company.map(Company::getId).orElse(null),
                company.map(Company::getName).orElse(null), access);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AdminUserOverviewResponse getUserOverview(Long userId) {
        User actor = access.requireAdmin(UserPermission.INTERNAL_USER_READ);
        User user = getUserWithRoles(userId);
        Set<String> permissions = access.permissionNames(actor);
        Optional<Company> company = permissions.contains(CompanyPermission.COMPANY_VERIFICATION_READ.getValue())
                ? companyRepository.findByOwnerId(user.getId())
                : Optional.empty();
        boolean canReadPosts = permissions.contains(PostPermission.POST_ADMIN_READ.getValue());

        return AdminUserOverviewResponse.builder()
                .userId(user.getId())
                .companyId(company.map(Company::getId).orElse(null))
                .companyName(company.map(Company::getName).orElse(null))
                .companyVerificationStatus(company.map(Company::getVerificationStatus).orElse(null))
                .employerPostCount(canReadPosts ? employerPostRepository.countByEmployer_Id(userId) : null)
                .postsByStatus(canReadPosts ? toPostStatusMap(employerPostRepository.countByStatusForEmployer(userId)) : null)
                .generatedAt(Instant.now())
                .relatedResources(AdminUserRelatedResources.forUser(
                        userId, company.map(Company::getId).orElse(null), permissions))
                .build();
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AdminUserDetailResponse updateStatus(Long userId, AdminUpdateUserStatusRequest request) {
        User actor = access.beginStatusMutation(UserPermission.INTERNAL_USER_STATUS_UPDATE);
        User user = getUserWithRoles(userId);
        userState.lock(user);
        Map<String, Object> before = audit.userState(user);
        access.requireStatusTargetScope(actor, user);
        boolean active = request.getActive();
        protectSelfDeactivation(user, active, actor);
        access.requireRemainingSuperAdmin(user, active, user.isEmailVerified(), user.getRole(), user.getRoles());

        requireVersion(user, request.getExpectedVersion());
        AccountActionReason reason = request.getReasonCode();
        Set<AccountActionReason> allowedReasons = active ? REACTIVATION_REASONS : DEACTIVATION_REASONS;
        if (reason == null || !allowedReasons.contains(reason)) {
            throw new BadRequestException("Invalid account status reason");
        }

        user.setActive(active);
        if (!active) {
            refreshTokenRepository.revokeActiveTokensByUserId(user.getId(), Instant.now());
        }

        User savedUser = userRepository.saveAndFlush(user);
        userState.refreshAfterWrite(savedUser);
        Map<String, Object> after = new LinkedHashMap<>(audit.userState(savedUser));
        after.put("reasonCode", reason);
        audit.record(actor, "USER_STATUS_UPDATE", "USER", userId, before, after);
        Optional<Company> company = companyRepository.findByOwnerId(savedUser.getId());
        return AdminUserDetailResponse.from(
                savedUser,
                company.map(Company::getId).orElse(null),
                company.map(Company::getName).orElse(null), access);
    }

    private void requireVersion(User user, Long expected) {
        if (expected == null || expected < 0) {
            throw new BadRequestException("expectedVersion is required");
        }
        if (expected != AdminUserReadToken.of(user)) {
            throw new ConflictException(ErrorMessage.USER_MODIFIED);
        }
    }

    private User getUserWithRoles(Long userId) {
        return userRepository.findWithRolesById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.USER_NOT_FOUND));
    }

    private Map<PostStatus, Long> toPostStatusMap(List<Object[]> rows) {
        Map<PostStatus, Long> counts = new EnumMap<>(PostStatus.class);
        for (PostStatus status : PostStatus.values()) {
            counts.put(status, 0L);
        }
        for (Object[] row : rows) {
            counts.put((PostStatus) row[0], ((Number) row[1]).longValue());
        }
        return counts;
    }

    private void validateRange(Instant from, Instant to, String name) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BadRequestException(name + ": start must not exceed end");
        }
    }

    private Specification<User> buildUserSearchSpec(String keyword, UserRole role, Boolean active, Boolean emailVerified,
            Instant createdFrom, Instant createdTo, Instant lastLoginFrom, Instant lastLoginTo) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (StringUtils.hasText(keyword)) {
                String pattern = "%" + keyword.toLowerCase(Locale.ROOT)
                        .replace("\\","\\\\").replace("%","\\%").replace("_","\\_") + "%";
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("email")), pattern,'\\'),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("fullName")), pattern,'\\')));
            }
            if (role != null) {
                predicates.add(criteriaBuilder.equal(root.get("role"), role));
            }
            if (active != null) {
                predicates.add(criteriaBuilder.equal(root.get("active"), active));
            }
            if (emailVerified != null) {
                predicates.add(criteriaBuilder.equal(root.get("emailVerified"), emailVerified));
            }
            if (createdFrom != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("createdAt"), createdFrom));
            }
            if (createdTo != null) {
                predicates.add(criteriaBuilder.lessThan(root.get("createdAt"), createdTo));
            }
            if (lastLoginFrom != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("lastLoginAt"), lastLoginFrom));
            }
            if (lastLoginTo != null) {
                predicates.add(criteriaBuilder.lessThan(root.get("lastLoginAt"), lastLoginTo));
            }

            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private void protectSelfDeactivation(User user, boolean active, User actor) {
        if (!active && user.getId().equals(actor.getId())) {
            throw new BadRequestException("Không thể khóa chính tài khoản đang đăng nhập");
        }
    }
}
