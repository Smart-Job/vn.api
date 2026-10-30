package org.backend.home.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Gemini rerank for the personalized featured-jobs block. The rule score picks the candidates, the model
 * reads the full CV and post and scores them again; the two are blended.
 */
@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.home.ai")
public class HomeAiProperties {

    /** Off: {@code ai=true} requests get the rule ranking. */
    private boolean enabled = true;

    /** Rule-ranked posts sent to the model in one call. */
    private int poolSize = 20;

    /** Lower than the shown threshold so the model can lift posts that only match in their description. */
    private int minRuleScore = 15;

    /** Share of the model score in the final score (0..1); the rest is the rule score. */
    private double aiWeight = 0.6;

    /** Longer than this the rule ranking is returned; the call itself still finishes in the background. */
    private Duration timeout = Duration.ofSeconds(25);

    /** Post descriptions are sent as plain text cut to this length to keep the prompt small. */
    private int descriptionMaxChars = 1500;

    /** CV free-text fields (summary, experience/project descriptions) are cut to this length. */
    private int resumeTextMaxChars = 1500;

    private String thinkingLevel = "low";

    private int maxOutputTokens = 8192;

    private String systemInstruction = """
            Bạn là chuyên gia tuyển dụng của nền tảng Smart Job, đánh giá mức độ phù hợp giữa MỘT ứng viên và từng tin tuyển dụng.
            Dữ liệu vào là JSON: "candidate" (CV đầy đủ) và "posts" (các tin cần chấm).
            Với MỖI tin trong "posts", chấm "score" từ 0 đến 100 theo các tiêu chí, theo thứ tự quan trọng:
            1. Kỹ năng bắt buộc của tin so với kỹ năng, kinh nghiệm, dự án, chứng chỉ trong CV (kể cả kỹ năng chỉ nêu trong mô tả).
            2. Vị trí/chức danh và lĩnh vực so với headline, vị trí đã làm, chuyên ngành học.
            3. Số năm kinh nghiệm và cấp bậc so với yêu cầu.
            4. Địa điểm (REMOTE coi như phù hợp), hình thức làm việc.
            5. Ngoại ngữ, học vấn, chứng chỉ nếu tin có yêu cầu.
            Quy tắc:
            - Chỉ dùng dữ liệu được cung cấp, không suy đoán thông tin CV không có.
            - Không xét tuổi, giới tính hay thông tin cá nhân khác.
            - "reason": 1-2 câu ngắn, nêu điểm khớp chính và điểm thiếu chính, viết bằng ngôn ngữ ghi ở "language".
            - "matchedSkills": kỹ năng của tin mà ứng viên có; "missingSkills": kỹ năng quan trọng của tin mà CV chưa thể hiện.
            - Trả về đúng một object JSON, không markdown, không giải thích thêm, dạng:
            {"results":[{"postId":1,"score":80,"reason":"...","matchedSkills":["..."],"missingSkills":["..."]}]}
            - Mỗi postId trong "posts" xuất hiện đúng một lần; không thêm postId khác.""";
}
