package org.backend.interview.service;

import org.backend.application.enums.ApplicationActorType;
import org.backend.interview.dto.response.JoinInterviewResponse;

import java.util.Collection;

/**
 * Phần gọi VideoSDK của phỏng vấn online. Không chạy trong transaction nghiệp vụ để không giữ khóa DB khi gọi ra ngoài.
 */
public interface InterviewCallService {

    /** Cấp token vào phòng cho NTD hoặc ứng viên của buổi; tạo phòng ở lần join đầu tiên (IR-40 … IR-47). */
    JoinInterviewResponse join(Long interviewId, ApplicationActorType side);

    /** Kết thúc phiên + vô hiệu phòng, đánh dấu {@code room_closed_at}. Lỗi chỉ log, lần sau thử lại. */
    void closeRooms(Collection<String> roomIds);

    /** Đối soát số liệu gọi bằng {@code GET /v2/sessions} cho mọi phòng của buổi (mục 7.4). */
    void syncCallStats(Long interviewId);

    /** IR-95: đóng phòng của buổi đã quá giờ đóng khung vào phòng. */
    void closeExpiredRooms();
}
