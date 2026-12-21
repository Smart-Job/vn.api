package org.backend.company.service.impl;

import org.backend.audit.AdminAuditService;
import org.backend.role.service.AdminAccessPolicy;
import org.backend.company.permissions.CompanyPermission;
import org.backend.company.dto.request.admin.AdminUpdateCompanyRequest;
import org.backend.company.dto.response.admin.AdminCompanyVerificationDetailResponse;
import org.backend.company.dto.response.admin.AdminCompanyVerificationRequestResponse;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.backend.lookup.service.LookupReferences;
import org.backend.address.entity.Address;
import org.backend.address.entity.Province;
import org.backend.address.entity.Ward;
import org.backend.address.repository.AddressRepository;
import org.backend.address.repository.ProvinceRepository;
import org.backend.address.repository.WardRepository;
import org.backend.application.enums.ApplicationStatus;
import org.backend.application.repository.ApplicationRepository;
import org.backend.address.service.AddressService;
import org.backend.common.exception.BadRequestException;
import org.backend.common.cache.CacheConfig;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.exception.UnauthorizedException;
import org.backend.common.response.PageResponse;
import org.backend.company.dto.request.ApproveCompanyVerificationRequest;
import org.backend.company.dto.request.RejectCompanyVerificationRequest;
import org.backend.company.dto.request.SubmitCompanyVerificationRequest;
import org.backend.company.dto.request.UpdateCompanyRequest;
import org.backend.company.dto.request.admin.AdminUpdateCompanyVerificationStatusRequest;
import org.backend.company.dto.response.CompanyResponse;
import org.backend.company.dto.response.CompanyVerificationHistoryResponse;
import org.backend.company.dto.response.CompanyVerificationRequestResponse;
import org.backend.company.dto.response.admin.AdminCompanyDetailResponse;
import org.backend.company.dto.response.admin.AdminCompanyOverviewResponse;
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
import org.backend.company.service.CompanyAdminProjection;
import org.backend.file.entity.CommonFile;
import org.backend.file.enums.FileType;
import org.backend.file.repository.CommonFileRepository;
import org.backend.lookup.constant.LookupTypes;
import org.backend.lookup.dto.response.LookupValueResponse;
import org.backend.lookup.entity.LookupValue;
import org.backend.lookup.repository.LookupValueRepository;
import org.backend.post.enums.PostStatus;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.service.UserService;
import org.springframework.data.domain.Page;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CompanyServiceImpl implements CompanyService {

    private final AdminAccessPolicy access;
    private final AdminAuditService audit;
    private final CompanyRepository companyRepository;
    private final LookupValueRepository lookupValueRepository;
    private final CompanyVerificationRequestRepository verificationRequestRepository;
    private final CompanyVerificationHistoryRepository verificationHistoryRepository;
    private final UserService userService;
    private final AddressService addressService;
    private final CommonFileRepository commonFileRepository;
    private final EmployerPostRepository employerPostRepository;
    private final ApplicationRepository applicationRepository;
    private final CompanyAdminProjection adminProjection;

    @Override
    @Transactional
    public CompanyResponse getCurrentEmployerCompany() {
        return toCompanyResponse(getOrCreateCurrentEmployerCompany());
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_POST_SEARCH, CacheConfig.PUBLIC_POST_DETAIL}, allEntries = true)
    public CompanyResponse updateCurrentEmployerCompany(UpdateCompanyRequest request) {
        Company company = lockCompany(getOrCreateCurrentEmployerCompany().getId());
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
            Instant createdFrom,
            Instant createdTo,
            Pageable pageable) {
        org.backend.common.dto.BaseFilter.validateRange(createdFrom, createdTo, "createdFrom/createdTo");
        access.requireAdmin(CompanyPermission.COMPANY_VERIFICATION_READ);
        Page<AdminCompanySummaryResponse> companies = companyRepository
                .findAll(buildCompanySearchSpec(keyword, verificationStatus, companyType, ownerUserId, provinceCode,
                        createdFrom, createdTo), pageable)
                .map(AdminCompanySummaryResponse::from);

        return PageResponse.from(companies);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AdminCompanyDetailResponse getAdminCompanyById(Long companyId) {
        access.requireAdmin(CompanyPermission.COMPANY_VERIFICATION_READ);
        Company company = getCompanyWithOwnerAndAddress(companyId);
        CompanyVerificationRequest latestRequest = verificationRequestRepository
                .findFirstByCompanyIdOrderBySubmittedAtDescIdDesc(company.getId())
                .orElse(null);

        return adminCompanyResponse(company, latestRequest);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AdminCompanyOverviewResponse getAdminCompanyOverview(Long companyId) {
        access.requireAdmin(CompanyPermission.COMPANY_VERIFICATION_READ);
        Company company = getCompanyWithOwnerAndAddress(companyId);
        CompanyVerificationRequest latestRequest = verificationRequestRepository
                .findFirstByCompanyIdOrderBySubmittedAtDescIdDesc(company.getId())
                .orElse(null);

        return AdminCompanyOverviewResponse.builder()
                .company(adminCompanyResponse(company, latestRequest))
                .postCount(employerPostRepository.countByCompany_Id(companyId))
                .applicationCount(applicationRepository.countByPost_Company_Id(companyId))
                .postsByStatus(toPostStatusMap(employerPostRepository.countByStatusForCompany(companyId)))
                .applicationsByStatus(toApplicationStatusMap(applicationRepository.countByStatusForCompany(companyId)))
                .build();
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_POST_SEARCH, CacheConfig.PUBLIC_POST_DETAIL}, allEntries = true)
    public AdminCompanyDetailResponse updateAdminCompany(Long companyId, AdminUpdateCompanyRequest request) {
        User actor = access.beginMutation(CompanyPermission.COMPANY_PROFILE_UPDATE);
        Company company = lockAdminCompany(companyId);
        requireVersion(adminProjection.company(companyId).version(), request.getExpectedVersion());
        if ((company.getVerificationStatus() == CompanyVerificationStatus.VERIFIED
                || company.getVerificationStatus() == CompanyVerificationStatus.PENDING)
                && legalIdentityChanged(company, request)) {
            throw new ConflictException("Resolve or revoke verification before changing company legal identity");
        }
        Map<String, Object> before = companyState(company);
        Company savedCompany = updateCompanyProfile(company, request);
        companyRepository.flush();
        adminProjection.refreshCompany(savedCompany);
        audit.record(actor, "COMPANY_PROFILE_UPDATE", "COMPANY", companyId, before, companyState(savedCompany));
        CompanyVerificationRequest latestRequest = verificationRequestRepository
                .findFirstByCompanyIdOrderBySubmittedAtDescIdDesc(savedCompany.getId())
                .orElse(null);

        return adminCompanyResponse(savedCompany, latestRequest);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_POST_SEARCH, CacheConfig.PUBLIC_POST_DETAIL}, allEntries = true)
    public AdminCompanyDetailResponse updateAdminCompanyVerificationStatus(
            Long companyId,
            AdminUpdateCompanyVerificationStatusRequest request) {
        User actor = access.beginMutation(CompanyPermission.COMPANY_VERIFICATION_REVIEW);
        Company company = lockAdminCompany(companyId);
        requireVersion(adminProjection.company(companyId).version(), request.getExpectedVersion());
        String note = requiredNote(request.getNote());
        CompanyVerificationStatus target = request.getVerificationStatus();
        boolean reconsider = company.getVerificationStatus() == CompanyVerificationStatus.REJECTED
                && target == CompanyVerificationStatus.VERIFIED;
        if (reconsider || (company.getVerificationStatus() == CompanyVerificationStatus.PENDING
                && (target == CompanyVerificationStatus.VERIFIED || target == CompanyVerificationStatus.REJECTED))) {
            // The locked company version includes the dossier and its review history.
            CompanyVerificationRequest dossier = lockLatestDossier(companyId);
            if (reconsider && verificationRequestRepository.existsByCompanyIdAndStatus(
                    companyId, CompanyVerificationRequestStatus.PENDING)) {
                throw new BadRequestException(ErrorMessage.COMPANY_VERIFICATION_REQUEST_PENDING);
            }
            boolean approve = target == CompanyVerificationStatus.VERIFIED;
            CompanyVerificationRequest reviewed = applyReview(actor, company, dossier,
                    adminProjection.request(dossier.getId()).version(),
                    approve ? CompanyVerificationRequestStatus.APPROVED : CompanyVerificationRequestStatus.REJECTED,
                    target, approve ? null : note, approve ? note : null);
            return adminCompanyResponse(company, reviewed);
        }
        if (company.getVerificationStatus() != CompanyVerificationStatus.VERIFIED
                || target != CompanyVerificationStatus.REJECTED) {
            // Reserve version conflicts for stale clients. This choice is invalid even on a fresh page.
            throw new BadRequestException(switch (company.getVerificationStatus()) {
                case NOT_SUBMITTED -> ErrorMessage.COMPANY_VERIFICATION_FROM_NOT_SUBMITTED;
                case REJECTED -> ErrorMessage.COMPANY_VERIFICATION_FROM_REJECTED;
                case PENDING -> ErrorMessage.COMPANY_VERIFICATION_FROM_PENDING;
                case VERIFIED -> ErrorMessage.COMPANY_VERIFICATION_FROM_VERIFIED;
            });
        }
        if (verificationRequestRepository.existsByCompanyIdAndStatus(companyId, CompanyVerificationRequestStatus.PENDING)) {
            throw new ConflictException(ErrorMessage.COMPANY_VERIFICATION_REQUEST_PENDING);
        }
        Map<String, Object> before = companyState(company);
        company.setVerificationStatus(CompanyVerificationStatus.REJECTED);
        Company savedCompany = companyRepository.saveAndFlush(company);
        adminProjection.refreshCompany(savedCompany);
        Map<String, Object> after = new java.util.LinkedHashMap<>(companyState(savedCompany));
        after.put("note", note);
        audit.record(actor, "COMPANY_VERIFICATION_REVOKE", "COMPANY", companyId, before, after);
        CompanyVerificationRequest latestRequest = verificationRequestRepository
                .findFirstByCompanyIdOrderBySubmittedAtDescIdDesc(savedCompany.getId())
                .orElse(null);

        return adminCompanyResponse(savedCompany, latestRequest);
    }

    private Company updateCompanyProfile(Company company, UpdateCompanyRequest request) {
        String taxCode = normalize(request.getTaxCode());
        if (companyRepository.existsByTaxCodeIgnoreCaseAndIdNot(taxCode, company.getId())) {
            throw new ConflictException(ErrorMessage.COMPANY_TAX_CODE_ALREADY_EXISTS);
        }

        List<String> activityFieldCodes = normalizeCodeList(request.getActivityFieldCodes());
        String mainActivityCode = normalizeCode(request.getMainActivityCode());
        validateLookupCodes(activityFieldCodes, mainActivityCode, company);
        String market = normalizeOptionalCode(request.getMarket());
        String targetCustomers = normalizeOptionalCode(request.getTargetCustomers());
        validateOptionalLookupCode(LookupTypes.COMPANY_MARKET, market, company.getMarket(), ErrorMessage.COMPANY_MARKET_INVALID);
        validateOptionalLookupCode(LookupTypes.COMPANY_TARGET_CUSTOMER, targetCustomers, company.getTargetCustomers(), ErrorMessage.COMPANY_TARGET_CUSTOMER_INVALID);

        CommonFile logoFile = request.isNoLogo()
                ? null
                : validateOptionalFile(request.getLogoFileId(), Set.of(FileType.COMPANY_LOGO));
        List<CommonFile> imageFiles = validateFileList(request.getImageFileIds(), Set.of(FileType.IMAGE, FileType.COMPANY_COVER));

        company.setCompanyType(request.getCompanyType());
        company.setTaxCode(taxCode);
        company.setName(normalize(request.getName()));
        company.setTradeName(resolveTradeName(request));
        company.setTradeNameSameAsRegisteredName(request.isTradeNameSameAsRegisteredName());
        company.setNoWebsite(request.isNoWebsite());
        company.setWebsite(request.isNoWebsite() ? null : normalizeOptional(request.getWebsite()));
        company.setActivityFieldCodes(activityFieldCodes);
        company.setMainActivityCode(mainActivityCode);
        company.setMarket(market);
        company.setTargetCustomers(targetCustomers);
        company.setPhone(normalizeOptional(request.getPhone()));
        company.setAddress(addressService.save(request.getAddress(), company.getAddress()));
        company.setNoLogo(request.isNoLogo());
        company.setLogoFileId(logoFile == null ? null : logoFile.getId());
        company.setLogoUrl(logoFile == null ? null : logoFile.getFilePath());
        company.setDescription(normalize(request.getDescription()));
        company.setEmployeeBenefits(normalizeOptional(request.getEmployeeBenefits()));
        company.setImageFileIds(imageFiles.stream().map(CommonFile::getId).collect(Collectors.toCollection(ArrayList::new)));
        company.setImageUrls(imageFiles.stream().map(CommonFile::getFilePath).collect(Collectors.toCollection(ArrayList::new)));

        return companyRepository.save(company);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_POST_SEARCH, CacheConfig.PUBLIC_POST_DETAIL}, allEntries = true)
    public CompanyVerificationRequestResponse submitBusinessRegistration(SubmitCompanyVerificationRequest request) {
        // Serialize submission with Admin decisions without changing the Employer API contract.
        Company company = lockCompany(getOrCreateCurrentEmployerCompany().getId());
        ensureCompanyProfileCompleted(company);
        CommonFile businessRegistrationFile = requireFile(
                request.getBusinessRegistrationDocumentFileId(),
                Set.of(FileType.BUSINESS_REGISTRATION));

        if (verificationRequestRepository.existsByCompanyIdAndStatus(company.getId(), CompanyVerificationRequestStatus.PENDING)) {
            throw new ConflictException(ErrorMessage.COMPANY_VERIFICATION_REQUEST_PENDING);
        }

        CompanyVerificationRequest verificationRequest = verificationRequestRepository.save(CompanyVerificationRequest.builder()
                .company(company)
                .businessRegistrationDocumentFileId(businessRegistrationFile.getId())
                .businessRegistrationDocumentUrl(businessRegistrationFile.getFilePath())
                .status(CompanyVerificationRequestStatus.PENDING)
                .build());

        company.setVerificationStatus(CompanyVerificationStatus.PENDING);
        companyRepository.save(company);
        verificationRequestRepository.flush();
        companyRepository.flush();
        return CompanyVerificationRequestResponse.from(verificationRequest);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_POST_SEARCH, CacheConfig.PUBLIC_POST_DETAIL}, allEntries = true)
    public AdminCompanyVerificationRequestResponse approveCompanyVerificationRequest(Long requestId, ApproveCompanyVerificationRequest request) {
        return reviewCompanyVerificationRequest(
                requestId,
                CompanyVerificationRequestStatus.APPROVED,
                CompanyVerificationStatus.VERIFIED,
                null,
                request == null ? null : request.getNote(),
                request == null ? null : request.getExpectedVersion());
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_POST_SEARCH, CacheConfig.PUBLIC_POST_DETAIL}, allEntries = true)
    public AdminCompanyVerificationRequestResponse rejectCompanyVerificationRequest(Long requestId, RejectCompanyVerificationRequest request) {
        return reviewCompanyVerificationRequest(
                requestId,
                CompanyVerificationRequestStatus.REJECTED,
                CompanyVerificationStatus.REJECTED,
                normalize(request.getRejectionReason()),
                normalizeOptional(request.getNote()),
                request.getExpectedVersion());
    }

    @Override
    @Transactional(readOnly = true)
    public List<CompanyVerificationHistoryResponse> getCompanyVerificationRequestHistories(Long requestId) {
        access.requireAdmin(CompanyPermission.COMPANY_VERIFICATION_READ);
        if (!verificationRequestRepository.existsById(requestId)) {
            throw new ResourceNotFoundException(ErrorMessage.COMPANY_VERIFICATION_REQUEST_NOT_FOUND);
        }

        return verificationHistoryRepository.findByVerificationRequestIdOrderByReviewedAtDescIdDesc(requestId)
                .stream()
                .map(CompanyVerificationHistoryResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CompanyVerificationHistoryResponse> getCompanyVerificationHistories(Long companyId) {
        access.requireAdmin(CompanyPermission.COMPANY_VERIFICATION_READ);
        if (!companyRepository.existsById(companyId)) {
            throw new ResourceNotFoundException(ErrorMessage.COMMON_RESOURCE_NOT_FOUND);
        }

        return verificationHistoryRepository.findByCompanyIdOrderByReviewedAtDescIdDesc(companyId)
                .stream()
                .map(CompanyVerificationHistoryResponse::from)
                .toList();
    }

    private CompanyResponse toCompanyResponse(Company company) {
        CompanyVerificationRequestResponse latestVerificationRequest = verificationRequestRepository
                .findFirstByCompanyIdOrderBySubmittedAtDescIdDesc(company.getId())
                .map(CompanyVerificationRequestResponse::from)
                .orElse(null);
        return CompanyResponse.from(company, latestVerificationRequest);
    }

    private Company getCompanyWithOwnerAndAddress(Long companyId) {
        return companyRepository.findWithOwnerAndAddressById(companyId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.COMMON_RESOURCE_NOT_FOUND));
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

    private Specification<Company> buildCompanySearchSpec(
            String keyword,
            CompanyVerificationStatus verificationStatus,
            CompanyType companyType,
            Long ownerUserId,
            Long provinceCode, Instant createdFrom, Instant createdTo) {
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
            if (createdFrom != null) predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("createdAt"), createdFrom));
            if (createdTo != null) predicates.add(criteriaBuilder.lessThan(root.get("createdAt"), createdTo));

            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private AdminCompanyVerificationRequestResponse reviewCompanyVerificationRequest(
            Long requestId,
            CompanyVerificationRequestStatus newRequestStatus,
            CompanyVerificationStatus newCompanyStatus,
            String rejectionReason,
            String note,
            Long expectedVersion) {
        User reviewer = access.beginMutation(CompanyPermission.COMPANY_VERIFICATION_REVIEW);
        Long companyId = verificationRequestRepository.findCompanyId(requestId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.COMPANY_VERIFICATION_REQUEST_NOT_FOUND));
        Company company = lockAdminCompany(companyId);
        CompanyVerificationRequest dossier = lockLatestDossier(companyId);
        if (!requestId.equals(dossier.getId())) {
            throw new ConflictException("Only the latest pending dossier can be reviewed");
        }
        long requestVersion = adminProjection.request(requestId).version();
        requireVersion(requestVersion, expectedVersion);
        // Queue decisions are single-use. Only the company status endpoint can reconsider a rejection.
        if (company.getVerificationStatus() != CompanyVerificationStatus.PENDING) {
            throw new ConflictException(ErrorMessage.COMPANY_VERIFICATION_REQUEST_ALREADY_REVIEWED);
        }
        return adminRequestResponse(applyReview(reviewer, company, dossier, requestVersion, newRequestStatus,
                newCompanyStatus, rejectionReason, note));
    }

    private CompanyVerificationRequest lockLatestDossier(Long companyId) {
        CompanyVerificationRequest latest = verificationRequestRepository
                .findFirstByCompanyIdOrderBySubmittedAtDescIdDesc(companyId)
                .orElseThrow(() -> new ConflictException("No current verification dossier"));
        CompanyVerificationRequest dossier = verificationRequestRepository.findForUpdate(latest.getId())
                .orElseThrow(() -> new ConflictException("Verification dossier no longer available"));
        adminProjection.refreshRequest(dossier);
        return dossier;
    }

    private CompanyVerificationRequest applyReview(User reviewer, Company company,
            CompanyVerificationRequest verificationRequest, long requestVersion, CompanyVerificationRequestStatus newRequestStatus,
            CompanyVerificationStatus newCompanyStatus, String rejectionReason, String note) {
        Long companyId = company.getId();
        Long requestId = verificationRequest.getId();
        boolean pending = company.getVerificationStatus() == CompanyVerificationStatus.PENDING
                && verificationRequest.getStatus() == CompanyVerificationRequestStatus.PENDING;
        boolean reconsider = company.getVerificationStatus() == CompanyVerificationStatus.REJECTED
                && verificationRequest.getStatus() == CompanyVerificationRequestStatus.REJECTED
                && newRequestStatus == CompanyVerificationRequestStatus.APPROVED
                && newCompanyStatus == CompanyVerificationStatus.VERIFIED;
        if (!pending && !reconsider) {
            throw new ConflictException(ErrorMessage.COMPANY_VERIFICATION_REQUEST_ALREADY_REVIEWED);
        }
        if (newRequestStatus == CompanyVerificationRequestStatus.APPROVED) {
            access.requireAdmin(CompanyPermission.COMPANY_VERIFICATION_READ);
            CommonFile document = requireFile(verificationRequest.getBusinessRegistrationDocumentFileId(), Set.of(FileType.BUSINESS_REGISTRATION));
            if (document.getOwnerUserId() == null || company.getOwner() == null
                    || !document.getOwnerUserId().equals(company.getOwner().getId())) {
                throw new BadRequestException("Verification document must belong to the company owner");
            }
        } else {
            rejectionReason = requiredNote(rejectionReason);
        }
        if (note != null && note.length() > 500) {
            throw new BadRequestException("Note must not exceed 500 characters");
        }
        Map<String, Object> before = new java.util.LinkedHashMap<>(companyState(company));
        before.put("requestStatus", verificationRequest.getStatus());
        before.put("requestVersion", requestVersion);
        CompanyVerificationRequestStatus previousRequestStatus = verificationRequest.getStatus();
        CompanyVerificationStatus previousCompanyStatus = company.getVerificationStatus();
        Instant reviewedAt = Instant.now();

        verificationRequest.setStatus(newRequestStatus);
        verificationRequest.setReviewedAt(reviewedAt);
        verificationRequest.setRejectionReason(rejectionReason);
        company.setVerificationStatus(newCompanyStatus);

        CompanyVerificationRequest savedRequest = verificationRequestRepository.save(verificationRequest);
        companyRepository.save(company);

        verificationHistoryRepository.save(CompanyVerificationHistory.builder()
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

        verificationRequestRepository.flush();
        companyRepository.flush();
        verificationHistoryRepository.flush();
        adminProjection.refreshCompany(company);
        adminProjection.refreshRequest(savedRequest);
        Map<String, Object> after = new java.util.LinkedHashMap<>(companyState(company));
        after.put("requestStatus", savedRequest.getStatus());
        after.put("requestVersion", adminProjection.request(requestId).version());
        after.put("companyId", companyId);
        after.put("documentFileId", savedRequest.getBusinessRegistrationDocumentFileId());
        after.put("note", normalizeOptional(note));
        after.put("rejectionReason", rejectionReason);
        audit.record(reviewer, "COMPANY_VERIFICATION_" + newRequestStatus.name(), "COMPANY_VERIFICATION_REQUEST", requestId, before, after);
        return savedRequest;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<AdminCompanyVerificationRequestResponse> getAdminVerificationRequests(
            CompanyVerificationRequestStatus status, Long companyId, String keyword,
            Instant submittedFrom, Instant submittedTo, Pageable pageable) {
        org.backend.common.dto.BaseFilter.validateRange(submittedFrom, submittedTo, "submittedFrom/submittedTo");
        access.requireAdmin(CompanyPermission.COMPANY_VERIFICATION_READ);
        Specification<CompanyVerificationRequest> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) predicates.add(cb.equal(root.get("status"), status));
            if (companyId != null) predicates.add(cb.equal(root.get("company").get("id"), companyId));
            if (submittedFrom != null) predicates.add(cb.greaterThanOrEqualTo(root.get("submittedAt"), submittedFrom));
            if (submittedTo != null) predicates.add(cb.lessThan(root.get("submittedAt"), submittedTo));
            if (StringUtils.hasText(keyword)) {
                String pattern = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(cb.like(cb.lower(root.get("company").get("name")), pattern),
                        cb.like(cb.lower(root.get("company").get("taxCode")), pattern)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        var page = verificationRequestRepository.findAll(spec, pageable);
        var metadata = adminProjection.requests(page.getContent().stream().map(CompanyVerificationRequest::getId).toList());
        return PageResponse.from(page.map(request ->
                AdminCompanyVerificationRequestResponse.from(request, metadata.get(request.getId()))));
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AdminCompanyVerificationDetailResponse getAdminVerificationRequest(Long requestId) {
        access.requireAdmin(CompanyPermission.COMPANY_VERIFICATION_READ);
        var request = verificationRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.COMPANY_VERIFICATION_REQUEST_NOT_FOUND));
        return AdminCompanyVerificationDetailResponse.builder()
                .company(getAdminCompanyById(request.getCompany().getId()))
                .verificationRequest(adminRequestResponse(request))
                .histories(getCompanyVerificationRequestHistories(requestId)).build();
    }

    private Company lockCompany(Long companyId) {
        Company company = companyRepository.findForUpdate(companyId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.COMMON_RESOURCE_NOT_FOUND));
        adminProjection.refreshCompany(company);
        return company;
    }

    private Company lockAdminCompany(Long companyId) {
        Company company = lockCompany(companyId);
        adminProjection.lockContent(company);
        return company;
    }

    private AdminCompanyDetailResponse adminCompanyResponse(Company company, CompanyVerificationRequest latestRequest) {
        var metadata = adminProjection.company(company.getId());
        return AdminCompanyDetailResponse.from(company, latestRequest, metadata.version(), metadata.verificationNote(),
                adminLookupLabel(LookupTypes.COMPANY_MARKET, company.getMarket()),
                adminLookupLabel(LookupTypes.COMPANY_TARGET_CUSTOMER, company.getTargetCustomers()));
    }

    private String adminLookupLabel(String type, String code) {
        if (!StringUtils.hasText(code)) return code;
        return lookupValueRepository.findByTypeAndCodeIn(type, List.of(code)).stream()
                .findFirst()
                .map(LookupValueResponse::from)
                .map(LookupValueResponse::getName)
                .filter(StringUtils::hasText)
                .orElse(code);
    }

    private AdminCompanyVerificationRequestResponse adminRequestResponse(CompanyVerificationRequest request) {
        return AdminCompanyVerificationRequestResponse.from(request, adminProjection.request(request.getId()));
    }

    private void requireVersion(long version, Long expected) {
        if (expected == null || expected < 0) {
            throw new BadRequestException("expectedVersion is required and must be nonnegative");
        }
        if (expected != version) {
            throw new ConflictException(ErrorMessage.COMPANY_MODIFIED);
        }
    }

    private String requiredNote(String note) {
        if (!StringUtils.hasText(note) || note.length() > 500) {
            throw new BadRequestException("A reason of 1 to 500 characters is required");
        }
        return note.trim();
    }

    private Map<String, Object> companyState(Company company) {
        return org.backend.company.service.AdminCompanyAuditSnapshot.of(company,
                adminProjection.company(company.getId()).version());
    }

    private boolean legalIdentityChanged(Company company, UpdateCompanyRequest request) {
        boolean registrationDetailsChanged = company.getCompanyType() != request.getCompanyType()
                || !java.util.Objects.equals(company.getTaxCode(), normalizeOptional(request.getTaxCode()))
                || !java.util.Objects.equals(company.getName(), normalizeOptional(request.getName()));
        if (registrationDetailsChanged) {
            return true;
        }

        Address currentAddress = company.getAddress();
        var requestedAddress = request.getAddress();
        if (currentAddress == null || requestedAddress == null) {
            return currentAddress != null || requestedAddress != null;
        }
        if (!java.util.Objects.equals(
                currentAddress.getDetailAddress(), normalizeOptional(requestedAddress.getDetailAddress()))) {
            return true;
        }
        var provinceCode = currentAddress.getProvince() == null ? null : currentAddress.getProvince().getCode();
        if (!java.util.Objects.equals(provinceCode, requestedAddress.getProvinceCode())) {
            return true;
        }
        var wardCode = currentAddress.getWard() == null ? null : currentAddress.getWard().getCode();
        return !java.util.Objects.equals(wardCode, requestedAddress.getWardCode());
    }

    private Company getOrCreateCurrentEmployerCompany() {
        User user = getRequiredCurrentEmployer();
        return companyRepository.findByOwnerId(user.getId())
                .orElseGet(() -> companyRepository.save(Company.builder()
                        .owner(user)
                        .build()));
    }

    private User getRequiredCurrentEmployer() {
        User user = userService.getCurrentUserLogin();
        if (user.getRole() != UserRole.EMPLOYER) {
            throw new UnauthorizedException(ErrorMessage.AUTH_INVALID_EMPLOYER_ACCOUNT);
        }

        return user;
    }

    private void validateLookupCodes(List<String> selected, String main, Company company) {
        if (!selected.contains(main)) throw new BadRequestException(ErrorMessage.COMPANY_MAIN_ACTIVITY_NOT_IN_ACTIVITY_FIELDS);
        LookupReferences.validate(lookupValueRepository, LookupTypes.COMPANY_ACTIVITY, selected,
                company.getId() == null ? List.of() : company.getActivityFieldCodes(), ErrorMessage.COMPANY_ACTIVITY_FIELD_INVALID);
        LookupReferences.validate(lookupValueRepository, LookupTypes.COMPANY_ACTIVITY, LookupReferences.single(main),
                company.getId() == null ? List.of() : LookupReferences.single(company.getMainActivityCode()), ErrorMessage.COMPANY_ACTIVITY_FIELD_INVALID);
    }

    private void validateOptionalLookupCode(String type, String code, String previous, ErrorMessage error) {
        LookupReferences.validate(lookupValueRepository, type, LookupReferences.single(code), LookupReferences.single(previous), error);
    }

    private CommonFile validateOptionalFile(Long fileId, Set<FileType> allowedTypes) {
        if (fileId == null) {
            return null;
        }
        return requireFile(fileId, allowedTypes);
    }

    private CommonFile requireFile(Long fileId, Set<FileType> allowedTypes) {
        if (fileId == null) {
            throw new BadRequestException(ErrorMessage.FILE_REQUIRED);
        }

        CommonFile file = commonFileRepository.findById(fileId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.FILE_NOT_FOUND));
        if (!isAllowedFileType(file.getType(), allowedTypes)) {
            throw new BadRequestException(ErrorMessage.FILE_TYPE_INVALID);
        }
        return file;
    }

    private List<CommonFile> validateFileList(List<Long> fileIds, Set<FileType> allowedTypes) {
        if (fileIds == null || fileIds.isEmpty()) {
            return new ArrayList<>();
        }

        return fileIds.stream()
                .distinct()
                .map(fileId -> requireFile(fileId, allowedTypes))
                .collect(Collectors.toCollection(ArrayList::new));
    }

    private boolean isAllowedFileType(FileType fileType, Set<FileType> allowedTypes) {
        return fileType != null && allowedTypes.contains(fileType);
    }

    private void ensureCompanyProfileCompleted(Company company) {
        if (company.getCompanyType() == null
                || isBlank(company.getTaxCode())
                || isBlank(company.getName())
                || isBlank(company.getMainActivityCode())
                || isBlank(company.getMarket())
                || isBlank(company.getTargetCustomers())
                || isBlank(company.getPhone())
                || isAddressIncomplete(company.getAddress())
                || isBlank(company.getDescription())
                || company.getActivityFieldCodes() == null
                || company.getActivityFieldCodes().isEmpty()) {
            throw new BadRequestException(ErrorMessage.COMPANY_PROFILE_INCOMPLETE);
        }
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

    private String normalizeOptionalCode(String value) {
        String normalizedValue = normalizeOptional(value);
        return normalizedValue == null ? null : normalizeCode(normalizedValue);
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
