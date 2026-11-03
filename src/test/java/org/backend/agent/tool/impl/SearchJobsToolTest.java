package org.backend.agent.tool.impl;

import org.backend.address.entity.Province;
import org.backend.agent.tool.AgentContext;
import org.backend.agent.tool.AgentLookupResolver;
import org.backend.lookup.dto.response.LookupValueResponse;
import org.backend.lookup.entity.LookupValue;
import org.backend.post.dto.request.PublicPostFilterRequest;
import org.backend.post.dto.request.PublicPostFilterRequest.PublicPostSort;
import org.backend.post.dto.response.EmployerPostResponse;
import org.backend.post.dto.response.EmployerSalaryResponse;
import org.backend.post.enums.SalaryMode;
import org.backend.post.service.EmployerPostService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SearchJobsToolTest {

    private final EmployerPostService postService = mock(EmployerPostService.class);
    private final AgentLookupResolver resolver = mock(AgentLookupResolver.class);
    private final SearchJobsTool tool = new SearchJobsTool(postService, resolver);

    @Test
    void resolvesTextToCodesAndUsesPublicSearchFilters() {
        when(resolver.skill("Java")).thenReturn(Optional.of(lookup("JAVA", "Java")));
        when(resolver.skill("Spring")).thenReturn(Optional.of(lookup("SPRING_BOOT", "Spring Boot")));
        when(resolver.jobPosition("Backend Developer")).thenReturn(Optional.of(lookup("BACKEND_DEVELOPER", "Backend")));
        when(resolver.province("Hà Nội")).thenReturn(Optional.of(Province.builder().code(1L).name("Thành phố Hà Nội").build()));
        when(resolver.province("HCM")).thenReturn(Optional.of(Province.builder().code(79L).name("Thành phố Hồ Chí Minh").build()));
        when(resolver.benefit("Bảo hiểm")).thenReturn(Optional.of(lookup("HEALTH_INSURANCE", "Bảo hiểm sức khỏe")));
        when(resolver.experienceLevel("Junior")).thenReturn(Optional.of(lookup("JUNIOR", "Junior")));
        when(postService.searchPublicPosts(any())).thenReturn(new PageImpl<>(List.of(job(1L, "JAVA"))));
        AgentContext context = new AgentContext(null);

        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) tool.execute(Map.ofEntries(
                Map.entry("skills", List.of("Java", "Spring")),
                Map.entry("positions", List.of("Backend Developer")),
                Map.entry("provinces", List.of("Hà Nội", "HCM")),
                Map.entry("benefits", List.of("Bảo hiểm")),
                Map.entry("experience_level", "Junior"),
                Map.entry("work_types", List.of("remote", "hybrid", "NOT_A_TYPE")),
                Map.entry("job_types", "NOT_A_TYPE"),
                Map.entry("experience_years", 2),
                Map.entry("posted_within_days", "7"),
                Map.entry("featured_only", true),
                Map.entry("sort", "newest")), context);

        PublicPostFilterRequest filter = captureFilter();
        assertEquals(List.of("JAVA", "SPRING_BOOT"), filter.getSkillCodes());
        assertEquals(List.of("BACKEND_DEVELOPER"), filter.getJobPositionCodes());
        assertEquals(List.of(1L, 79L), filter.getProvinceCodes());
        assertEquals(List.of("HEALTH_INSURANCE"), filter.getBenefitCodes());
        assertEquals("JUNIOR", filter.getExperienceLevelCode());
        assertEquals(List.of("REMOTE", "HYBRID"), filter.getWorkTypes());
        assertNull(filter.getJobTypes());
        assertEquals(2, filter.getExperienceYears());
        assertEquals(7, filter.getPostedWithinDays());
        assertEquals(Boolean.TRUE, filter.getFeaturedOnly());
        assertEquals(PublicPostSort.NEWEST, filter.getSort());
        assertNull(filter.getSalaryMin());
        assertNull(filter.getCurrency());
        assertEquals(1, result.get("total"));
        assertEquals(List.of(1L), context.jobs().stream().map(card -> card.job().getId()).toList());
        assertEquals(List.of("Java"), context.jobs().get(0).matchedSkills());
    }

    @Test
    void salaryRangeIsFilteredInDatabaseKeepingNegotiable() {
        when(postService.searchPublicPosts(any())).thenReturn(new PageImpl<>(List.of()));

        tool.execute(Map.of("min_salary", 20_000_000, "max_salary", "30000000"), new AgentContext(null));

        PublicPostFilterRequest filter = captureFilter();
        assertEquals(20_000_000, filter.getSalaryMin());
        assertEquals(30_000_000, filter.getSalaryMax());
        assertEquals("VND", filter.getCurrency());
        assertEquals(Boolean.TRUE, filter.getIncludeNegotiable());
        assertNull(filter.getFeaturedOnly());
    }

    @Test
    void singleQueryRankedBySharedSkills() {
        when(resolver.skill("Java")).thenReturn(Optional.of(lookup("JAVA", "Java")));
        when(resolver.skill("Spring")).thenReturn(Optional.of(lookup("SPRING_BOOT", "Spring Boot")));
        when(postService.searchPublicPosts(any())).thenReturn(
                new PageImpl<>(List.of(job(1L, "JAVA"), job(2L, "JAVA", "SPRING_BOOT"))));
        AgentContext context = new AgentContext(null);

        tool.execute(Map.of("skills", List.of("Java", "Spring")), context);

        assertEquals(List.of(2L, 1L), context.jobs().stream().map(card -> card.job().getId()).toList());
    }

    @Test
    void salaryRanksSureFitFirstThenPartialThenNegotiable() {
        when(postService.searchPublicPosts(any())).thenReturn(new PageImpl<>(List.of(
                withSalary(1L, salary(SalaryMode.NEGOTIABLE, null, null, null)),
                withSalary(2L, salary(SalaryMode.RANGE, 8_000_000, 12_000_000, null)),
                withSalary(3L, salary(SalaryMode.RANGE, 10_000_000, 15_000_000, null)),
                withSalary(4L, salary(SalaryMode.FIXED, null, null, 12_000_000)))));
        AgentContext context = new AgentContext(null);

        tool.execute(Map.of("min_salary", 10_000_000), context);

        assertEquals(List.of(3L, 4L, 2L, 1L), context.jobs().stream().map(card -> card.job().getId()).toList());
        SearchJobsTool.Criteria criteria = new SearchJobsTool.Criteria(Set.of(), null, 10_000_000, null, null);
        assertEquals(List.of(100, 100, 70, 40), context.jobs().stream().map(card -> criteria.score(card.job())).toList());
        // Điểm chỉ để xếp thứ tự: không lên thẻ cho FE, không gửi cho model.
        assertTrue(context.jobs().stream().allMatch(card -> card.matchScore() == null));
    }

    @Test
    void skillsOutweighSalary() {
        when(resolver.skill("Java")).thenReturn(Optional.of(lookup("JAVA", "Java")));
        when(resolver.skill("Spring")).thenReturn(Optional.of(lookup("SPRING_BOOT", "Spring Boot")));
        EmployerPostResponse oneSkillGoodSalary = EmployerPostResponse.builder().id(1L).title("A")
                .salary(salary(SalaryMode.FIXED, null, null, 30_000_000))
                .skills(List.of(LookupValueResponse.builder().code("JAVA").name("Java").build())).build();
        EmployerPostResponse bothSkillsNegotiable = EmployerPostResponse.builder().id(2L).title("B")
                .salary(salary(SalaryMode.NEGOTIABLE, null, null, null))
                .skills(job(2L, "JAVA", "SPRING_BOOT").getSkills()).build();
        when(postService.searchPublicPosts(any())).thenReturn(new PageImpl<>(List.of(oneSkillGoodSalary, bothSkillsNegotiable)));
        AgentContext context = new AgentContext(null);

        tool.execute(Map.of("skills", List.of("Java", "Spring"), "min_salary", 20_000_000), context);

        assertEquals(List.of(2L, 1L), context.jobs().stream().map(card -> card.job().getId()).toList());
    }

    @Test
    void keywordInTitleBeatsCompanyNameOnly() {
        EmployerPostResponse byCompany = EmployerPostResponse.builder().id(1L).title("Kế toán").build();
        EmployerPostResponse byTitle = EmployerPostResponse.builder().id(2L).title("Lập trình viên Java backend").build();
        when(postService.searchPublicPosts(any())).thenReturn(new PageImpl<>(List.of(byCompany, byTitle)));
        AgentContext context = new AgentContext(null);

        tool.execute(Map.of("keyword", "java"), context);

        assertEquals(List.of(2L, 1L), context.jobs().stream().map(card -> card.job().getId()).toList());
    }

    @Test
    void noRankingCriteriaKeepsSearchOrderWithoutScore() {
        when(postService.searchPublicPosts(any())).thenReturn(new PageImpl<>(List.of(job(2L), job(1L))));
        AgentContext context = new AgentContext(null);

        tool.execute(Map.of("work_types", List.of("REMOTE")), context);

        assertEquals(List.of(2L, 1L), context.jobs().stream().map(card -> card.job().getId()).toList());
        assertNull(context.jobs().get(0).matchScore());
    }

    @Test
    void explicitSortKeepsSearchOrder() {
        when(resolver.skill("Java")).thenReturn(Optional.of(lookup("JAVA", "Java")));
        when(resolver.skill("Spring")).thenReturn(Optional.of(lookup("SPRING_BOOT", "Spring Boot")));
        when(postService.searchPublicPosts(any())).thenReturn(
                new PageImpl<>(List.of(job(1L, "JAVA"), job(2L, "JAVA", "SPRING_BOOT"))));
        AgentContext context = new AgentContext(null);

        tool.execute(Map.of("skills", List.of("Java", "Spring"), "sort", "EXPIRING_SOON"), context);

        assertEquals(List.of(1L, 2L), context.jobs().stream().map(card -> card.job().getId()).toList());
    }

    @Test
    void unknownSkillFallsBackToKeyword() {
        when(resolver.skill(anyString())).thenReturn(Optional.empty());
        when(resolver.benefit(anyString())).thenReturn(Optional.empty());
        when(postService.searchPublicPosts(any())).thenReturn(new PageImpl<>(List.of()));

        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) tool.execute(Map.of("skills", List.of("Cobol"),
                "benefits", List.of("Xe đưa đón")), new AgentContext(null));

        PublicPostFilterRequest filter = captureFilter();
        assertEquals("Cobol", filter.getKeyword());
        assertNull(filter.getSkillCodes());
        assertNull(filter.getBenefitCodes());
        assertTrue(((List<?>) result.get("unrecognized")).containsAll(List.of("Cobol", "Xe đưa đón")));
    }

    private PublicPostFilterRequest captureFilter() {
        ArgumentCaptor<PublicPostFilterRequest> captor = ArgumentCaptor.forClass(PublicPostFilterRequest.class);
        verify(postService).searchPublicPosts(captor.capture());
        return captor.getValue();
    }

    private static LookupValue lookup(String code, String name) {
        return LookupValue.builder().code(code).name(name).nameEn(name).build();
    }

    private static EmployerPostResponse withSalary(Long id, EmployerSalaryResponse salary) {
        return EmployerPostResponse.builder().id(id).title("Job " + id).salary(salary).build();
    }

    private static EmployerSalaryResponse salary(SalaryMode mode, Integer min, Integer max, Integer amount) {
        return EmployerSalaryResponse.builder().salaryMode(mode).min(min).max(max).amount(amount)
                .currency("VND").period("MONTH").build();
    }

    private static EmployerPostResponse job(Long id, String... skillCodes) {
        return EmployerPostResponse.builder().id(id).title("Job " + id)
                .skills(Arrays.stream(skillCodes).map(code -> LookupValueResponse.builder().code(code)
                        .name(code.equals("JAVA") ? "Java" : "Spring Boot").build()).toList())
                .build();
    }
}
