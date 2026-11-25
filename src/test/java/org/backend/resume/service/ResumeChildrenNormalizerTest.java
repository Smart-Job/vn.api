package org.backend.resume.service;

import org.backend.common.exception.BadRequestException;
import org.backend.resume.dto.*;
import org.backend.resume.dto.request.UpdateResumeRequest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ResumeChildrenNormalizerTest {

    @Test
    void copiesAndNormalizesWithoutChangingTheInput() {
        ResumeLinkDto link = new ResumeLinkDto(8L, " Portfolio ", " https://example.com ");
        ResumeChildrenDto input = children(List.of(link), null, null,
                List.of(new ResumeSectionGroupDto("ACTIVITY", List.of())));

        ResumeChildrenDto result = ResumeChildrenNormalizer.normalize(input);

        assertEquals("Portfolio", result.getLinks().getFirst().getLabel());
        assertEquals("https://example.com", result.getLinks().getFirst().getUrl());
        assertNull(result.getLinks().getFirst().getId());
        assertEquals(" Portfolio ", link.getLabel());
        assertEquals(8L, link.getId());
        assertTrue(result.getSectionItems().isEmpty());
        assertTrue(result.getExperiences().isEmpty());
    }

    @Test
    void rejectsInvalidFieldsBeforePersistence() {
        assertThrows(BadRequestException.class, () -> ResumeChildrenNormalizer.normalize(children(null,
                List.of(new ResumeExperienceDto(null, "A", "Engineer", "2025-12", "2024", false, null)),
                null, null)));
        assertThrows(BadRequestException.class, () -> ResumeChildrenNormalizer.normalize(children(
                List.of(new ResumeLinkDto(null, "Portfolio", "https://")), null, null, null)));
        assertThrows(BadRequestException.class, () -> ResumeChildrenNormalizer.normalize(children(null, null,
                List.of(new ResumeEducationDto(null, "University", null, null,
                        BigDecimal.valueOf(3.5), BigDecimal.valueOf(5), null, null, false, null)), null)));
    }

    @Test
    void editorRulesCheckPositionAndGenericSectionCodes() {
        UpdateResumeRequest request = new UpdateResumeRequest();
        request.setExperiences(List.of(new ResumeExperienceDto(null, "Company", " ", null, null, false, null)));
        assertThrows(BadRequestException.class, () -> ResumeChildrenNormalizer.normalize(request));

        request.setExperiences(List.of());
        request.setSectionItems(List.of(new ResumeSectionGroupDto("UNKNOWN", List.of())));
        assertThrows(BadRequestException.class, () -> ResumeChildrenNormalizer.normalize(request));
    }

    private ResumeChildrenDto children(List<ResumeLinkDto> links, List<ResumeExperienceDto> experiences,
                                       List<ResumeEducationDto> educations, List<ResumeSectionGroupDto> sections) {
        return new ResumeChildrenDto(links, experiences, educations, null, null, null, null, sections);
    }
}
