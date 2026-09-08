package org.backend.company.service.impl;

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
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.exception.UnauthorizedException;
import org.backend.common.response.PageResponse;
import org.backend.common.security.CurrentUserPrincipal;
import org.backend.company.dto.request.ApproveCompanyVerificationRequest;
import org.backend.company.dto.request.RejectCompanyVerificationRequest;
import org.backend.company.dto.request.SubmitCompanyVerificationRequest;
import org.backend.company.dto.request.UpdateCompanyRequest;
import org.backend.company.dto.request.admin.AdminUpdateCompanyVerificationStatusRequest;
import org.backend.company.dto.response.CompanyResponse;
import org.backend.company.dto.response.CompanyVerificationHistoryResponse;
import org.backend.company.dto.response.CompanyVerificationRequestResponse;
import org.backend.company.dto.response.admin.AdminCompanyDetailResponse;
import org.backend.company.dto.response.admin.AdminCompanySummaryResponse;
import org.backend.company.entity.Company;
import org.backend.company.entity.CompanyVerificationHistory;
import org.backend.company.entity.CompanyVerificationRequest;
import org.backend.company.enums.CompanyType;
import org.backend.company.enums.CompanyVerificationRequestStatus;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.company.repository.CompanyRepository;
import org.backend.company.repository.CompanyVerificationHistoryRepository;
import org.backend.company.repository.CompanyVerificationRequestRepository;
import org.backend.company.service.CompanyService;
import org.backend.lookup.constant.LookupTypes;
import org.backend.lookup.entity.LookupValue;
import org.backend.lookup.repository.LookupValueRepository;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CompanyServiceImpl implements CompanyService {

    private final CompanyRepository companyRepository;
    private final LookupValueRepository lookupValueRepository;
    private final CompanyVerificationRequestRepository verificationRequestRepository;
    private final CompanyVerificationHistoryRepository verificationHistoryRepository;
    private final UserRepository userRepository;
    private final AddressRepository addressRepository;
    private final ProvinceRepository provinceRepository;
    private final WardRepository wardRepository;

    @Override
    @Transactional
    public CompanyResponse getCurrentEmployerCompany() {
        return CompanyResponse.from(getOrCreateCurrentEmployerCompany());
    }

    @Override
    @Transactional
    public CompanyResponse updateCurrentEmployerCompany(UpdateCompanyRequest request) {
        Company company = getOrCreateCurrentEmployerCompany();
        return CompanyResponse.from(updateCompanyProfile(company, request));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminCompanySummaryResponse> getAdminCompanies(
            String keyword,
            CompanyVerificationStatus verificationStatus,
            CompanyType companyType,
            Long ownerUserId,
            Long provinceCode,
            Pageable pageable) {
        Page<AdminCompanySummaryResponse> companies = companyRepository
                .findAll(buildCompanySearchSpec(keyword, verificationStatus, companyType, ownerUserId, provinceCode), pageable)
                .map(AdminCompanySummaryResponse::from);

        return PageResponse.from(companies);
    }

    @Override
    @Transactional(readOnly = true)
    public AdminCompanyDetailResponse getAdminCompanyById(Long companyId) {
        Company company = getCompanyWithOwnerAndAddress(companyId);
        CompanyVerificationRequest latestRequest = verificationRequestRepository
                .findFirstByCompanyIdOrderBySubmittedAtDesc(company.getId())
                .orElse(null);

        return AdminCompanyDetailResponse.from(company, latestRequest);
    }

    @Override
    @Transactional
    public AdminCompanyDetailResponse updateAdminCompany(Long companyId, UpdateCompanyRequest request) {
        Company company = getCompanyWithOwnerAndAddress(companyId);
        Company savedCompany = updateCompanyProfile(company, request);
        CompanyVerificationRequest latestRequest = verificationRequestRepository
                .findFirstByCompanyIdOrderBySubmittedAtDesc(savedCompany.getId())
                .orElse(null);

        return AdminCompanyDetailResponse.from(savedCompany, latestRequest, normalizeOptional(request.getNote()));
    }

    @Override
    @Transactional
    public AdminCompanyDetailResponse updateAdminCompanyVerificationStatus(
            Long companyId,
            AdminUpdateCompanyVerificationStatusRequest request) {
        Company company = getCompanyWithOwnerAndAddress(companyId);
        company.setVerificationStatus(request.getVerificationStatus());

        Company savedCompany = companyRepository.save(company);
        CompanyVerificationRequest latestRequest = verificationRequestRepository
                .findFirstByCompanyIdOrderBySubmittedAtDesc(savedCompany.getId())
                .orElse(null);

        return AdminCompanyDetailResponse.from(savedCompany, latestRequest);
    }

    private Company updateCompanyProfile(Company company, UpdateCompanyRequest request) {
        String taxCode = normalize(request.getTaxCode());
        if (companyRepository.existsByTaxCodeIgnoreCaseAndIdNot(taxCode, company.getId())) {
            throw new ConflictException(ErrorMessage.COMPANY_TAX_CODE_ALREADY_EXISTS);
        }

        List<String> activityFieldCodes = normalizeCodeList(request.getActivityFieldCodes());
        String mainActivityCode = normalizeCode(request.getMainActivityCode());
        validateLookupCodes(activityFieldCodes, mainActivityCode);

        company.setCompanyType(request.getCompanyType());
        company.setTaxCode(taxCode);
        company.setName(normalize(request.getName()));
        company.setTradeName(resolveTradeName(request));
        company.setTradeNameSameAsRegisteredName(request.isTradeNameSameAsRegisteredName());
        company.setTradeLicenseUrl(normalizeOptional(request.getTradeLicenseUrl()));
        company.setNoWebsite(request.isNoWebsite());
        company.setWebsite(request.isNoWebsite() ? null : normalizeOptional(request.getWebsite()));
        company.setActivityFieldCodes(activityFieldCodes);
        company.setMainActivityCode(mainActivityCode);
        company.setMarket(normalizeOptional(request.getMarket()));
        company.setTargetCustomers(normalizeOptional(request.getTargetCustomers()));
        company.setPhone(normalizeOptional(request.getPhone()));
        company.setAddress(resolveAddress(request.getAddress(), company.getAddress()));
        company.setNoLogo(request.isNoLogo());
        company.setLogoUrl(request.isNoLogo() ? null : normalizeOptional(request.getLogoUrl()));
        company.setDescription(normalize(request.getDescription()));
        company.setEmployeeBenefits(normalizeOptional(request.getEmployeeBenefits()));
        company.setImageUrls(normalizeList(request.getImageUrls()));

        return companyRepository.save(company);
    }

    @Override
    @Transactional
    public CompanyVerificationRequestResponse submitBusinessRegistration(SubmitCompanyVerificationRequest request) {
        Company company = getOrCreateCurrentEmployerCompany();
        ensureCompanyProfileCompleted(company);

        if (verificationRequestRepository.existsByCompanyIdAndStatus(company.getId(), CompanyVerificationRequestStatus.PENDING)) {
            throw new ConflictException(ErrorMessage.COMPANY_VERIFICATION_REQUEST_PENDING);
        }

        CompanyVerificationRequest verificationRequest = verificationRequestRepository.save(CompanyVerificationRequest.builder()
                .company(company)
                .businessRegistrationDocumentUrl(normalize(request.getBusinessRegistrationDocumentUrl()))
                .status(CompanyVerificationRequestStatus.PENDING)
                .build());

        company.setVerificationStatus(CompanyVerificationStatus.PENDING);
        companyRepository.save(company);

        return CompanyVerificationRequestResponse.from(verificationRequest);
    }

    @Override
    @Transactional
    public CompanyVerificationRequestResponse approveCompanyVerificationRequest(Long requestId, ApproveCompanyVerificationRequest request) {
        return reviewCompanyVerificationRequest(
                requestId,
                CompanyVerificationRequestStatus.APPROVED,
                CompanyVerificationStatus.VERIFIED,
                null,
                request == null ? null : request.getNote());
    }

    @Override
    @Transactional
    public CompanyVerificationRequestResponse rejectCompanyVerificationRequest(Long requestId, RejectCompanyVerificationRequest request) {
        return reviewCompanyVerificationRequest(
                requestId,
                CompanyVerificationRequestStatus.REJECTED,
                CompanyVerificationStatus.REJECTED,
                normalize(request.getRejectionReason()),
                normalizeOptional(request.getNote()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<CompanyVerificationHistoryResponse> getCompanyVerificationRequestHistories(Long requestId) {
        if (!verificationRequestRepository.existsById(requestId)) {
            throw new ResourceNotFoundException(ErrorMessage.COMPANY_VERIFICATION_REQUEST_NOT_FOUND);
        }

        return verificationHistoryRepository.findByVerificationRequestIdOrderByReviewedAtDesc(requestId)
                .stream()
                .map(CompanyVerificationHistoryResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CompanyVerificationHistoryResponse> getCompanyVerificationHistories(Long companyId) {
        if (!companyRepository.existsById(companyId)) {
            throw new ResourceNotFoundException(ErrorMessage.COMMON_RESOURCE_NOT_FOUND);
        }

        return verificationHistoryRepository.findByCompanyIdOrderByReviewedAtDesc(companyId)
                .stream()
                .map(CompanyVerificationHistoryResponse::from)
                .toList();
    }

    private Company getCompanyWithOwnerAndAddress(Long companyId) {
        return companyRepository.findWithOwnerAndAddressById(companyId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.COMMON_RESOURCE_NOT_FOUND));
    }

    private Specification<Company> buildCompanySearchSpec(
            String keyword,
            CompanyVerificationStatus verificationStatus,
            CompanyType companyType,
            Long ownerUserId,
            Long provinceCode) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (StringUtils.hasText(keyword)) {
                String pattern = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("name")), pattern),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("tradeName")), pattern),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("taxCode")), pattern),
                        criteriaBuilder.like(criteriaBuilder.lower(root.join("owner").get("email")), pattern),
                        criteriaBuilder.like(criteriaBuilder.lower(root.join("owner").get("fullName")), pattern)));
            }
            if (verificationStatus != null) {
                predicates.add(criteriaBuilder.equal(root.get("verificationStatus"), verificationStatus));
            }
            if (companyType != null) {
                predicates.add(criteriaBuilder.equal(root.get("companyType"), companyType));
            }
            if (ownerUserId != null) {
                predicates.add(criteriaBuilder.equal(root.get("owner").get("id"), ownerUserId));
            }
            if (provinceCode != null) {
                predicates.add(criteriaBuilder.equal(root.get("address").get("province").get("code"), provinceCode));
            }

            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private CompanyVerificationRequestResponse reviewCompanyVerificationRequest(
            Long requestId,
            CompanyVerificationRequestStatus newRequestStatus,
            CompanyVerificationStatus newCompanyStatus,
            String rejectionReason,
            String note) {
        User reviewer = getRequiredCurrentUser();
        CompanyVerificationRequest verificationRequest = verificationRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.COMPANY_VERIFICATION_REQUEST_NOT_FOUND));

        if (verificationRequest.getStatus() != CompanyVerificationRequestStatus.PENDING) {
            throw new BadRequestException(ErrorMessage.COMPANY_VERIFICATION_REQUEST_ALREADY_REVIEWED);
        }

        Company company = verificationRequest.getCompany();
        CompanyVerificationRequestStatus previousRequestStatus = verificationRequest.getStatus();
        CompanyVerificationStatus previousCompanyStatus = company.getVerificationStatus();
        Instant reviewedAt = Instant.now();

        verificationRequest.setStatus(newRequestStatus);
        verificationRequest.setReviewedAt(reviewedAt);
        verificationRequest.setRejectionReason(rejectionReason);
        company.setVerificationStatus(newCompanyStatus);

        CompanyVerificationRequest savedRequest = verificationRequestRepository.save(verificationRequest);
        companyRepository.save(company);

        CompanyVerificationHistory history = verificationHistoryRepository.save(CompanyVerificationHistory.builder()
                .verificationRequest(savedRequest)
                .company(company)
                .reviewer(reviewer)
                .action(newRequestStatus)
                .previousRequestStatus(previousRequestStatus)
                .newRequestStatus(newRequestStatus)
                .previousCompanyStatus(previousCompanyStatus)
                .newCompanyStatus(newCompanyStatus)
                .rejectionReason(rejectionReason)
                .note(normalizeOptional(note))
                .reviewedAt(reviewedAt)
                .build());

        return CompanyVerificationRequestResponse.from(savedRequest, history);
    }

    private Company getOrCreateCurrentEmployerCompany() {
        User user = getRequiredCurrentEmployer();
        return companyRepository.findByOwnerId(user.getId())
                .orElseGet(() -> companyRepository.save(Company.builder()
                        .owner(user)
                        .build()));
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

    private void validateLookupCodes(List<String> activityFieldCodes, String mainActivityCode) {
        if (!activityFieldCodes.contains(mainActivityCode)) {
            throw new BadRequestException(ErrorMessage.COMPANY_MAIN_ACTIVITY_NOT_IN_ACTIVITY_FIELDS);
        }

        Set<String> activeCodes = lookupValueRepository
                .findByTypeAndCodeInAndActiveTrue(LookupTypes.COMPANY_ACTIVITY, activityFieldCodes)
                .stream()
                .map(LookupValue::getCode)
                .collect(Collectors.toSet());
        if (activeCodes.size() != activityFieldCodes.size()) {
            throw new BadRequestException(ErrorMessage.COMPANY_ACTIVITY_FIELD_INVALID);
        }
    }

    private void ensureCompanyProfileCompleted(Company company) {
        if (company.getCompanyType() == null
                || isBlank(company.getTaxCode())
                || isBlank(company.getName())
                || isBlank(company.getMainActivityCode())
                || isAddressIncomplete(company.getAddress())
                || isBlank(company.getDescription())
                || company.getActivityFieldCodes() == null
                || company.getActivityFieldCodes().isEmpty()) {
            throw new BadRequestException(ErrorMessage.COMPANY_PROFILE_INCOMPLETE);
        }
    }

    private Address resolveAddress(AddressRequest request, Address existingAddress) {
        Province province = provinceRepository.findByCode(request.getProvinceCode())
                .orElseThrow(() -> new BadRequestException(ErrorMessage.ADDRESS_PROVINCE_INVALID));
        Ward ward = wardRepository.findByCode(request.getWardCode())
                .orElseThrow(() -> new BadRequestException(ErrorMessage.ADDRESS_WARD_INVALID));

        if (ward.getProvince() == null || !province.getCode().equals(ward.getProvince().getCode())) {
            throw new BadRequestException(ErrorMessage.ADDRESS_WARD_NOT_IN_PROVINCE);
        }

        Address address = existingAddress == null ? new Address() : existingAddress;
        address.setProvince(province);
        address.setWard(ward);
        address.setDetailAddress(normalize(request.getDetailAddress()));
        address.setLongitude(request.getLongitude());
        address.setLatitude(request.getLatitude());
        return addressRepository.save(address);
    }

    private String resolveTradeName(UpdateCompanyRequest request) {
        if (request.isTradeNameSameAsRegisteredName()) {
            return normalize(request.getName());
        }
        return normalizeOptional(request.getTradeName());
    }

    private List<String> normalizeCodeList(List<String> values) {
        if (values == null) {
            return new ArrayList<>();
        }

        Set<String> normalizedValues = new LinkedHashSet<>();
        for (String value : values) {
            String normalizedValue = normalizeOptional(value);
            if (normalizedValue != null) {
                normalizedValues.add(normalizeCode(normalizedValue));
            }
        }
        return new ArrayList<>(normalizedValues);
    }

    private List<String> normalizeList(List<String> values) {
        if (values == null) {
            return new ArrayList<>();
        }

        return values.stream()
                .map(this::normalizeOptional)
                .filter(value -> value != null)
                .collect(Collectors.toCollection(ArrayList::new));
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private boolean isAddressIncomplete(Address address) {
        return address == null
                || isBlank(address.getDetailAddress())
                || address.getProvince() == null
                || address.getWard() == null;
    }

    private String normalizeCode(String value) {
        return normalize(value).toUpperCase(Locale.ROOT);
    }

    private String normalize(String value) {
        return value.trim();
    }

    private String normalizeOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}

