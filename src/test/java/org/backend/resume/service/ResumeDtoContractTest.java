package org.backend.resume.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.resume.dto.request.UpdateResumeRequest;
import org.backend.resume.dto.response.ResumeSectionResponse;
import org.backend.resume.enums.ResumeSectionCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ResumeDtoContractTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void bindsStructuredDataWithoutUntypedMaps() throws Exception {
        String json = """
                {
                  "baseVersionNo": 1,
                  "templateRevisionId": 3,
                  "html": "<div class='cv-page' data-cv-format='1'><section data-section-code='PERSONAL'></section></div>",
                  "profile": { "fullName": "A", "summary": "<p>Nguyên bản</p>" },
                  "skills": [{ "name": "Java" }, { "name": "Spring Boot" }],
                  "experiences": [{ "companyName": "Công ty A", "position": "Developer", "startDate": "2025-05" }],
                  "sectionItems": [{ "sectionCode": "ACTIVITY", "items": [{ "title": "Tình nguyện" }] }]
                }
                """;

        UpdateResumeRequest request = mapper.readValue(json, UpdateResumeRequest.class);

        assertEquals("<p>Nguyên bản</p>", request.getProfile().getSummary());
        assertEquals("2025-05", request.getExperiences().getFirst().getStartDate());
        assertEquals("Spring Boot", request.getSkills().get(1).getName());
        assertEquals("ACTIVITY", request.getSectionItems().getFirst().getSectionCode());
        assertEquals("Tình nguyện", request.getSectionItems().getFirst().getItems().getFirst().getTitle());
    }

    @Test
    void sectionResponseComesFromFixedEnum() {
        ResumeSectionResponse section = ResumeSectionResponse.from(ResumeSectionCode.ACTIVITY);
        assertEquals("ACTIVITY", section.getCode());
        assertEquals("GENERIC", section.getKind());
        assertEquals(20, section.getMaxItems());
    }
}
