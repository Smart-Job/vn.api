package org.backend.company.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.address.entity.Address;
import org.backend.address.entity.Province;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.company.entity.Company;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.company.repository.CompanyRepository;
import org.backend.company.repository.PublicCompanyQueryRepository;
import org.backend.company.service.impl.PublicCompanyServiceImpl;
import org.backend.post.dto.request.PublicPostFilterRequest;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.post.service.EmployerPostService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;
import java.util.Optional;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PublicCompanyServiceTest {
    private final CompanyRepository companies = mock(CompanyRepository.class);
    private final EmployerPostRepository posts = mock(EmployerPostRepository.class);
    private final EmployerPostService postService = mock(EmployerPostService.class);
    private final PublicCompanyQueryRepository companyQueries = mock(PublicCompanyQueryRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-05T00:00:00Z"), ZoneOffset.UTC);
    private final PublicCompanyServiceImpl service = new PublicCompanyServiceImpl(companies, posts, postService,
            companyQueries, clock);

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
    void featuredAndSearchUseBoundedSizesAndSameRankingTime() {
        service.featured(500);
        verify(companyQueries).featured(20, clock.instant());

        service.search(" Flex ", -2, 500);
        verify(companyQueries).search(org.mockito.ArgumentMatchers.eq(" Flex "),
                org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.argThat(page -> page.getPageNumber() == 0 && page.getPageSize() == 100),
                org.mockito.ArgumentMatchers.eq(clock.instant()));
    }
}
