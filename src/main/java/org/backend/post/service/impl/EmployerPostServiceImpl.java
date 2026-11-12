package org.backend.post.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.lookup.service.LookupReferences;
import org.backend.payment.service.PostPublishingService;
import org.backend.address.dto.request.AddressRequest;
import org.backend.address.entity.Address;
import org.backend.address.service.AddressService;
import org.backend.application.repository.ApplicationRepository;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ForbiddenException;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.exception.UnauthorizedException;
import org.backend.company.entity.Company;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.company.repository.CompanyRepository;
import org.backend.common.cache.CacheConfig;
import org.backend.lookup.constant.LookupTypes;
import org.backend.lookup.dto.response.LookupValueResponse;
import org.backend.lookup.entity.LookupValue;
import org.backend.lookup.repository.LookupValueRepository;
import org.backend.lookup.service.JobCategoryCatalog;
import org.backend.lookup.service.LookupService;
import org.backend.post.dto.request.CreateEmployerPostRequest;
import org.backend.post.dto.request.EmployerPostFilterRequest;
import org.backend.post.dto.request.EmployerPostRequest;
import org.backend.post.dto.request.EmployerSalaryRequest;
import org.backend.post.dto.request.PublicPostFilterRequest;
import org.backend.post.dto.request.UpdateEmployerPostRequest;
import org.backend.post.dto.request.UpdateEmployerPostStatusRequest;
import org.backend.post.dto.response.CreateEmployerPostResponse;
import org.backend.post.dto.response.EmployerPostResponse;
import org.backend.post.dto.response.RecruitmentRoundResponse;
import org.backend.post.event.AdminPostRiskReviewRequestedEvent;
import org.backend.post.entity.EmployerPost;
import org.backend.post.entity.EmployerPostSalary;
import org.backend.post.entity.RecruitmentRound;
import org.backend.post.enums.EmployerSalaryTarget;
import org.backend.post.enums.PostStatus;
import org.backend.post.enums.SalaryMode;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.post.repository.SimilarPostRepository;
import org.backend.post.repository.RecruitmentRoundRepository;
import org.backend.post.service.EmployerPostService;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.service.UserService;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class EmployerPostServiceImpl implements EmployerPostService {

    private static final int DEFAULT_EXPIRE_DAYS = 30;

    private final org.backend.post.service.PostPublicationPolicy publication;
    private final EmployerPostRepository employerPostRepository;
    private final CompanyRepository companyRepository;
    private final UserService userService;
    private final LookupValueRepository lookupValueRepository;
    private final LookupService lookupService;
    private final AddressService addressService;
    private final ApplicationRepository applicationRepository;
    private final PostPublishingService postPublishingService;
    private final org.backend.payment.service.PostStatsService postStatsService;
    private final org.backend.payment.config.PaymentProperties paymentProperties;
    private final JobCategoryCatalog jobCategoryCatalog;
    private final SimilarPostRepository similarPostRepository;
    private final RecruitmentRoundRepository recruitmentRoundRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional(readOnly = true)
    public Page<EmployerPostResponse> searchCurrentEmployerPosts(EmployerPostFilterRequest request) {
        User employer = getRequiredCurrentEmployer();
        Company company = getCurrentEmployerCompany(employer);
        EmployerPostFilterRequest filter = request == null ? new EmployerPostFilterRequest() : request;
        filter.setCompanyId(company.getId());

        return employerPostRepository.findAll(filter.toSpecification(), filter.toPageable())
                .map(this::toResponse);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_POST_SEARCH, CacheConfig.PUBLIC_POST_DETAIL}, allEntries = true)
    public CreateEmployerPostResponse createEmployerPost(CreateEmployerPostRequest request) {
        User employer = getRequiredCurrentEmployer();
        Company company = getVerifiedCurrentEmployerCompany(employer);
        EmployerPost post = EmployerPost.builder()
                .employer(employer)
                .company(company)
                .status(PostStatus.DRAFT)
                .build();

        applyRequest(post, request, company, true);
        // IDENTITY: save() chèn ngay nên tin đã có id trước khi ghi kỳ đăng.
        EmployerPost savedPost = employerPostRepository.save(post);
        // Salary is embedded in the post; use its ID for new salary responses.
        if (savedPost.getSalary() != null && savedPost.getSalary().getId() == null) {
            savedPost.getSalary().setId(savedPost.getId());
        }
        // Đăng ngay khi tạo: hết lượt đăng tin thì rollback cả việc tạo tin.
        if (request.getStatus() != null && request.getStatus() != PostStatus.DRAFT) {
            applyStatus(savedPost, request.getStatus(), employer, true,
                    new RoundClose(Instant.now(), "MANUAL"));
            savedPost = employerPostRepository.save(savedPost);
        }
        if (savedPost.getStatus() == PostStatus.ACTIVE) requestRiskReview(savedPost);
        return CreateEmployerPostResponse.builder()
                .id(savedPost.getId())
                .build();
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_POST_SEARCH, CacheConfig.PUBLIC_POST_DETAIL}, allEntries = true)
    public EmployerPostResponse updateEmployerPost(Long id, UpdateEmployerPostRequest request) {
        User employer = getRequiredCurrentEmployer();
        Company company = getVerifiedCurrentEmployerCompany(employer);
        EmployerPost post = getOwnedPost(id, employer.getId());
        applyRequest(post, request, company, false);
        EmployerPost savedPost=employerPostRepository.save(post);
        if(savedPost.getStatus()==PostStatus.ACTIVE)requestRiskReview(savedPost);
        return toResponse(savedPost);
    }

    @Override
    @Transactional(readOnly = true)
    public EmployerPostResponse getEmployerPost(Long id) {
        User employer = getRequiredCurrentEmployer();
        return toResponse(getOwnedPost(id, employer.getId()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<RecruitmentRoundResponse> recruitmentRounds(Long id) {
        User employer = getRequiredCurrentEmployer();
        EmployerPost post = getOwnedPost(id, employer.getId());
        Instant now = Instant.now();
        return recruitmentRoundRepository.findByPost_IdOrderByNumberDesc(id).stream()
                .map(round -> RecruitmentRoundResponse.from(round, post, now)).toList();
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_POST_SEARCH, CacheConfig.PUBLIC_POST_DETAIL}, allEntries = true)
    public EmployerPostResponse updateEmployerPostStatus(Long id, UpdateEmployerPostStatusRequest request) {
        if (request == null || request.getStatus() == null) {
            throw new BadRequestException(ErrorMessage.EMPLOYER_POST_INVALID_STATUS_TRANSITION);
        }

        User employer = getRequiredCurrentEmployer();
        getVerifiedCurrentEmployerCompany(employer);
        EmployerPost post = getOwnedPost(id, employer.getId());
        Instant now = Instant.now();
        boolean newRound = needsNewRound(post, now);
        applyStatus(post, request.getStatus(), employer, newRound, roundClose(post, now));
        EmployerPost savedPost = employerPostRepository.save(post);
        if (newRound && savedPost.getStatus() == PostStatus.ACTIVE) requestRiskReview(savedPost);
        return toResponse(savedPost);
    }

    private void requestRiskReview(EmployerPost post) {
        eventPublisher.publishEvent(new AdminPostRiskReviewRequestedEvent(
                post.getId(), UUID.randomUUID().toString()));
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_POST_SEARCH, CacheConfig.PUBLIC_POST_DETAIL}, allEntries = true)
    public void deleteEmployerPost(Long id) {
        User employer = getRequiredCurrentEmployer();
        EmployerPost post = getOwnedPost(id, employer.getId());
        if (applicationRepository.existsByPost_Id(post.getId())) {
            throw new BadRequestException(ErrorMessage.EMPLOYER_POST_HAS_APPLICATIONS);
        }
        employerPostRepository.delete(post);
    }

    @Override
    @Transactional(readOnly = true)
    // Query current moderation state. A cached page can outlive a hide/revocation decision.
    public Page<EmployerPostResponse> searchPublicPosts(PublicPostFilterRequest request) {
        PublicPostFilterRequest filter = request == null ? new PublicPostFilterRequest() : request;
        if (StringUtils.hasText(filter.getCategoryCode())) {
            List<String> positionCodes = jobCategoryCatalog.jobPositionCodes(filter.getCategoryCode());
            if (positionCodes.isEmpty()) {
                return Page.empty(filter.toPageable());
            }
            filter.applyCategoryJobPositionCodes(positionCodes);
        }
        return employerPostRepository.findAll(filter.toSpecification(), filter.toPageable()).map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmployerPostResponse> searchFeaturedPosts(PublicPostFilterRequest request, int limit) {
        PublicPostFilterRequest filter = request == null ? new PublicPostFilterRequest() : request;
        Instant now = Instant.now();
        org.springframework.data.jpa.domain.Specification<EmployerPost> featured =
                (root, query, cb) -> cb.greaterThan(root.get("featuredUntil"), now);
        int candidates = Math.max(limit, paymentProperties.getFeatured().getCandidateLimit());
        long hourKey = now.getEpochSecond() / 3600;
        // Xoay vòng theo giờ: mỗi tin nổi bật đều có lượt lên đầu khi có nhiều tin hơn số chỗ.
        List<EmployerPost> posts = employerPostRepository.findAll(filter.toSpecification().and(featured),
                        org.springframework.data.domain.PageRequest.of(0, candidates)).getContent().stream()
                .sorted(java.util.Comparator.comparingLong(post -> Long.rotateLeft(post.getId() * 0x9E3779B97F4A7C15L ^ hourKey, 17)))
                .limit(Math.max(1, limit))
                .toList();
        postStatsService.recordImpressions(posts.stream().map(EmployerPost::getId).toList());
        return posts.stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public EmployerPostResponse getPublicPost(Long id) {
        return employerPostRepository.findById(id)
                .filter(post -> post.isPubliclyVisible(Instant.now()) && publication.isContentCurrent(post))
                .map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.EMPLOYER_POST_NOT_FOUND));
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmployerPostResponse> findSimilarPublicPosts(Long id, int limit) {
        EmployerPost source = employerPostRepository.findById(id)
                .filter(post -> post.isPubliclyVisible(Instant.now()) && publication.isContentCurrent(post))
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.EMPLOYER_POST_NOT_FOUND));
        int size = Math.min(Math.max(limit, 1), 12);
        List<Long> ids = similarPostRepository.findSimilarPostIds(source.getId(), size);
        if (ids.isEmpty()) {
            return List.of();
        }

        // Recheck visibility at response time; publication/moderation may change after the ranking query.
        var openIds = employerPostRepository.findAll(
                        org.backend.post.service.PostPublicationPolicy.openSpecification(Instant.now())
                                .and((root, query, cb) -> root.get("id").in(ids)))
                .stream().collect(Collectors.toMap(EmployerPost::getId, post -> post));
        return ids.stream().filter(candidateId -> !source.getId().equals(candidateId))
                .map(openIds::get).filter(Objects::nonNull).map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmployerPostResponse> toPublicResponses(List<EmployerPost> posts) {
        return posts.stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<EmployerPostResponse> searchAdminPosts(EmployerPostFilterRequest request) {
        EmployerPostFilterRequest filter = request == null ? new EmployerPostFilterRequest() : request;
        return employerPostRepository.findAll(filter.toSpecification(), filter.toPageable()).map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public EmployerPostResponse getAdminPost(Long id) {
        var post = employerPostRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.EMPLOYER_POST_NOT_FOUND));
        return toResponse(post);
    }

    private void applyRequest(EmployerPost post, EmployerPostRequest request, Company company, boolean create) {
        if (request == null) {
            throw new BadRequestException(ErrorMessage.COMMON_INVALID_REQUEST_BODY);
        }
        Instant now = Instant.now();
        boolean newRound = needsNewRound(post, now);
        boolean wasActive = post.getStatus() == PostStatus.ACTIVE;
        RoundClose close = roundClose(post, now);
        Integer oldPositions = post.getPositions();

        post.setCompany(company);
        post.setTitle(normalize(request.getTitle()));
        post.setWorkType(normalizeOptional(request.getWorkType()));
        post.setJobType(normalizeOptional(request.getJobType()));
        post.setDescription(normalize(request.getDescription()));
        post.setSalary(applySalary(post.getSalary(), request.getSalary()));
        post.setPositions(request.getPositions());
        post.setMinExperience(request.getMinExperience());
        post.setMaxExperience(request.getMaxExperience());
        validateExperienceRange(post.getMinExperience(), post.getMaxExperience());
        post.setExperienceLevelCode(validateOptionalLookupCode(request.getExperienceLevelCode(), LookupTypes.POST_EXPERIENCE_LEVEL, create ? null : post.getExperienceLevelCode()));
        post.setSkillCodes(validateLookupCodes(request.getSkillCodes(), LookupTypes.POST_SKILL, create ? List.of() : post.getSkillCodes()));
        post.setBenefitCodes(validateLookupCodes(request.getBenefitCodes(), LookupTypes.POST_BENEFIT, create ? List.of() : post.getBenefitCodes()));
        post.setJobPositionCode(validateOptionalLookupCode(request.getJobPositionCode(), LookupTypes.POST_JOB_POSITION, create ? null : post.getJobPositionCode()));
        post.setReceiveNotifyNewApplication(request.isReceiveNotifyNewApplication());
        post.setShowContactInformation(request.isShowContactInformation());
        post.setExpireDate(request.getExpireDate());
        post.setLocation(resolveLocation(request.getLocation(), post.getLocation(), company.getAddress(), create));
        if (!create) {
            applyStatus(post, request.getStatus() == null ? post.getStatus() : request.getStatus(),
                    post.getEmployer(), newRound, close);
            if (!newRound && wasActive
                    && !Objects.equals(oldPositions, post.getPositions())) {
                recruitmentRoundRepository.findByPost_IdAndNumber(post.getId(), post.getRecruitmentRound())
                        .ifPresent(round -> round.setPositions(post.getPositions()));
            }
            closeIfFilled(post);
        }
    }

    private EmployerPostSalary applySalary(EmployerPostSalary current, EmployerSalaryRequest request) {
        validateSalary(request);
        EmployerPostSalary salary = current == null ? new EmployerPostSalary() : current;
        SalaryMode mode = request.getSalaryMode();
        salary.setSalaryMode(mode);
        salary.setSalaryTarget(request.getSalaryTarget() == null ? EmployerSalaryTarget.PERSON : request.getSalaryTarget());
        salary.setCurrency(firstNonNull(normalizeOptional(request.getCurrency()), "VND"));
        salary.setPeriod(normalizeOptional(request.getPeriod()));
        salary.setAmount(mode == SalaryMode.FIXED ? request.getAmount() : null);
        salary.setMin(mode == SalaryMode.RANGE ? request.getMin() : null);
        salary.setMax(mode == SalaryMode.RANGE ? request.getMax() : null);
        return salary;
    }

    private void validateSalary(EmployerSalaryRequest request) {
        if (request == null || request.getSalaryMode() == null) {
            throw new BadRequestException(ErrorMessage.EMPLOYER_POST_SALARY_INVALID);
        }

        if (request.getSalaryMode() == SalaryMode.FIXED && (request.getAmount() == null || request.getAmount() <= 0)) {
            throw new BadRequestException(ErrorMessage.EMPLOYER_POST_SALARY_INVALID);
        }

        if (request.getSalaryMode() == SalaryMode.RANGE) {
            if (request.getMin() == null || request.getMax() == null || request.getMin() <= 0 || request.getMax() <= 0
                    || request.getMin() > request.getMax()) {
                throw new BadRequestException(ErrorMessage.EMPLOYER_POST_SALARY_INVALID);
            }
        }
    }

    /**
     * Địa chỉ của tin là một dòng riêng, không dùng chung với công ty: tạo tin không gửi location thì copy địa chỉ
     * công ty; sửa tin mà location hiện tại vẫn là dòng của công ty (dữ liệu cũ) thì ghi sang dòng mới.
     */
    private Address resolveLocation(AddressRequest request, Address current, Address companyAddress, boolean create) {
        if (request == null) {
            return create ? addressService.copy(companyAddress) : current;
        }
        return addressService.save(request, create || isSameAddress(current, companyAddress) ? null : current);
    }

    private boolean isSameAddress(Address left, Address right) {
        return left != null && right != null && Objects.equals(left.getId(), right.getId());
    }

    /**
     * Chỗ duy nhất đưa tin sang ACTIVE cho cả POST / PUT / PATCH: chuyển từ trạng thái khác sang ACTIVE đi qua
     * {@link PostPublishingService#publishOrReopen} (dùng 1 lượt đăng tin của gói nếu đã hết thời hạn hiển thị); giữ
     * nguyên ACTIVE thì không tốn lượt. Tin phải đã có id.
     */
    private void applyStatus(EmployerPost post, PostStatus status, User actor,
                             boolean newRound, RoundClose close) {
        if (status == null) {
            return;
        }

        if (status == PostStatus.EXPIRED) {
            throw new BadRequestException(ErrorMessage.EMPLOYER_POST_INVALID_STATUS_TRANSITION);
        }

        if (status == PostStatus.ACTIVE) {
            activate(post, actor, newRound, close);
            return;
        }

        if (post.getStatus() == PostStatus.ACTIVE) closeRound(post, close);
        if (status == PostStatus.CLOSED) {
            post.setStatus(PostStatus.CLOSED);
            return;
        }

        post.setStatus(PostStatus.DRAFT);
        post.setActiveDate(null);
    }

    private void activate(EmployerPost post, User actor, boolean newRound, RoundClose close) {
        ensureCompanyVerified(post.getCompany());
        ensureRequiredInformationForActivation(post);
        if (!newRound) {
            postPublishingService.ensureWithinPaidPeriod(post);
            if (post.getExpireDate() == null) {
                post.setExpireDate(Instant.now().plus(DEFAULT_EXPIRE_DAYS, ChronoUnit.DAYS));
            }
            closeIfFilled(post);
            return;
        }
        closeRound(post, close);
        post.setStatus(PostStatus.ACTIVE);
        postPublishingService.publishOrReopen(post, actor);
        int number = post.getRecruitmentRound() + 1;
        post.setRecruitmentRound(number);
        recruitmentRoundRepository.save(RecruitmentRound.builder().post(post).number(number)
                .openedAt(Instant.now()).positions(post.getPositions()).build());
    }

    private record RoundClose(Instant at, String reason) { }

    private boolean needsNewRound(EmployerPost post, Instant now) {
        return post.getStatus() != PostStatus.ACTIVE
                || post.getExpireDate() != null && !post.getExpireDate().isAfter(now)
                || post.getPaidUntil() != null && !post.getPaidUntil().isAfter(now);
    }

    private RoundClose roundClose(EmployerPost post, Instant now) {
        Instant end = now;
        if (post.getExpireDate() != null && post.getExpireDate().isBefore(end)) end = post.getExpireDate();
        if (post.getPaidUntil() != null && post.getPaidUntil().isBefore(end)) end = post.getPaidUntil();
        return new RoundClose(end, end.equals(now) ? "MANUAL" : "EXPIRED");
    }

    private void closeRound(EmployerPost post, RoundClose close) {
        if (post.getRecruitmentRound() == null || post.getRecruitmentRound() == 0) return;
        recruitmentRoundRepository.findByPost_IdAndNumber(post.getId(), post.getRecruitmentRound())
                .filter(round -> round.getClosedAt() == null)
                .ifPresent(round -> {
                    round.setClosedAt(close.at());
                    round.setCloseReason(close.reason());
                });
    }

    private void closeIfFilled(EmployerPost post) {
        if (post.getStatus() != PostStatus.ACTIVE || post.getRecruitmentRound() == null
                || post.getRecruitmentRound() == 0 || post.getPositions() == null) return;
        long hired = applicationRepository.countByPost_IdAndRecruitmentRoundAndStatus(
                post.getId(), post.getRecruitmentRound(), org.backend.application.enums.ApplicationStatus.HIRED);
        if (hired >= post.getPositions()) {
            post.setStatus(PostStatus.CLOSED);
            closeRound(post, new RoundClose(Instant.now(), "FILLED"));
        }
    }

    private void ensureRequiredInformationForActivation(EmployerPost post) {
        if (!StringUtils.hasText(post.getTitle())
                || !StringUtils.hasText(post.getDescription())
                || post.getSalary() == null
                || post.getPositions() == null
                || post.getPositions() <= 0) {
            throw new BadRequestException(ErrorMessage.EMPLOYER_POST_MISSING_REQUIRED_INFORMATION);
        }
        validateSalary(toSalaryRequest(post.getSalary()));
    }

    private EmployerSalaryRequest toSalaryRequest(EmployerPostSalary salary) {
        return new EmployerSalaryRequest(
                salary.getMin(),
                salary.getMax(),
                salary.getAmount(),
                salary.getCurrency(),
                salary.getPeriod(),
                salary.getSalaryMode(),
                salary.getSalaryTarget());
    }

    private EmployerPost getOwnedPost(Long id, Long employerId) {
        EmployerPost post = employerPostRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.EMPLOYER_POST_NOT_FOUND));
        if (post.getCompany() == null
                || post.getCompany().getOwner() == null
                || !Objects.equals(post.getCompany().getOwner().getId(), employerId)) {
            throw new ForbiddenException(ErrorMessage.EMPLOYER_POST_ACCESS_DENIED);
        }
        return post;
    }

    private Company getVerifiedCurrentEmployerCompany(User employer) {
        Company company = getCurrentEmployerCompany(employer);
        ensureCompanyVerified(company);
        return company;
    }

    private Company getCurrentEmployerCompany(User employer) {
        return companyRepository.findByOwnerId(employer.getId())
                .orElseThrow(() -> new BadRequestException(ErrorMessage.EMPLOYER_POST_COMPANY_REQUIRED));
    }

    private void ensureCompanyVerified(Company company) {
        if (company == null || company.getVerificationStatus() != CompanyVerificationStatus.VERIFIED) {
            throw new BadRequestException(ErrorMessage.EMPLOYER_POST_COMPANY_NOT_VERIFIED);
        }
    }

    private User getRequiredCurrentEmployer() {
        User user = userService.getCurrentUserLogin();
        if (user.getRole() != UserRole.EMPLOYER) {
            throw new UnauthorizedException(ErrorMessage.AUTH_INVALID_EMPLOYER_ACCOUNT);
        }
        return user;
    }

    private List<String> validateLookupCodes(List<String> values, String type, List<String> previous) {
        List<String> selected = normalizeCodeList(values);
        LookupReferences.validate(lookupValueRepository, type, selected, previous, ErrorMessage.EMPLOYER_POST_LOOKUP_INVALID);
        return selected;
    }

    private String validateOptionalLookupCode(String value, String type, String previous) {
        String selected = normalizeOptionalCode(value);
        LookupReferences.validate(lookupValueRepository, type, LookupReferences.single(selected),
                LookupReferences.single(previous), ErrorMessage.EMPLOYER_POST_LOOKUP_INVALID);
        return selected;
    }

    private LookupValueResponse lookupResponse(String type, String code) {
        String normalizedCode = normalizeOptionalCode(code);
        if (normalizedCode == null) {
            return null;
        }
        return lookupService.resolveReferences(type, List.of(normalizedCode)).stream()
                .filter(value -> normalizedCode.equals(value.getCode()))
                .findFirst()
                .orElse(null);
    }

    private List<LookupValueResponse> lookupResponses(String type, List<String> codes) {
        List<String> normalizedCodes = normalizeCodeList(codes);
        if (normalizedCodes.isEmpty()) {
            return List.of();
        }

        Map<String, LookupValueResponse> lookupByCode = lookupService.resolveReferences(type, normalizedCodes)
                .stream()
                .collect(Collectors.toMap(LookupValueResponse::getCode, value -> value));
        return normalizedCodes.stream()
                .map(lookupByCode::get)
                .filter(Objects::nonNull)
                .toList();
    }

    private EmployerPostResponse toResponse(EmployerPost post) {
        return EmployerPostResponse.from(
                post,
                lookupResponse(LookupTypes.POST_EXPERIENCE_LEVEL, post.getExperienceLevelCode()),
                lookupResponses(LookupTypes.POST_SKILL, post.getSkillCodes()),
                lookupResponses(LookupTypes.POST_BENEFIT, post.getBenefitCodes()),
                lookupResponse(LookupTypes.POST_JOB_POSITION, post.getJobPositionCode()));
    }

    private void validateExperienceRange(Integer minExperience, Integer maxExperience) {
        if (minExperience != null && maxExperience != null && minExperience > maxExperience) {
            throw new BadRequestException(ErrorMessage.EMPLOYER_POST_EXPERIENCE_RANGE_INVALID);
        }
    }

    private List<String> normalizeCodeList(List<String> values) {
        if (values == null || values.isEmpty()) {
            return new ArrayList<>();
        }

        Set<String> normalizedValues = new LinkedHashSet<>();
        for (String value : values) {
            String normalizedValue = normalizeOptionalCode(value);
            if (normalizedValue != null) {
                normalizedValues.add(normalizedValue);
            }
        }
        return new ArrayList<>(normalizedValues);
    }

    private String normalizeOptionalCode(String value) {
        String normalizedValue = normalizeOptional(value);
        return normalizedValue == null ? null : normalizedValue.toUpperCase(Locale.ROOT);
    }

    private String normalize(String value) {
        return value.trim();
    }

    private String normalizeOptional(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }

    private <T> T firstNonNull(T value, T fallback) {
        return value == null ? fallback : value;
    }
}




