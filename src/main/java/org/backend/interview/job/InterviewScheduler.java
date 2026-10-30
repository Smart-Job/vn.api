package org.backend.interview.job;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.interview.config.InterviewProperties;
import org.backend.interview.enums.InterviewStatus;
import org.backend.interview.event.InterviewEmailListener;
import org.backend.interview.event.InterviewNotificationListener;
import org.backend.interview.repository.InterviewRepository;
import org.backend.interview.service.InterviewCallService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.List;

/**
 * Nhắc lịch trước giờ phỏng vấn (mục 5.10) và đóng phòng VideoSDK quá giờ (mục 5.11). Chạy một instance.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InterviewScheduler {
    private final InterviewRepository interviewRepository;
    private final InterviewEmailListener emailListener;
    private final InterviewNotificationListener notificationListener;
    private final InterviewCallService callService;
    private final InterviewProperties properties;
    private final PlatformTransactionManager transactionManager;

    @Scheduled(fixedDelayString = "${app.interview.scheduler-interval:5m}",
            initialDelayString = "${app.interview.scheduler-interval:5m}")
    public void run() {
        try {
            sendReminders();
        } catch (RuntimeException exception) {
            log.error("Interview reminder job failed", exception);
        }
        try {
            callService.closeExpiredRooms();
        } catch (RuntimeException exception) {
            log.error("Interview room closing job failed", exception);
        }
    }

    /** IR-90 … IR-94: giành quyền gửi bằng UPDATE có điều kiện để không gửi trùng khi job chạy chồng. */
    void sendReminders() {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        Instant now = Instant.now();
        List<Long> due = interviewRepository.findReminderDue(
                EnumSet.of(InterviewStatus.SCHEDULED, InterviewStatus.CONFIRMED),
                now, now.plus(properties.getReminderMinutesBefore(), ChronoUnit.MINUTES));
        for (Long id : due) {
            Integer claimed = transaction.execute(status -> interviewRepository.claimReminder(id, Instant.now()));
            if (claimed != null && claimed == 1) {
                emailListener.sendReminder(id);
                notificationListener.sendReminder(id);
            }
        }
    }
}
