package org.backend.user.admin;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.user.admin.dto.response.AdminUserOverviewResponse;
import org.backend.company.dto.response.admin.AdminCompanyOverviewSummary;
import org.backend.company.dto.response.admin.AdminCompanyVerificationDossierResponse;
import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class AdminCompactResponseTest {
    private final ObjectMapper mapper=new ObjectMapper().findAndRegisterModules();

    @Test void accountOverviewHasNoDuplicatedProfileOrRecruitmentDetails(){
        var json=mapper.valueToTree(AdminUserOverviewResponse.builder().userId(7L).relatedResources(Map.of()).build());
        assertEquals(7L,json.get("userId").asLong());
        for(var field:new String[]{"user","resumeCount","submittedApplicationCount","receivedApplicationCount",
                "submittedApplicationsByStatus","receivedApplicationsByStatus"})assertFalse(json.has(field),field);
    }
    @Test void companyOverviewReturnsStatisticsWithoutTheSharedCompanyProfile(){
        var json=mapper.valueToTree(new AdminCompanyOverviewSummary(3L,2L,Map.of(),java.time.Instant.now()));
        assertEquals(3L,json.get("companyId").asLong());
        assertEquals(2L,json.get("postCount").asLong());
        for(var field:new String[]{"company","applicationCount","applicationsByStatus"})assertFalse(json.has(field),field);
    }
    @Test void dossierUsesTheSeparateHistoryEndpoint(){
        assertFalse(mapper.valueToTree(new AdminCompanyVerificationDossierResponse(null,null)).has("histories"));
    }
}
