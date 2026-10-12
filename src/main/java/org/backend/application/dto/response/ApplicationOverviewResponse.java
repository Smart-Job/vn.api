package org.backend.application.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.application.enums.ApplicationStatus;

import java.util.Map;

@Getter
@Builder
public class ApplicationOverviewResponse {
    private long total;
    private Map<ApplicationStatus, Long> byStatus;
}
