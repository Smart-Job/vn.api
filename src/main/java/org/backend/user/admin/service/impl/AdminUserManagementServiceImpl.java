package org.backend.user.admin.service.impl;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.backend.audit.AdminAuditService;
import org.backend.application.enums.ApplicationStatus;
import org.backend.application.repository.ApplicationRepository;
import org.backend.auth.repository.RefreshTokenRepository;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.response.PageResponse;
import org.backend.company.entity.Company;
import org.backend.company.repository.CompanyRepository;
import org.backend.post.enums.PostStatus;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.resume.repository.ResumeRepository;
import org.backend.role.service.AdminAccessPolicy;
import org.backend.permission.permissions.UserPermission;
import org.backend.user.admin.dto.request.AdminUpdateUserRequest;
import org.backend.user.admin.dto.request.AdminUpdateEmailVerificationRequest;
import org.backend.user.admin.dto.request.AccountActionReason;
import org.backend.user.admin.dto.request.AdminUpdateUserStatusRequest;
import org.backend.user.admin.dto.response.AdminUserDetailResponse;
import org.backend.user.admin.dto.response.AdminUserOverviewResponse;
import org.backend.user.admin.dto.response.AdminUserSummaryResponse;
import org.backend.user.admin.service.AdminUserManagementService;
import org.backend.user.admin.service.AdminUserState;
import org.backend.user.admin.service.AdminUserReadToken;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AdminUserManagementServiceImpl implements AdminUserManagementService {

    private final UserRepository userRepository;
    private final AdminAccessPolicy access;
    private final AdminAuditService audit;
    private final CompanyRepository companyRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final ResumeRepository resumeRepository;
    private final ApplicationRepository applicationRepository;
    private final EmployerPostRepository employerPostRepository;
    private final AdminUserState userState;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminUserSummaryResponse> getUsers(
            String keyword,
            UserRole role,
            Boolean active,
            Boolean emailVerified,
            Pageable pageable) {
        return getUsers(keyword,role,active,emailVerified,null,null,null,null,pageable);
    }

    @Override
    @Transactional(readOnly=true)
    public PageResponse<AdminUserSummaryResponse> getUsers(String keyword,UserRole role,Boolean active,
            Boolean emailVerified,Instant createdFrom,Instant createdTo,Instant lastLoginFrom,Instant lastLoginTo,
            Pageable pageable) {
        access.requireAdmin(UserPermission.INTERNAL_USER_READ);
        validateRange(createdFrom,createdTo,"createdFrom/createdTo");
        validateRange(lastLoginFrom,lastLoginTo,"lastLoginFrom/lastLoginTo");
        if(keyword!=null&&keyword.length()>200)throw new BadRequestException("keyword must not exceed 200 characters");
        String normalizedKeyword = StringUtils.hasText(keyword) ? keyword.trim() : null;
        var spec=buildUserSearchSpec(normalizedKeyword,role,active,emailVerified,createdFrom,createdTo,lastLoginFrom,lastLoginTo);
        // Criteria sorting does not support Sort.NullHandling. Apply explicit null precedence here.
        var loginOrder=pageable.getSort().getOrderFor("lastLoginAt");
        if(loginOrder!=null){
            boolean ascending=loginOrder.isAscending();
            spec=spec.and((root,query,cb)->{
                if(query!=null&&query.getResultType()!=Long.class&&query.getResultType()!=long.class){
                    var missing=cb.<Integer>selectCase().when(cb.isNull(root.get("lastLoginAt")),1).otherwise(0);
                    query.orderBy(cb.asc(missing),ascending?cb.asc(root.get("lastLoginAt")):cb.desc(root.get("lastLoginAt")),
                            ascending?cb.asc(root.get("id")):cb.desc(root.get("id")));
                }
                return cb.conjunction();
            });
            pageable=org.springframework.data.domain.PageRequest.of(pageable.getPageNumber(),pageable.getPageSize());
        }
        Page<User> page = userRepository.findAll(spec,pageable);
        var ids = page.getContent().stream().map(User::getId).toList();
        Map<Long, CompanyRepository.AdminOwnerSummary> companies = new java.util.HashMap<>();
        if (!ids.isEmpty()) {
            // Fetch collections after pagination so the DB still applies the page limit.
            userRepository.findAdminPageUsersWithRoles(ids);
            companyRepository.findAdminSummariesByOwnerIds(ids).forEach(c -> companies.put(c.getOwnerId(), c));
        }
        Page<AdminUserSummaryResponse> users = page.map(user -> {
            var company = companies.get(user.getId());
            return AdminUserSummaryResponse.from(user, company == null ? null : company.getCompanyId(),
                    company == null ? null : company.getCompanyName());
        });

        return PageResponse.from(users);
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
    @Transactional(readOnly = true,isolation = Isolation.REPEATABLE_READ)
    public AdminUserOverviewResponse getUserOverview(Long userId) {
        var actor=access.requireAdmin(UserPermission.INTERNAL_USER_READ);
        User user = getUserWithRoles(userId);
        Optional<Company> company = companyRepository.findByOwnerId(user.getId());
        AdminUserDetailResponse userDetail = AdminUserDetailResponse.from(
                user,
                company.map(Company::getId).orElse(null),
                company.map(Company::getName).orElse(null), access);

        return AdminUserOverviewResponse.builder()
                .user(userDetail)
                .companyId(company.map(Company::getId).orElse(null))
                .companyName(company.map(Company::getName).orElse(null))
                .companyVerificationStatus(company.map(Company::getVerificationStatus).orElse(null))
                .resumeCount(resumeRepository.countByUser_Id(userId))
                .submittedApplicationCount(applicationRepository.countByCandidate_Id(userId))
                .receivedApplicationCount(applicationRepository.countByPost_Employer_Id(userId))
                .employerPostCount(employerPostRepository.countByEmployer_Id(userId))
                .submittedApplicationsByStatus(toApplicationStatusMap(applicationRepository.countByStatusForCandidate(userId)))
                .receivedApplicationsByStatus(toApplicationStatusMap(applicationRepository.countByStatusForEmployer(userId)))
                .postsByStatus(toPostStatusMap(employerPostRepository.countByStatusForEmployer(userId)))
                .generatedAt(Instant.now())
                .relatedResources(org.backend.user.admin.service.AdminUserRelatedResources.forUser(userId,
                        company.map(Company::getId).orElse(null),access.permissionNames(actor)))
                .build();
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AdminUserDetailResponse updateUser(Long userId, AdminUpdateUserRequest request) {
        User actor = access.beginMutation(UserPermission.INTERNAL_USER_UPDATE);
        User user = getUserWithRoles(userId);
        userState.lock(user);
        Map<String, Object> before = audit.userState(user);
        boolean profileChanged = StringUtils.hasText(request.getFullName())
                && !request.getFullName().trim().equals(user.getFullName());
        access.requireTargetScope(actor, user);
        if (request.getRole() != null && request.getRole() != user.getRole()) {
            throw new BadRequestException(ErrorMessage.ADMIN_USER_ACTOR_CHANGE_NOT_ALLOWED);
        }
        if (request.getActive() != null || request.getEmailVerified() != null) {
            throw new BadRequestException("Use the dedicated status or email-verification API");
        }
        requireVersion(user, request.getExpectedVersion());
        if (!StringUtils.hasText(request.getFullName())) throw new BadRequestException("Full name must not be blank");
        access.requireRemainingSuperAdmin(user,
                request.getActive() == null ? user.isActive() : request.getActive(),
                request.getEmailVerified() == null ? user.isEmailVerified() : request.getEmailVerified(),
                user.getRole(), user.getRoles());

        if (StringUtils.hasText(request.getFullName())) {
            user.setFullName(request.getFullName().trim());
        }

        User savedUser = userRepository.saveAndFlush(user);
        userState.refreshAfterWrite(savedUser);
        Map<String, Object> after = new java.util.LinkedHashMap<>(audit.userState(savedUser));
        after.put("profileChanged", profileChanged);
        audit.record(actor, "USER_UPDATE", "USER", userId, before, after);
        Optional<Company> company = companyRepository.findByOwnerId(savedUser.getId());
        return AdminUserDetailResponse.from(
                savedUser,
                company.map(Company::getId).orElse(null),
                company.map(Company::getName).orElse(null), access);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AdminUserDetailResponse updateStatus(Long userId, AdminUpdateUserStatusRequest request) {
        User actor = access.beginMutation(UserPermission.INTERNAL_USER_STATUS_UPDATE);
        User user = getUserWithRoles(userId);
        userState.lock(user);
        Map<String, Object> before = audit.userState(user);
        access.requireTargetScope(actor, user);
        protectSelfDeactivation(user, request.getActive(), actor);
        access.requireRemainingSuperAdmin(user, request.getActive(), user.isEmailVerified(), user.getRole(), user.getRoles());

        requireVersion(user, request.getExpectedVersion());
        if (request.getReasonCode() == null || !(request.getActive()
                ? java.util.Set.of(AccountActionReason.APPEAL_ACCEPTED, AccountActionReason.ACCOUNT_RECOVERED, AccountActionReason.USER_REQUEST)
                : java.util.Set.of(AccountActionReason.POLICY_VIOLATION, AccountActionReason.SECURITY_INCIDENT, AccountActionReason.USER_REQUEST)).contains(request.getReasonCode()))
            throw new BadRequestException("Invalid account status reason");
        user.setActive(request.getActive());
        if (!request.getActive()) {
            refreshTokenRepository.revokeActiveTokensByUserId(user.getId(), Instant.now());
        }

        User savedUser = userRepository.saveAndFlush(user);
        userState.refreshAfterWrite(savedUser);
        Map<String, Object> after = new java.util.LinkedHashMap<>(audit.userState(savedUser));
        after.put("reasonCode", request.getReasonCode());
        audit.record(actor, "USER_STATUS_UPDATE", "USER", userId, before, after);
        Optional<Company> company = companyRepository.findByOwnerId(savedUser.getId());
        return AdminUserDetailResponse.from(
                savedUser,
                company.map(Company::getId).orElse(null),
                company.map(Company::getName).orElse(null), access);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AdminUserDetailResponse updateEmailVerification(Long userId, AdminUpdateEmailVerificationRequest request) {
        User actor = access.beginMutation(UserPermission.INTERNAL_USER_EMAIL_UPDATE);
        User user = getUserWithRoles(userId);
        userState.lock(user);
        access.requireTargetScope(actor, user);
        requireVersion(user, request.getExpectedVersion());
        if (request.getEmailVerified() == null || request.getSupportReference() == null || !request.getSupportReference().matches("[A-Za-z0-9][A-Za-z0-9._:/-]{0,99}"))
            throw new BadRequestException("A valid support reference is required");
        if (request.getReasonCode() != (request.getEmailVerified()
                ? AccountActionReason.EMAIL_OWNERSHIP_CONFIRMED
                : AccountActionReason.EMAIL_COMPROMISED))
            throw new BadRequestException("Invalid email verification reason");
        protectSelfEmailUnverify(user, request.getEmailVerified(), actor);
        access.requireRemainingSuperAdmin(user, user.isActive(), request.getEmailVerified(), user.getRole(), user.getRoles());
        Map<String, Object> before = audit.userState(user);
        user.setEmailVerified(request.getEmailVerified());
        if (!request.getEmailVerified()) refreshTokenRepository.revokeActiveTokensByUserId(userId, Instant.now());
        User saved = userRepository.saveAndFlush(user);
        userState.refreshAfterWrite(saved);
        Map<String, Object> after = new java.util.LinkedHashMap<>(audit.userState(saved));
        after.put("reasonCode", request.getReasonCode()); after.put("supportReference", request.getSupportReference());
        audit.record(actor, "USER_EMAIL_VERIFICATION_UPDATE", "USER", userId, before, after);
        var company = companyRepository.findByOwnerId(userId);
        return AdminUserDetailResponse.from(saved, company.map(Company::getId).orElse(null), company.map(Company::getName).orElse(null), access);
    }

    private void requireVersion(User user, Long expected) {
        if (expected == null || expected < 0) throw new BadRequestException("expectedVersion is required");
        if (expected != AdminUserReadToken.of(user)) throw new org.backend.common.exception.ConflictException(ErrorMessage.USER_MODIFIED);
    }

    private User getUserWithRoles(Long userId) {
        return userRepository.findWithRolesById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.USER_NOT_FOUND));
    }

    private Map<ApplicationStatus, Long> toApplicationStatusMap(List<Object[]> rows) {
        Map<ApplicationStatus, Long> counts = new EnumMap<>(ApplicationStatus.class);
        for (ApplicationStatus status : ApplicationStatus.values()) {
            counts.put(status, 0L);
        }
        for (Object[] row : rows) {
            counts.put((ApplicationStatus) row[0], ((Number) row[1]).longValue());
        }
        return counts;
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

    private void validateRange(Instant from,Instant to,String name){
        if(from!=null&&to!=null&&from.isAfter(to))throw new BadRequestException(name+": start must not exceed end");
    }

    private Specification<User> buildUserSearchSpec(String keyword, UserRole role, Boolean active, Boolean emailVerified,
            Instant createdFrom,Instant createdTo,Instant lastLoginFrom,Instant lastLoginTo) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (StringUtils.hasText(keyword)) {
                String pattern = "%" + keyword.toLowerCase(java.util.Locale.ROOT)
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
            if(createdFrom!=null)predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("createdAt"),createdFrom));
            if(createdTo!=null)predicates.add(criteriaBuilder.lessThan(root.get("createdAt"),createdTo));
            if(lastLoginFrom!=null)predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("lastLoginAt"),lastLoginFrom));
            if(lastLoginTo!=null)predicates.add(criteriaBuilder.lessThan(root.get("lastLoginAt"),lastLoginTo));

            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private void protectSelfDeactivation(User user, boolean active, User actor) {
        if (!active && user.getId().equals(actor.getId())) {
            throw new BadRequestException("Không thể khóa chính tài khoản đang đăng nhập");
        }
    }

    private void protectSelfEmailUnverify(User user, boolean emailVerified, User actor) {
        if (!emailVerified && user.getId().equals(actor.getId())) {
            throw new BadRequestException("Không thể tự bỏ xác thực email của chính tài khoản đang đăng nhập");
        }
    }

}
