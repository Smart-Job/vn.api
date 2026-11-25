package org.backend.company.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.company.dto.response.PublicCompanyResponse;
import org.backend.company.dto.response.PublicCompanyCardResponse;
import org.backend.company.entity.Company;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.company.repository.CompanyRepository;
import org.backend.company.repository.PublicCompanyQueryRepository;
import org.backend.company.service.PublicCompanyService;
import org.backend.payment.entity.SubscriptionPlan;
import org.backend.payment.repository.CompanySubscriptionRepository;
import org.backend.payment.repository.SubscriptionPlanRepository;
import org.backend.post.dto.request.PublicPostFilterRequest;
import org.backend.post.dto.response.EmployerPostResponse;
import org.backend.post.entity.EmployerPost;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.post.service.EmployerPostService;
import org.backend.post.service.PostPublicationPolicy;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PublicCompanyServiceImpl implements PublicCompanyService {
    private final CompanyRepository companies;
    private final EmployerPostRepository posts;
    private final EmployerPostService postService;
    private final PublicCompanyQueryRepository companyQueries;
    private final CompanySubscriptionRepository subscriptions;
    private final SubscriptionPlanRepository plans;

    @Override
    @Transactional(readOnly = true)
    public List<PublicCompanyCardResponse> featured(Integer limit) {
        int safeLimit = limit == null ? 8 : Math.clamp(limit, 1, 20);
        Instant now = Instant.now();
        var ranked = companyQueries.findFeaturedRanks(safeLimit, now);
        if (ranked.isEmpty()) return List.of();
        List<Long> ids = ranked.stream().map(PublicCompanyQueryRepository.FeaturedRank::getCompanyId).toList();
        Map<Long, Long> counts = ranked.stream().collect(Collectors.toMap(
                PublicCompanyQueryRepository.FeaturedRank::getCompanyId,
                PublicCompanyQueryRepository.FeaturedRank::getOpenPostCount));
        Map<Long, PublicCompanyCardResponse> cards = loadCards(ids, counts, now);
        return ids.stream().map(cards::get).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PublicCompanyCardResponse> search(String keyword, Instant createdFrom, Instant createdTo, Integer page, Integer size) {
        org.backend.common.dto.BaseFilter.validateRange(createdFrom, createdTo, "createdFrom/createdTo");
        int safePage = page == null || page < 0 ? 0 : page;
        int safeSize = size == null || size < 1 ? 20 : Math.min(size, 100);
        var pageable = PageRequest.of(safePage, safeSize,
                Sort.by(Sort.Order.asc("name").ignoreCase(), Sort.Order.asc("id")));
        Page<Company> companiesPage = companies.findAll(publicSearchFilter(keyword, createdFrom, createdTo), pageable);
        if (companiesPage.isEmpty()) return new PageImpl<>(List.of(), pageable, companiesPage.getTotalElements());
        List<Long> ids = companiesPage.map(Company::getId).getContent();
        Instant now = Instant.now();
        Map<Long, Long> counts = companyQueries.countOpenPosts(ids, now).stream().collect(Collectors.toMap(
                PublicCompanyQueryRepository.OpenPostCount::getCompanyId,
                PublicCompanyQueryRepository.OpenPostCount::getOpenPostCount));
        Map<Long, PublicCompanyCardResponse> cards = loadCards(ids, counts, now);
        return companiesPage.map(company -> cards.get(company.getId()));
    }

    private Map<Long, PublicCompanyCardResponse> loadCards(List<Long> ids, Map<Long, Long> counts, Instant now) {
        Map<Long, CompanyRepository.PublicCard> profiles = companies.findPublicCardsByIds(ids).stream()
                .collect(Collectors.toMap(CompanyRepository.PublicCard::getId, Function.identity()));
        Map<Long, CompanySubscriptionRepository.CurrentPlan> currentPlans = subscriptions.findCurrentByCompanyIds(ids, now)
                .stream().collect(Collectors.toMap(CompanySubscriptionRepository.CurrentPlan::getCompanyId,
                        Function.identity()));
        SubscriptionPlan freePlan = plans.findFirstByFreeTrue().orElse(null);
        return ids.stream().collect(Collectors.toMap(Function.identity(), id -> toCard(
                Objects.requireNonNull(profiles.get(id), "Missing company " + id),
                currentPlans.get(id), freePlan, counts.getOrDefault(id, 0L))));
    }

    private static PublicCompanyCardResponse toCard(CompanyRepository.PublicCard profile,
            CompanySubscriptionRepository.CurrentPlan current, SubscriptionPlan free, long openPostCount) {
        String planCode = current != null ? current.getPlanCode() : free != null ? free.getCode() : "FREE";
        String planName = current != null ? current.getPlanName() : free != null ? free.getName() : "FREE";
        String badgeLabel = current != null && current.getBadgeLabel() != null ? current.getBadgeLabel()
                : free != null ? free.getBadgeLabel() : null;
        int listingPriority = current != null && current.getListingPriority() != null ? current.getListingPriority()
                : free != null && free.getListingPriority() != null ? free.getListingPriority() : 0;
        return new PublicCompanyCardResponse(profile.getId(), profile.getName(), profile.getTradeName(),
                profile.getLogoUrl(), profile.getProvinceCode(), profile.getProvinceName(),
                planCode, planName, badgeLabel, listingPriority, openPostCount);
    }

    private static Specification<Company> publicSearchFilter(String keyword, Instant createdFrom, Instant createdTo) {
        Specification<Company> filter = (root, query, cb) ->
                cb.equal(root.get("verificationStatus"), CompanyVerificationStatus.VERIFIED);
        if (createdFrom != null) filter = filter.and((root, query, cb) ->
                cb.greaterThanOrEqualTo(root.get("createdAt"), createdFrom));
        if (createdTo != null) filter = filter.and((root, query, cb) ->
                cb.lessThan(root.get("createdAt"), createdTo));
        String trimmed = keyword == null ? "" : keyword.strip();
        if (!trimmed.isEmpty()) {
            String pattern = "%" + trimmed.toLowerCase(Locale.ROOT)
                    .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            filter = filter.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("name")), pattern, '\\'),
                    cb.like(cb.lower(root.get("tradeName")), pattern, '\\')));
        }
        return filter;
    }

    public Page<PublicCompanyCardResponse> search(String keyword, Integer page, Integer size) {
        return search(keyword, null, null, page, size);
    }

    @Override
    @Transactional(readOnly = true)
    public PublicCompanyResponse getCompany(Long id) {
        Company company = requirePublicCompany(id);
        Specification<EmployerPost> sameCompany = (root, query, cb) -> cb.equal(root.get("company").get("id"), id);
        long openPostCount = posts.count(PostPublicationPolicy.openSpecification(Instant.now()).and(sameCompany));
        return PublicCompanyResponse.from(company, openPostCount);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<EmployerPostResponse> getOpenPosts(Long id, Instant createdFrom, Instant createdTo,
            Instant postedFrom, Instant postedTo, Integer page, Integer size) {
        requirePublicCompany(id);
        PublicPostFilterRequest filter = new PublicPostFilterRequest();
        filter.setCompanyId(id);
        filter.setPage(page);
        filter.setSize(size);
        filter.setSort(PublicPostFilterRequest.PublicPostSort.NEWEST);
        filter.setCreatedFrom(createdFrom);
        filter.setCreatedTo(createdTo);
        filter.setPostedFrom(postedFrom);
        filter.setPostedTo(postedTo);
        return postService.searchPublicPosts(filter);
    }

    public Page<EmployerPostResponse> getOpenPosts(Long id, Integer page, Integer size) {
        return getOpenPosts(id, null, null, null, null, page, size);
    }

    private Company requirePublicCompany(Long id) {
        return companies.findById(id)
                .filter(company -> company.getVerificationStatus() == CompanyVerificationStatus.VERIFIED)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.PUBLIC_COMPANY_NOT_FOUND));
    }
}
