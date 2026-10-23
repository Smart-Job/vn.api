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

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminUserSummaryResponse> getUsers(
            String keyword,
            UserRole role,
            Boolean active,
            Boolean emailVerified,
            Pageable pageable) {
        access.requireAdmin(UserPermission.INTERNAL_USER_READ);
        String normalizedKeyword = StringUtils.hasText(keyword) ? keyword.trim() : null;
        Page<AdminUserSummaryResponse> users = userRepository
                .findAll(buildUserSearchSpec(normalizedKeyword, role, active, emailVerified), pageable)
                .map(user -> {
                    Optional<Company> company = companyRepository.findByOwnerId(user.getId());
                    return AdminUserSummaryResponse.from(
                            user,
                            company.map(Company::getId).orElse(null),
                            company.map(Company::getName).orElse(null));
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
                company.map(Company::getName).orElse(null));
    }

    @Override
    @Transactional(readOnly = true)
    public AdminUserOverviewResponse getUserOverview(Long userId) {
        access.requireAdmin(UserPermission.INTERNAL_USER_READ);
        User user = getUserWithRoles(userId);
        Optional<Company> company = companyRepository.findByOwnerId(user.getId());
        AdminUserDetailResponse userDetail = AdminUserDetailResponse.from(
                user,
                company.map(Company::getId).orElse(null),
                company.map(Company::getName).orElse(null));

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
                .build();
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AdminUserDetailResponse updateUser(Long userId, AdminUpdateUserRequest request) {
        User actor = access.beginMutation(UserPermission.INTERNAL_USER_UPDATE);
        User user = getUserWithRoles(userId);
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
        Map<String, Object> after = new java.util.LinkedHashMap<>(audit.userState(savedUser));
        after.put("profileChanged", profileChanged);
        audit.record(actor, "USER_UPDATE", "USER", userId, before, after);
        Optional<Company> company = companyRepository.findByOwnerId(savedUser.getId());
        return AdminUserDetailResponse.from(
                savedUser,
                company.map(Company::getId).orElse(null),
                company.map(Company::getName).orElse(null));
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AdminUserDetailResponse updateStatus(Long userId, AdminUpdateUserStatusRequest request) {
        User actor = access.beginMutation(UserPermission.INTERNAL_USER_STATUS_UPDATE);
        User user = getUserWithRoles(userId);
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
        Map<String, Object> after = new java.util.LinkedHashMap<>(audit.userState(savedUser));
        after.put("reasonCode", request.getReasonCode());
        audit.record(actor, "USER_STATUS_UPDATE", "USER", userId, before, after);
        Optional<Company> company = companyRepository.findByOwnerId(savedUser.getId());
        return AdminUserDetailResponse.from(
                savedUser,
                company.map(Company::getId).orElse(null),
                company.map(Company::getName).orElse(null));
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AdminUserDetailResponse updateEmailVerification(Long userId, AdminUpdateEmailVerificationRequest request) {
        User actor = access.beginMutation(UserPermission.INTERNAL_USER_EMAIL_UPDATE);
        User user = getUserWithRoles(userId);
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
        Map<String, Object> after = new java.util.LinkedHashMap<>(audit.userState(saved));
        after.put("reasonCode", request.getReasonCode()); after.put("supportReference", request.getSupportReference());
        audit.record(actor, "USER_EMAIL_VERIFICATION_UPDATE", "USER", userId, before, after);
        var company = companyRepository.findByOwnerId(userId);
        return AdminUserDetailResponse.from(saved, company.map(Company::getId).orElse(null), company.map(Company::getName).orElse(null));
    }

    private void requireVersion(User user, Long expected) {
        if (expected == null || expected < 0) throw new BadRequestException("expectedVersion is required");
        if (expected != user.getVersion()) throw new org.backend.common.exception.ConflictException(ErrorMessage.USER_MODIFIED);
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

    private Specification<User> buildUserSearchSpec(String keyword, UserRole role, Boolean active, Boolean emailVerified) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (StringUtils.hasText(keyword)) {
                String pattern = "%" + keyword.toLowerCase() + "%";
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("email")), pattern),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("fullName")), pattern)));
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
