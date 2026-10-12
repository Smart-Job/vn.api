package org.backend.application.event;

import org.backend.application.enums.ApplicationHistoryAction;

public record ApplicationEvent(Long applicationId, ApplicationHistoryAction action) {
}
