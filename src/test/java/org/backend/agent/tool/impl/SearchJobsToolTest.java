package org.backend.agent.tool.impl;

import org.backend.address.entity.Province;
import org.backend.agent.tool.AgentContext;
import org.backend.agent.tool.AgentLookupResolver;
import org.backend.lookup.dto.response.LookupValueResponse;
import org.backend.lookup.entity.LookupValue;
import org.backend.post.dto.request.PublicPostFilterRequest;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SearchJobsToolTest {

    private final EmployerPostService postService = mock(EmployerPostService.class);
    private final AgentLookupResolver resolver = mock(AgentLookupResolver.class);
    private final SearchJobsTool tool = new SearchJobsTool(postService, resolver);

    @Test
    void resolvesTextToCodesAndUsesPublicSearchFilters() {
        when(resolver.skill("Java")).thenReturn(Optional.of(lookup("JAVA", "Java")));
        when(resolver.jobPosition("Backend Developer")).thenReturn(Optional.of(lookup("BACKEND_DEVELOPER", "Backend")));
        when(resolver.province("Hà Nội")).thenReturn(Optional.of(Province.builder().code(1L).name("Thành phố Hà Nội").build()));
        when(postService.searchPublicPosts(any())).thenReturn(new PageImpl<>(List.of(job(1L, null, "JAVA"))));
        AgentContext context = new AgentContext(null);

        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) tool.execute(Map.of("skills", List.of("Java"),
                "position", "Backend Developer", "province", "Hà Nội", "work_type", "remote",
                "job_type", "NOT_A_TYPE"), context);

        ArgumentCaptor<PublicPostFilterRequest> captor = ArgumentCaptor.forClass(PublicPostFilterRequest.class);
        verify(postService).searchPublicPosts(captor.capture());
        PublicPostFilterRequest filter = captor.getValue();
        assertEquals("JAVA", filter.getSkillCode());
        assertEquals("BACKEND_DEVELOPER", filter.getJobPositionCode());
        assertEquals(1L, filter.getProvinceCode());
        assertEquals("REMOTE", filter.getWorkType());
        assertNull(filter.getJobType());
        assertEquals(1, result.get("total"));
        assertEquals(List.of(1L), context.jobs().stream().map(card -> card.job().getId()).toList());
        assertEquals(List.of("Java"), context.jobs().get(0).matchedSkills());
    }

    @Test
    void oneQueryPerSkillMergedAndRankedBySharedSkills() {
        when(resolver.skill("Java")).thenReturn(Optional.of(lookup("JAVA", "Java")));
        when(resolver.skill("Spring")).thenReturn(Optional.of(lookup("SPRING_BOOT", "Spring Boot")));
        when(postService.searchPublicPosts(any())).thenReturn(
                new PageImpl<>(List.of(job(1L, null, "JAVA"), job(2L, null, "JAVA", "SPRING_BOOT"))),
                new PageImpl<>(List.of(job(2L, null, "JAVA", "SPRING_BOOT"))));
        AgentContext context = new AgentContext(null);

        tool.execute(Map.of("skills", List.of("Java", "Spring")), context);

        verify(postService, times(2)).searchPublicPosts(any());
        assertEquals(List.of(2L, 1L), context.jobs().stream().map(card -> card.job().getId()).toList());
    }

    @Test
    void unknownSkillFallsBackToKeyword() {
        when(resolver.skill(anyString())).thenReturn(Optional.empty());
        when(postService.searchPublicPosts(any())).thenReturn(new PageImpl<>(List.of()));

        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) tool.execute(Map.of("skills", List.of("Cobol")),
                new AgentContext(null));

        ArgumentCaptor<PublicPostFilterRequest> captor = ArgumentCaptor.forClass(PublicPostFilterRequest.class);
        verify(postService).searchPublicPosts(captor.capture());
        assertEquals("Cobol", captor.getValue().getKeyword());
        assertNull(captor.getValue().getSkillCode());
        assertEquals(List.of("Cobol"), result.get("unrecognized"));
    }

    @Test
    void filtersBySalaryAndExperienceButKeepsNegotiable() {
        when(postService.searchPublicPosts(any())).thenReturn(new PageImpl<>(List.of(
                job(1L, salary(SalaryMode.RANGE, 10_000_000, 15_000_000, null)),
                job(2L, salary(SalaryMode.RANGE, 18_000_000, 25_000_000, null)),
                job(3L, salary(SalaryMode.FIXED, null, null, 12_000_000)),
                job(4L, salary(SalaryMode.NEGOTIABLE, null, null, null)),
                withExperience(job(5L, salary(SalaryMode.FIXED, null, null, 30_000_000)), 5))));
        AgentContext context = new AgentContext(null);

        tool.execute(Map.of("min_salary", 20_000_000, "experience_years", "2"), context);

        assertEquals(List.of(2L, 4L), context.jobs().stream().map(card -> card.job().getId()).toList());
    }

    @Test
    void salaryRuleTreatsMissingAsUnknown() {
        assertTrue(SearchJobsTool.salaryReaches(null, 20_000_000L));
        assertTrue(SearchJobsTool.salaryReaches(salary(SalaryMode.RANGE, 1, null, null), 20_000_000L));
    }

    private static LookupValue lookup(String code, String name) {
        return LookupValue.builder().code(code).name(name).nameEn(name).build();
    }

    private static EmployerPostResponse job(Long id, EmployerSalaryResponse salary, String... skillCodes) {
        return EmployerPostResponse.builder().id(id).title("Job " + id).salary(salary)
                .skills(Arrays.stream(skillCodes).map(code -> LookupValueResponse.builder().code(code)
                        .name(code.equals("JAVA") ? "Java" : "Spring Boot").build()).toList())
                .build();
    }

    private static EmployerPostResponse withExperience(EmployerPostResponse job, int minYears) {
        return EmployerPostResponse.builder().id(job.getId()).title(job.getTitle()).salary(job.getSalary())
                .skills(job.getSkills()).minExperience(minYears).build();
    }

    private static EmployerSalaryResponse salary(SalaryMode mode, Integer min, Integer max, Integer amount) {
        return EmployerSalaryResponse.builder().salaryMode(mode).min(min).max(max).amount(amount)
                .currency("VND").period("MONTH").build();
    }
}
