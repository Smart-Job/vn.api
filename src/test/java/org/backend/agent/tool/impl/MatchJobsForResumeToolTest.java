package org.backend.agent.tool.impl;

import org.backend.agent.config.AgentProperties;
import org.backend.agent.dto.AgentResumeSummary;
import org.backend.agent.tool.AgentContext;
import org.backend.home.dto.response.HomeFeaturedJobsResponse;
import org.backend.home.dto.response.HomeJobResponse;
import org.backend.home.service.AiRankOptions;
import org.backend.home.service.HomeService;
import org.backend.post.dto.response.EmployerPostResponse;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MatchJobsForResumeToolTest {

    private final HomeService homeService = mock(HomeService.class);
    private final AgentProperties agentProperties = new AgentProperties();
    private final MatchJobsForResumeTool tool = new MatchJobsForResumeTool(homeService, agentProperties);
    private final AgentContext withResume = new AgentContext(
            new AgentResumeSummary(3L, "CV", null, List.of(), List.of("Java"), null, 1.0));

    @Test
    void onlyAvailableWithAttachedResume() {
        assertTrue(tool.isAvailable(withResume));
        assertFalse(tool.isAvailable(new AgentContext(null)));
    }

    @Test
    void usesAttachedResumeNotModelArgs() {
        HomeJobResponse card = new HomeJobResponse(EmployerPostResponse.builder().id(8L).title("Java").build(),
                false, 82, List.of("Java"));
        when(homeService.getFeaturedJobs(10, 3L, new AiRankOptions("gemini-3.5-flash-lite", 10, 600))).thenReturn(new HomeFeaturedJobsResponse(true, 3L, "CV", List.of(card)));

        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) tool.execute(Map.of("resume_id", 999), withResume);

        assertEquals(1, result.get("total"));
        assertEquals(82, withResume.jobs().get(0).matchScore());
    }

    @Test
    void generalListIsNotPresentedAsMatches() {
        HomeJobResponse card = new HomeJobResponse(EmployerPostResponse.builder().id(8L).build(), true, null,
                List.of());
        when(homeService.getFeaturedJobs(10, 3L, new AiRankOptions("gemini-3.5-flash-lite", 10, 600))).thenReturn(new HomeFeaturedJobsResponse(false, null, null, List.of(card)));

        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) tool.execute(Map.of(), withResume);

        assertEquals(0, result.get("total"));
        assertFalse(withResume.hasJobs());
    }
}
