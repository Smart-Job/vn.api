package org.backend.agent.tool.impl;

import lombok.RequiredArgsConstructor;
import org.backend.agent.dto.AgentJobSummary;
import org.backend.agent.llm.dto.GenerateContentRequest.FunctionDeclaration;
import org.backend.agent.tool.AgentContext;
import org.backend.agent.tool.AgentTool;
import org.backend.home.dto.response.HomeFeaturedJobsResponse;
import org.backend.home.service.HomeService;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Việc phù hợp nhất với CV đính kèm, chấm điểm giống khối "việc làm nổi bật" ở trang chủ.
 * Không có tham số resume_id: CV lấy từ request của FE, model không chọn được CV của người khác.
 */
@Component
@RequiredArgsConstructor
public class MatchJobsForResumeTool implements AgentTool {

    public static final String NAME = "match_jobs_for_resume";
    private static final int RESULT_LIMIT = AgentContext.MAX_JOBS;

    private static final FunctionDeclaration DECLARATION = new FunctionDeclaration(NAME,
            "Tìm các việc phù hợp nhất với CV người dùng đã đính kèm, xếp theo điểm phù hợp (kỹ năng, vị trí, "
                    + "địa điểm, kinh nghiệm). Dùng khi người dùng muốn tìm việc theo CV mà không nêu thêm tiêu chí khác.",
            null);

    private final HomeService homeService;

    @Override
    public FunctionDeclaration declaration() {
        return DECLARATION;
    }

    @Override
    public boolean isAvailable(AgentContext context) {
        return context.resume() != null;
    }

    @Override
    public Object execute(Map<String, Object> args, AgentContext context) {
        HomeFeaturedJobsResponse result = homeService.getFeaturedJobs(RESULT_LIMIT, context.resume().id());
        // Không personalized nghĩa là không việc nào đủ điểm; danh sách chung không phải "phù hợp với CV".
        if (!result.personalized()) {
            return Map.of("total", 0, "jobs", List.of(),
                    "note", "Không có việc đang mở nào đủ phù hợp với CV này. Có thể thử " + SearchJobsTool.NAME
                            + " với một phần kỹ năng/vị trí trong CV.");
        }
        context.addJobs(result.jobs());
        return Map.of("total", result.jobs().size(), "jobs", result.jobs().stream().map(AgentJobSummary::from).toList());
    }
}
