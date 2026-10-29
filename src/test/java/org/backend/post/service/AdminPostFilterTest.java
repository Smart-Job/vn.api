package org.backend.post.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.post.dto.request.admin.AdminPostFilterRequest;
import org.backend.post.enums.PostStatus;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AdminPostFilterTest {
    private final ObjectMapper json=new ObjectMapper();
    @Test void currentSearchFiltersRecruitmentStateAndPublicationHold() throws Exception {
        var f=json.readValue("{\"status\":\"ACTIVE\",\"publicationHeld\":true,\"keyword\":\"Java\",\"page\":0,\"size\":20}",AdminPostFilterRequest.class);
        assertEquals(PostStatus.ACTIVE,f.getStatus());assertTrue(f.getPublicationHeld());assertEquals("Java",f.getKeyword());
    }
    @Test void deployedFrontendModerationFilterRemainsSupported() throws Exception {
        var filter=json.readValue("{\"moderationStatus\":\"PENDING\"}",AdminPostFilterRequest.class);
        assertEquals(org.backend.post.enums.PostModerationStatus.PENDING,filter.getModerationStatus());
    }
}
