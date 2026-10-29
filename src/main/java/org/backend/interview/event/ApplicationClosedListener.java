package org.backend.interview.event;

import lombok.RequiredArgsConstructor;
import org.backend.application.entity.Application;
import org.backend.application.enums.ApplicationActorType;
import org.backend.application.event.ApplicationEvent;
import org.backend.application.repository.ApplicationRepository;
import org.backend.interview.entity.Interview;
import org.backend.interview.enums.InterviewAction;
import org.backend.interview.enums.InterviewStatus;
import org.backend.interview.repository.InterviewRepository;
import org.backend.interview.service.impl.InterviewSupport;
import org.backend.payment.service.CallMinuteBillingService;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * IR-60: đơn chuyển REJECTED / WITHDRAWN / HIRED thì hủy buổi đang mở trong cùng transaction.
 * Không gửi email hủy riêng (IR-61); phòng VideoSDK được đóng sau commit.
 */
@Component
@RequiredArgsConstructor
public class ApplicationClosedListener {
    public static final String APPLICATION_CLOSED = "APPLICATION_CLOSED";

    private final ApplicationRepository applicationRepository;
    private final InterviewRepository interviewRepository;
    private final InterviewSupport support;
    private final CallMinuteBillingService callMinuteBillingService;

    @EventListener
    public void handle(ApplicationEvent event) {
        Application application = applicationRepository.findById(event.applicationId()).orElse(null);
        if (application == null || !application.getStatus().isTerminal()) return;
        for (Interview interview : interviewRepository.findByApplication_IdAndStatusIn(application.getId(),
                InterviewStatus.OPEN)) {
            support.closePending(interview);
            interview.setStatus(InterviewStatus.CANCELLED);
            interview.setCancelledBy(ApplicationActorType.SYSTEM);
            interview.setCancelReason(APPLICATION_CLOSED);
            List<String> rooms = InterviewSupport.openRoom(interview);
            interviewRepository.saveAndFlush(interview);
            callMinuteBillingService.markEnded(interview.getId());
            support.publish(interview, InterviewAction.ENDED, rooms);
        }
    }
}
