package org.backend.agent.tool;

import org.backend.agent.dto.AgentAction;
import org.backend.agent.dto.AgentResumeSummary;
import org.backend.home.dto.response.HomeJobResponse;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Trạng thái của một lượt chat: CV người dùng đính kèm (do FE gửi, model không chọn được) và
 * các công việc tool đã tìm, theo thứ tự tìm thấy, để trả cho FE hiển thị thẻ.
 */
public class AgentContext {

    /** Số việc tối đa gợi ý trong một lượt, cộng dồn qua mọi lần gọi tool. */
    public static final int MAX_JOBS = 10;

    private final AgentResumeSummary resume;
    private final Long templateRevisionId;
    private final Map<Long, HomeJobResponse> jobs = new LinkedHashMap<>();
    private AgentAction action;
    private String resumeStatus;
    /** Model đã gọi ít nhất một hàm trong lượt này; không gọi thì không có "kết quả tìm việc" nào để nói. */
    private boolean toolsCalled;

    public AgentContext(AgentResumeSummary resume) {
        this(resume, null);
    }

    public AgentContext(AgentResumeSummary resume, Long templateRevisionId) {
        this.resume = resume;
        this.templateRevisionId = templateRevisionId;
    }

    public boolean toolsCalled() {
        return toolsCalled;
    }

    public void markToolsCalled() {
        this.toolsCalled = true;
    }

    public AgentResumeSummary resume() {
        return resume;
    }

    public Long templateRevisionId() {
        return templateRevisionId;
    }

    /** Người dùng vừa chọn template: lượt này chỉ được tạo CV. */
    public boolean creatingResume() {
        return templateRevisionId != null;
    }

    public AgentAction action() {
        return action;
    }

    public void action(AgentAction action) {
        this.action = action;
    }

    /** Kết quả xử lý yêu cầu tạo CV, để bước trả lời nói đúng việc đã xảy ra; null nếu không liên quan. */
    public String resumeStatus() {
        return resumeStatus;
    }

    public void resumeStatus(String resumeStatus) {
        this.resumeStatus = resumeStatus;
    }

    public void addJobs(List<HomeJobResponse> found) {
        for (HomeJobResponse job : found) {
            if (jobs.size() >= MAX_JOBS) {
                return;
            }
            jobs.putIfAbsent(job.job().getId(), job);
        }
    }

    public List<HomeJobResponse> jobs() {
        return List.copyOf(jobs.values());
    }

    public boolean hasJobs() {
        return !jobs.isEmpty();
    }
}
