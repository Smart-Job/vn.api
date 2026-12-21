package org.backend.agent.tool.impl;

import lombok.RequiredArgsConstructor;
import org.backend.agent.config.AgentProperties;
import org.backend.agent.dto.AgentJobSummary;
import org.backend.agent.llm.dto.GenerateContentRequest.FunctionDeclaration;
import org.backend.agent.tool.AgentContext;
import org.backend.agent.tool.AgentTool;
import org.backend.home.dto.response.HomeFeaturedJobsResponse;
import org.backend.home.service.AiRankOptions;
import org.backend.home.service.HomeService;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Việc phù hợp nhất với CV đính kèm, chấm điểm giống khối "việc làm nổi bật" ở trang chủ nhưng AI chấm bằng
 * model riêng, ít tin hơn và mô tả ngắn hơn ({@code app.agent.match-*}) cho nhanh; trang chủ và các luồng chấm khác không đổi.
 * Không có tham số resume_id: CV lấy từ request của FE, model không chọn được CV của người khác.
 */
@Component
@RequiredArgsConstructor
public class MatchJobsForResumeTool implements AgentTool {

    public static final String NAME = "match_jobs_for_resume";
    private static final int RESULT_LIMIT = AgentContext.MAX_JOBS;

    private static final FunctionDeclaration DECLARATION = new FunctionDeclaration(NAME,
            "Find open jobs matching the CV the user attached (skills, position, location, experience), "
                    + "with eligible featured jobs first and best fit within each group. Use when the user wants "
                    + "jobs matching their CV without stating other criteria.",
            null);

    private final HomeService homeService;
    private final AgentProperties agentProperties;

    @Override
    public FunctionDeclaration declaration() {
        return DECLARATION;
    }

    @Override
    public boolean isAvailable(AgentContext context) {
        return context.resume() != null && !context.creatingResume();
    }

    @Override
    public Object execute(Map<String, Object> args, AgentContext context) {
        HomeFeaturedJobsResponse result = homeService.getFeaturedJobs(RESULT_LIMIT, context.resume().id(),
                new AiRankOptions(agentProperties.getMatchModel(), agentProperties.getMatchPoolSize(),
                        agentProperties.getMatchDescriptionMaxChars()));
        // Không personalized nghĩa là không việc nào đủ điểm; danh sách chung không phải "phù hợp với CV".
        if (!result.personalized()) {
            return Map.of("total", 0, "jobs", List.of(),
                    "note", "No open job fits this CV well enough. Try " + SearchJobsTool.NAME
                            + " with some of the CV's skills or positions.");
        }
        context.addJobs(result.jobs());
        return Map.of("total", result.jobs().size(), "jobs", result.jobs().stream().map(AgentJobSummary::from).toList());
    }
}
