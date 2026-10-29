package org.backend.agent.tool;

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

    private final AgentResumeSummary resume;
    private final Map<Long, HomeJobResponse> jobs = new LinkedHashMap<>();

    public AgentContext(AgentResumeSummary resume) {
        this.resume = resume;
    }

    public AgentResumeSummary resume() {
        return resume;
    }

    public void addJobs(List<HomeJobResponse> found) {
        found.forEach(job -> jobs.putIfAbsent(job.job().getId(), job));
    }

    public List<HomeJobResponse> jobs() {
        return List.copyOf(jobs.values());
    }

    public boolean hasJobs() {
        return !jobs.isEmpty();
    }
}
