package org.backend.post.service.impl;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.backend.address.dto.request.AddressRequest;
import org.backend.address.entity.Address;
import org.backend.address.entity.Province;
import org.backend.address.entity.Ward;
import org.backend.address.repository.AddressRepository;
import org.backend.address.repository.ProvinceRepository;
import org.backend.address.repository.WardRepository;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ForbiddenException;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.exception.UnauthorizedException;
import org.backend.common.security.CurrentUserPrincipal;
import org.backend.company.entity.Company;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.company.repository.CompanyRepository;
import org.backend.lookup.constant.LookupTypes;
import org.backend.lookup.dto.response.LookupValueResponse;
import org.backend.lookup.entity.LookupValue;
import org.backend.lookup.repository.LookupValueRepository;
import org.backend.post.dto.request.CreateEmployerPostRequest;
import org.backend.post.dto.request.EmployerPostFilterRequest;
import org.backend.post.dto.request.EmployerPostRequest;
import org.backend.post.dto.request.EmployerSalaryRequest;
import org.backend.post.dto.request.UpdateEmployerPostRequest;
import org.backend.post.dto.request.UpdateEmployerPostStatusRequest;
import org.backend.post.dto.response.CreateEmployerPostResponse;
import org.backend.post.dto.response.EmployerPostResponse;
import org.backend.post.entity.EmployerPost;
import org.backend.post.entity.EmployerPostSalary;
import org.backend.post.enums.EmployerSalaryTarget;
import org.backend.post.enums.PostStatus;
import org.backend.post.enums.SalaryMode;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.post.service.EmployerPostService;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class EmployerPostServiceImpl implements EmployerPostService {

    private static final int DEFAULT_EXPIRE_DAYS = 30;
    private static final int MAX_PAGE_SIZE = 100;

    private final EmployerPostRepository employerPostRepository;
    private final CompanyRepository companyRepository;
    private final UserRepository userRepository;
    private final LookupValueRepository lookupValueRepository;
    private final AddressRepository addressRepository;
    private final ProvinceRepository provinceRepository;
    private final WardRepository wardRepository;

    @Override
    @Transactional(readOnly = true)
    public Page<EmployerPostResponse> searchCurrentEmployerPosts(EmployerPostFilterRequest request) {
        User employer = getRequiredCurrentEmployer();
        Company company = getCurrentEmployerCompany(employer);
        EmployerPostFilterRequest filter = request == null ? new EmployerPostFilterRequest() : request;
        Pageable pageable = PageRequest.of(resolvePage(filter.getPage()), resolveSize(filter.getSize()),
                Sort.by(Sort.Direction.DESC, "lastModifiedAt"));

        return employerPostRepository.findAll(toSpecification(company.getId(), filter), pageable)
                .map(this::toResponse);
    }

    @Override
    @Transactional
    public CreateEmployerPostResponse createEmployerPost(CreateEmployerPostRequest request) {
        User employer = getRequiredCurrentEmployer();
        Company company = getVerifiedCurrentEmployerCompany(employer);
        EmployerPost post = EmployerPost.builder()
                .employer(employer)
                .company(company)
                .status(PostStatus.DRAFT)
                .build();

        applyRequest(post, request, company, true);
        EmployerPost savedPost = employerPostRepository.save(post);
        return CreateEmployerPostResponse.builder()
                .id(savedPost.getId())
                .build();
    }

    @Override
    @Transactional
    public EmployerPostResponse updateEmployerPost(Long id, UpdateEmployerPostRequest request) {
        User employer = getRequiredCurrentEmployer();
        Company company = getVerifiedCurrentEmployerCompany(employer);
        EmployerPost post = getOwnedPost(id, employer.getId());
        applyRequest(post, request, company, false);
        return toResponse(employerPostRepository.save(post));
    }

    @Override
    @Transactional(readOnly = true)
    public EmployerPostResponse getEmployerPost(Long id) {
        User employer = getRequiredCurrentEmployer();
        return toResponse(getOwnedPost(id, employer.getId()));
    }

    @Override
    @Transactional
    public EmployerPostResponse updateEmployerPostStatus(Long id, UpdateEmployerPostStatusRequest request) {
        if (request == null || request.getStatus() == null) {
            throw new BadRequestException(ErrorMessage.EMPLOYER_POST_INVALID_STATUS_TRANSITION);
        }

        User employer = getRequiredCurrentEmployer();
        getVerifiedCurrentEmployerCompany(employer);
        EmployerPost post = getOwnedPost(id, employer.getId());
        applyStatus(post, request.getStatus());
        return toResponse(employerPostRepository.save(post));
    }

    @Override
    @Transactional
    public void deleteEmployerPost(Long id) {
        User employer = getRequiredCurrentEmployer();
        EmployerPost post = getOwnedPost(id, employer.getId());
        employerPostRepository.delete(post);
    }

    private Specification<EmployerPost> toSpecification(Long companyId, EmployerPostFilterRequest filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("company").get("id"), companyId));

            if (filter.getStatus() != null) {
                predicates.add(cb.equal(root.get("status"), filter.getStatus()));
            }

            String keyword = normalizeOptional(filter.getKeyword());
            if (keyword != null) {
                String pattern = "%" + keyword.toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern)
                ));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private void applyRequest(EmployerPost post, EmployerPostRequest request, Company company, boolean create) {
        if (request == null) {
            throw new BadRequestException(ErrorMessage.COMMON_INVALID_REQUEST_BODY);
        }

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
        post.setExperienceLevelCode(validateOptionalLookupCode(request.getExperienceLevelCode(), LookupTypes.POST_EXPERIENCE_LEVEL));
        post.setStartTime(request.getStartTime());
        post.setEndTime(request.getEndTime());
        validateTimeRange(post.getStartTime(), post.getEndTime());
        post.setWorkingHourPerDay(request.getWorkingHourPerDay());
        post.setWorkingDayCodes(normalizeCodeList(request.getWorkingDayCodes()));
        post.setWorkingShiftCodes(normalizeCodeList(request.getWorkingShiftCodes()));
        post.setSkillCodes(validateLookupCodes(request.getSkillCodes(), LookupTypes.POST_SKILL));
        post.setBenefitCodes(validateLookupCodes(request.getBenefitCodes(), LookupTypes.POST_BENEFIT));
        post.setJobPositionCode(validateOptionalLookupCode(request.getJobPositionCode(), LookupTypes.POST_JOB_POSITION));
        post.setLanguageCodes(validateLookupCodes(request.getLanguageCodes(), LookupTypes.POST_LANGUAGE));
        post.setIndustryCode(validateOptionalLookupCode(request.getIndustryCode(), LookupTypes.POST_INDUSTRY));
        post.setRequiredDocumentCodes(validateLookupCodes(request.getRequiredDocumentCodes(), LookupTypes.POST_REQUIRED_DOCUMENT));
        post.setWorkConditionCodes(validateLookupCodes(request.getWorkConditionCodes(), LookupTypes.POST_WORK_CONDITION));
        post.setWorkEquipmentCodes(validateLookupCodes(request.getWorkEquipmentCodes(), LookupTypes.POST_WORK_EQUIPMENT));
        post.setReceiveNotifyNewApplication(request.isReceiveNotifyNewApplication());
        post.setShowContactInformation(request.isShowContactInformation());
        post.setAutoApproveApplication(request.isAutoApproveApplication());
        post.setExpireDate(request.getExpireDate());
        post.setPayrollCycle(normalizeOptional(request.getPayrollCycle()));
        post.setLocation(resolveLocation(request.getLocation(), create ? company.getAddress() : post.getLocation()));
        applyStatus(post, request.getStatus() == null ? post.getStatus() : request.getStatus());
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

    private Address resolveLocation(AddressRequest request, Address fallbackAddress) {
        if (request == null) {
            return fallbackAddress;
        }

        Province province = provinceRepository.findByCode(request.getProvinceCode())
                .orElseThrow(() -> new BadRequestException(ErrorMessage.ADDRESS_PROVINCE_INVALID));
        Ward ward = wardRepository.findByCode(request.getWardCode())
                .orElseThrow(() -> new BadRequestException(ErrorMessage.ADDRESS_WARD_INVALID));
        if (ward.getProvince() == null || !Objects.equals(province.getCode(), ward.getProvince().getCode())) {
            throw new BadRequestException(ErrorMessage.ADDRESS_WARD_NOT_IN_PROVINCE);
        }

        Address address = request.getId() == null
                ? new Address()
                : addressRepository.findById(request.getId()).orElse(new Address());
        address.setProvince(province);
        address.setWard(ward);
        address.setDetailAddress(normalize(request.getDetailAddress()));
        address.setLongitude(request.getLongitude());
        address.setLatitude(request.getLatitude());
        return addressRepository.save(address);
    }

    private void applyStatus(EmployerPost post, PostStatus status) {
        if (status == null) {
            return;
        }

        if (status == PostStatus.EXPIRED) {
            throw new BadRequestException(ErrorMessage.EMPLOYER_POST_INVALID_STATUS_TRANSITION);
        }

        if (status == PostStatus.ACTIVE) {
            activate(post);
            return;
        }

        if (status == PostStatus.CLOSED) {
            post.setStatus(PostStatus.CLOSED);
            return;
        }

        post.setStatus(PostStatus.DRAFT);
        post.setActiveDate(null);
    }

    private void activate(EmployerPost post) {
        ensureCompanyVerified(post.getCompany());
        ensureRequiredInformationForActivation(post);
        post.setStatus(PostStatus.ACTIVE);
        if (post.getActiveDate() == null) {
            post.setActiveDate(Instant.now());
        }
        if (post.getExpireDate() == null) {
            post.setExpireDate(Instant.now().plus(DEFAULT_EXPIRE_DAYS, ChronoUnit.DAYS));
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
        validateTimeRange(post.getStartTime(), post.getEndTime());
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
        User user = getRequiredCurrentUser();
        if (user.getRole() != UserRole.EMPLOYER) {
            throw new UnauthorizedException(ErrorMessage.AUTH_INVALID_EMPLOYER_ACCOUNT);
        }
        return user;
    }

    private User getRequiredCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof CurrentUserPrincipal principal)) {
            throw new UnauthorizedException(ErrorMessage.COMMON_UNAUTHORIZED);
        }

        return userRepository.findById(principal.id())
                .orElseThrow(() -> new UnauthorizedException(ErrorMessage.COMMON_UNAUTHORIZED));
    }

    private List<String> validateLookupCodes(List<String> values, String type) {
        List<String> normalizedValues = normalizeCodeList(values);
        if (normalizedValues.isEmpty()) {
            return normalizedValues;
        }

        Set<String> activeCodes = lookupValueRepository.findByTypeAndCodeInAndActiveTrue(type, normalizedValues).stream()
                .map(LookupValue::getCode)
                .collect(Collectors.toSet());
        if (activeCodes.size() != normalizedValues.size()) {
            throw new BadRequestException(ErrorMessage.EMPLOYER_POST_LOOKUP_INVALID);
        }
        return normalizedValues;
    }

    private String validateOptionalLookupCode(String value, String type) {
        String normalizedValue = normalizeOptionalCode(value);
        if (normalizedValue == null) {
            return null;
        }
        return validateRequiredLookupCode(normalizedValue, type);
    }

    private String validateRequiredLookupCode(String value, String type) {
        String normalizedValue = normalizeOptionalCode(value);
        if (normalizedValue == null) {
            throw new BadRequestException(ErrorMessage.EMPLOYER_POST_LOOKUP_INVALID);
        }
        if (lookupValueRepository.findByTypeAndCodeInAndActiveTrue(type, List.of(normalizedValue)).isEmpty()) {
            throw new BadRequestException(ErrorMessage.EMPLOYER_POST_LOOKUP_INVALID);
        }
        return normalizedValue;
    }

    private LookupValueResponse lookupResponse(String type, String code) {
        String normalizedCode = normalizeOptionalCode(code);
        if (normalizedCode == null) {
            return null;
        }
        return lookupValueRepository.findByTypeAndCodeInAndActiveTrue(type, List.of(normalizedCode)).stream()
                .findFirst()
                .map(LookupValueResponse::from)
                .orElse(null);
    }

    private List<LookupValueResponse> lookupResponses(String type, List<String> codes) {
        List<String> normalizedCodes = normalizeCodeList(codes);
        if (normalizedCodes.isEmpty()) {
            return List.of();
        }

        Map<String, LookupValueResponse> lookupByCode = lookupValueRepository
                .findByTypeAndCodeInAndActiveTrue(type, normalizedCodes)
                .stream()
                .collect(Collectors.toMap(LookupValue::getCode, LookupValueResponse::from, (left, right) -> left, LinkedHashMap::new));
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
                lookupResponse(LookupTypes.POST_JOB_POSITION, post.getJobPositionCode()),
                lookupResponses(LookupTypes.POST_LANGUAGE, post.getLanguageCodes()),
                lookupResponse(LookupTypes.POST_INDUSTRY, post.getIndustryCode()),
                lookupResponses(LookupTypes.POST_REQUIRED_DOCUMENT, post.getRequiredDocumentCodes()),
                lookupResponses(LookupTypes.POST_WORK_CONDITION, post.getWorkConditionCodes()),
                lookupResponses(LookupTypes.POST_WORK_EQUIPMENT, post.getWorkEquipmentCodes()));
    }

    private void validateExperienceRange(Integer minExperience, Integer maxExperience) {
        if (minExperience != null && maxExperience != null && minExperience > maxExperience) {
            throw new BadRequestException(ErrorMessage.EMPLOYER_POST_EXPERIENCE_RANGE_INVALID);
        }
    }

    private void validateTimeRange(Instant startTime, Instant endTime) {
        if (startTime != null && endTime != null && !startTime.isBefore(endTime)) {
            throw new BadRequestException(ErrorMessage.EMPLOYER_POST_TIME_RANGE_INVALID);
        }
    }

    private int resolvePage(Integer page) {
        return page == null || page < 0 ? 0 : page;
    }

    private int resolveSize(Integer size) {
        if (size == null || size < 1) {
            return 20;
        }
        return Math.min(size, MAX_PAGE_SIZE);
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




