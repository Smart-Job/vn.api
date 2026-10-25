package org.backend.post.dto.response;

import java.time.Instant;
import java.util.List;

/** Additional fields for Admin; absent legacy columns remain null. No mutation fields are added. */
public record AdminPostAdditionalFields(
        Instant startTime,
        Instant endTime,
        Integer workingHourPerDay,
        List<String> workingDayCodes,
        List<String> workingShiftCodes,
        List<String> languageCodes,
        String industryCode,
        List<String> requiredDocumentCodes,
        List<String> workConditionCodes,
        List<String> workEquipmentCodes,
        Boolean featureJob,
        Integer featureDuration,
        Instant featureStartTime,
        Boolean urgentHiring,
        Boolean autoApproveApplication,
        String payrollCycle) {}
