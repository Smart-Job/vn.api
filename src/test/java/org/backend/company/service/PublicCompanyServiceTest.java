package org.backend.company.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.address.entity.Address;
import org.backend.address.entity.Province;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.company.dto.response.PublicCompanyCardResponse;
import org.backend.company.entity.Company;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.company.repository.CompanyRepository;
import org.backend.company.repository.PublicCompanyQueryRepository;
import org.backend.company.service.impl.PublicCompanyServiceImpl;
import org.backend.payment.entity.SubscriptionPlan;
import org.backend.payment.repository.CompanySubscriptionRepository;
import org.backend.payment.repository.SubscriptionPlanRepository;
import org.backend.post.dto.request.PublicPostFilterRequest;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.post.service.EmployerPostService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PublicCompanyServiceTest {
    private final CompanyRepository companies = mock(CompanyRepository.class);
    private final EmployerPostRepository posts = mock(EmployerPostRepository.class);
    private final EmployerPostService postService = mock(EmployerPostService.class);
    private final PublicCompanyQueryRepository companyQueries = mock(PublicCompanyQueryRepository.class);
    private final CompanySubscriptionRepository subscriptions = mock(CompanySubscriptionRepository.class);
    private final SubscriptionPlanRepository plans = mock(SubscriptionPlanRepository.class);
    private final PublicCompanyServiceImpl service = new PublicCompanyServiceImpl(companies, posts, postService,
            companyQueries, subscriptions, plans);

    @Test
    void companyPageIncludesPublicProfileAndOpenPostCount() {
        Company company = Company.builder().id(7L).name("FlexTech Vietnam")
                .website("https://flextech.example").phone("0912345678")
                .description("Company description").employeeBenefits("Health insurance")
                .activityFieldCodes(List.of("IT"))
                .address(Address.builder().detailAddress("72 Le Loi")
                        .province(Province.builder().code(79L).name("Ho Chi Minh City").build()).build())
                .imageUrls(List.of("/api/v1/files/46/download"))
                .verificationStatus(CompanyVerificationStatus.VERIFIED).build();
        when(companies.findById(7L)).thenReturn(Optional.of(company));
        when(posts.count(any(Specification.class))).thenReturn(3L);

        var response = service.getCompany(7L);

        assertEquals(3L, response.getOpenPostCount());
        assertEquals("https://flextech.example", response.getWebsite());
        assertEquals("0912345678", response.getPhone());
        assertEquals("72 Le Loi", response.getAddress().getDetailAddress());
        assertEquals(List.of("IT"), response.getActivityFieldCodes());
        assertTrue(response.getImageUrls().getFirst().endsWith("/api/v1/files/46/download"));
        var json = new ObjectMapper().valueToTree(response);
        assertFalse(json.has("ownerUserId"));
        assertFalse(json.has("latestVerificationRequest"));
        assertFalse(json.has("imageFileIds"));
    }

    @Test
    void unverifiedCompanyHasNoPublicPageOrJobs() {
        Company company = Company.builder().id(7L)
                .verificationStatus(CompanyVerificationStatus.PENDING).build();
        when(companies.findById(7L)).thenReturn(Optional.of(company));

        ResourceNotFoundException detail = assertThrows(ResourceNotFoundException.class,
                () -> service.getCompany(7L));
        assertEquals(ErrorMessage.PUBLIC_COMPANY_NOT_FOUND, detail.getErrorMessage());
        assertThrows(ResourceNotFoundException.class, () -> service.getOpenPosts(7L, 0, 20));
        verify(postService, never()).searchPublicPosts(any());
    }

    @Test
    void jobsAreScopedToCompanyAndSortedNewest() {
        when(companies.findById(7L)).thenReturn(Optional.of(Company.builder().id(7L)
                .verificationStatus(CompanyVerificationStatus.VERIFIED).build()));
        when(postService.searchPublicPosts(any())).thenReturn(new PageImpl<>(List.of()));

        Instant from = Instant.parse("2026-11-01T00:00:00Z");
        Instant to = Instant.parse("2026-11-08T00:00:00Z");
        service.getOpenPosts(7L, from, to, from, to, 2, 12);

        ArgumentCaptor<PublicPostFilterRequest> filter = ArgumentCaptor.forClass(PublicPostFilterRequest.class);
        verify(postService).searchPublicPosts(filter.capture());
        assertEquals(7L, filter.getValue().getCompanyId());
        assertEquals(2, filter.getValue().getPage());
        assertEquals(12, filter.getValue().getSize());
        assertEquals(PublicPostFilterRequest.PublicPostSort.NEWEST, filter.getValue().getSort());
        assertEquals(from, filter.getValue().getCreatedFrom());
        assertEquals(to, filter.getValue().getPostedTo());
    }

    @Test
    void featuredAndSearchUseBoundedSizesAndFetchCardsInPageOrder() {
        service.featured(500);
        verify(companyQueries).findFeaturedRanks(eq(20), any(Instant.class));

        when(companies.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                Company.builder().id(7L).build(), Company.builder().id(8L).build())));
        var profiles = List.of(profile(8L), profile(7L));
        when(companies.findPublicCardsByIds(List.of(7L, 8L))).thenReturn(profiles);
        var count = mock(PublicCompanyQueryRepository.OpenPostCount.class);
        when(count.getCompanyId()).thenReturn(7L);
        when(count.getOpenPostCount()).thenReturn(3L);
        when(companyQueries.countOpenPosts(eq(List.of(7L, 8L)), any(Instant.class))).thenReturn(List.of(count));

        var result = service.search(" Flex ", -2, 500);

        assertEquals(List.of(7L, 8L), result.map(PublicCompanyCardResponse::id).getContent());
        assertEquals(List.of(3L, 0L), result.map(PublicCompanyCardResponse::openPostCount).getContent());
        verify(companies).findAll(any(Specification.class), org.mockito.ArgumentMatchers.<Pageable>argThat(page ->
                page.getPageNumber() == 0 && page.getPageSize() == 100
                        && page.getSort().getOrderFor("name").isIgnoreCase()));
        verify(companyQueries).countOpenPosts(eq(List.of(7L, 8L)), any(Instant.class));
    }

    @Test
    void featuredKeepsRankOrderAndAddsCurrentOrFreePlan() {
        var vipRank = mock(PublicCompanyQueryRepository.FeaturedRank.class);
        when(vipRank.getCompanyId()).thenReturn(8L);
        when(vipRank.getOpenPostCount()).thenReturn(3L);
        var freeRank = mock(PublicCompanyQueryRepository.FeaturedRank.class);
        when(freeRank.getCompanyId()).thenReturn(7L);
        when(freeRank.getOpenPostCount()).thenReturn(1L);
        when(companyQueries.findFeaturedRanks(eq(8), any(Instant.class))).thenReturn(List.of(vipRank, freeRank));
        var profiles = List.of(profile(7L), profile(8L));
        when(companies.findPublicCardsByIds(List.of(8L, 7L))).thenReturn(profiles);

        var vip = mock(CompanySubscriptionRepository.CurrentPlan.class);
        when(vip.getCompanyId()).thenReturn(8L);
        when(vip.getPlanCode()).thenReturn("VIP");
        when(vip.getPlanName()).thenReturn("VIP");
        when(vip.getBadgeLabel()).thenReturn("VIP");
        when(vip.getListingPriority()).thenReturn(1);
        when(subscriptions.findCurrentByCompanyIds(eq(List.of(8L, 7L)), any(Instant.class))).thenReturn(List.of(vip));
        when(plans.findFirstByFreeTrue()).thenReturn(Optional.of(SubscriptionPlan.builder()
                .code("FREE").name("Free").listingPriority(0).build()));

        var cards = service.featured(null);

        assertEquals(List.of(8L, 7L), cards.stream().map(PublicCompanyCardResponse::id).toList());
        assertEquals(List.of(3L, 1L), cards.stream().map(PublicCompanyCardResponse::openPostCount).toList());
        assertEquals(List.of("VIP", "FREE"), cards.stream().map(PublicCompanyCardResponse::planCode).toList());
    }

    private static CompanyRepository.PublicCard profile(Long id) {
        var profile = mock(CompanyRepository.PublicCard.class);
        when(profile.getId()).thenReturn(id);
        when(profile.getName()).thenReturn("Company " + id);
        return profile;
    }
}
