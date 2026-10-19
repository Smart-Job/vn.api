package org.backend.interview.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.interview")
public class InterviewProperties {

    private int minLeadMinutes = 15;

    private int maxScheduleDays = 60;

    private int joinEarlyMinutes = 10;

    private int joinLateMinutes = 30;

    private int maxRescheduleRequests = 2;

    private int reminderMinutesBefore = 60;

    private Duration schedulerInterval = Duration.ofMinutes(5);

    private String candidateUrl = "https://web.phhjob.click/interviews";

    private String employerUrl = "https://web.phhjob.click/employer/interviews";

    /** Mở nút "Vào phòng" trước giờ phỏng vấn {@code joinEarlyMinutes} phút. */
    public Instant joinOpensAt(Instant scheduledAt) {
        return scheduledAt.minus(joinEarlyMinutes, ChronoUnit.MINUTES);
    }

    /** Đóng khung vào phòng sau giờ kết thúc dự kiến {@code joinLateMinutes} phút; cũng là hạn của token vào phòng. */
    public Instant joinClosesAt(Instant endsAt) {
        return endsAt.plus(joinLateMinutes, ChronoUnit.MINUTES);
    }
}
