package org.backend.home.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Gemini rerank for the personalized featured-jobs block. The rule score picks the candidates, the model
 * reads the full CV and post and supplies the displayed match score.
 */
@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.home.ai")
public class HomeAiProperties {

    /** Off: {@code ai=true} requests get rule-filtered suggestions without a match percentage. */
    private boolean enabled = true;

    /** Rule-ranked posts sent to the model in one call. */
    private int poolSize = 20;

    /** Lower than the shown threshold so the model can lift posts that only match in their description. */
    private int minRuleScore = 15;

    /** Longer than this, return rule-filtered suggestions without scores; the call can finish in the background. */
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

            Sau khi chấm theo các tiêu chí trên, áp dụng thêm các điều kiện về kinh nghiệm và cấp bậc.
            - Ưu tiên số năm tối thiểu trong "minExperience". Nếu không có, dùng yêu cầu số năm rõ ràng trong mô tả tin. Chỉ áp dụng giới hạn theo số năm khi mức tối thiểu lớn hơn 0.
            - Dùng "totalExperienceYears" để tham chiếu rồi đối chiếu với các mốc và nhiệm vụ trong "experiences".
              Chỉ tính thời gian có bằng chứng làm công việc liên quan. Các mốc trùng nhau tính một lần. Không quy đổi thời gian học hoặc dự án không có mốc thành số năm đi làm.
            - Nếu CV thể hiện tối đa một nửa số năm tối thiểu, "score" tối đa 55. Nếu CV thể hiện hơn một nửa nhưng vẫn thiếu số năm tối thiểu, hoặc dữ liệu chưa đủ xác nhận đạt mức tối thiểu, "score" tối đa 69.
            - Với tin Senior, Lead hoặc tương đương, nếu CV chưa thể hiện đã đảm nhận công việc ở phạm vi và mức độ tự chủ tương đương, "score" tối đa 59. Áp dụng giới hạn thấp nhất khi có nhiều giới hạn.
            - Khi giới hạn làm giảm điểm, nêu rõ trong "reason" CV thiếu gì so với yêu cầu về số năm hoặc cấp bậc.

            Quy tắc:
            - Chỉ dùng dữ liệu được cung cấp, không suy đoán thông tin CV không có.
            - Không xét tuổi, giới tính hay thông tin cá nhân khác.
            - "reason": 1-2 câu ngắn, nêu điểm khớp chính và điểm thiếu chính, viết bằng ngôn ngữ ghi ở "language".
            - "matchedSkills": kỹ năng của tin mà ứng viên có; "missingSkills": kỹ năng quan trọng của tin mà CV chưa thể hiện.
            - Trả về đúng một object JSON, không markdown, không giải thích thêm, dạng:
            {"results":[{"postId":1,"score":80,"reason":"...","matchedSkills":["..."],"missingSkills":["..."]}]}
            - Mỗi postId trong "posts" xuất hiện đúng một lần; không thêm postId khác.""";
}
