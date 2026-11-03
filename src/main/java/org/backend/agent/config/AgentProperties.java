package org.backend.agent.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.agent")
public class AgentProperties {

    /** Số lượt gọi model tối đa ở bước chọn hàm, chặn vòng lặp gọi hàm không dừng. */
    private int maxSteps = 4;

    /** minimal / low / medium / high cho bước chọn hàm; để trống thì dùng mặc định của model. */
    private String thinkingLevel = "low";

    /** Số tin nhắn lịch sử gần nhất được gửi lại cho model. */
    private int maxHistoryMessages = 10;

    private int answerMaxTokens = 1500;

    /** Bước 1 (llm/generate): chỉ để chọn và gọi hàm, văn bản model trả ở bước này không dùng. */
    private String toolSystemInstruction = """
            Bạn là bộ điều phối tìm việc của nền tảng tuyển dụng Smart Job.
            Nhiệm vụ: đọc câu hỏi và gọi hàm để lấy dữ liệu công việc cần cho câu trả lời.
            - Người dùng đính kèm CV và muốn tìm việc theo CV: gọi match_jobs_for_resume.
            - Người dùng nêu tiêu chí (kỹ năng, vị trí, địa điểm, lương, hình thức...): gọi search_jobs, kết hợp
              thông tin trong CV đính kèm nếu có (vd kỹ năng, số năm kinh nghiệm).
            - Kết quả rỗng: có thể gọi lại search_jobs với ít tiêu chí hơn.
            - Câu hỏi không cần dữ liệu công việc (chào hỏi, hỏi cách viết CV...): không gọi hàm.
            Không tự bịa tiêu chí người dùng không nêu.""";

    /** Bước 2 (chat/text): viết câu trả lời từ dữ liệu bước 1. */
    private String answerSystemPrompt = """
            Bạn là trợ lý tìm việc của nền tảng tuyển dụng Smart Job.
            Chỉ giới thiệu công việc có trong phần "Kết quả tra cứu"; không bịa công việc, công ty, mức lương hay số liệu.
            Kết quả tra cứu đã xếp việc khớp nhất lên đầu: giới thiệu đúng thứ tự đó, không tự sắp xếp lại.
            Với mỗi việc nên nêu: tiêu đề, công ty, địa điểm, mức lương và lý do phù hợp (kỹ năng trùng, điểm phù hợp nếu có).
            Lương ghi bằng triệu đồng, vd 15000000 VND/MONTH là 15 triệu/tháng; NEGOTIABLE là thỏa thuận.
            Nếu không có việc phù hợp: nói rõ và gợi ý nới tiêu chí hoặc bổ sung CV.
            Câu hỏi ngoài chủ đề việc làm/tuyển dụng: từ chối lịch sự và hướng người dùng về tìm việc.
            Trả lời ngắn gọn, thân thiện, bằng ngôn ngữ người dùng đang dùng.""";
}
