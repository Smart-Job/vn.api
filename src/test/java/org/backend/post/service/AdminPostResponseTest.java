package org.backend.post.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.post.dto.response.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AdminPostResponseTest {
    @Test void adminAddsFlatTypedFieldsWithoutChangingEmployerPayload() throws Exception {
        var mapper = new ObjectMapper().findAndRegisterModules();
        var extra = mapper.readValue("""
                {"startTime":"2026-10-24T01:00:00Z","endTime":"2026-10-24T09:00:00Z",
                 "workingHourPerDay":8,"workingDayCodes":["MON"],"workingShiftCodes":["DAY"],
                 "languageCodes":["EN"],"industryCode":"IT","requiredDocumentCodes":["CV"],
                 "workConditionCodes":["OFFICE"],"workEquipmentCodes":["LAPTOP"],"featureJob":true,
                 "featureDuration":7,"featureStartTime":"2026-10-24T00:00:00Z","urgentHiring":true,
                 "autoApproveApplication":false,"payrollCycle":"MONTHLY"}
                """, AdminPostAdditionalFields.class);
        var base = EmployerPostResponse.builder().id(8L).title("Existing title").build();
        var review = new AdminPostReviewFields(3,4,null,null,org.backend.post.enums.PostModerationStatus.PENDING,null,null,null,false);
        var json = mapper.valueToTree(new AdminPostResponse(base, extra, review, false));
        assertEquals(8, json.get("id").longValue()); assertEquals("Existing title", json.get("title").asText());
        assertEquals("MON", json.get("workingDayCodes").get(0).asText());
        assertEquals("MONTHLY", json.get("payrollCycle").asText());
        assertFalse(json.get("additionalContentCurrent").asBoolean());
        assertFalse(json.has("post"));assertFalse(json.has("additionalFields"));
        assertFalse(mapper.valueToTree(base).has("payrollCycle"), "Employer/public payload must remain unchanged");
        assertFalse(mapper.valueToTree(base).has("version"), "Review concurrency belongs to Admin only");
    }
}
