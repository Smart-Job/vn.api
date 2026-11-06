package org.backend.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.resume.dto.ResumeExperienceDto;
import org.backend.resume.dto.ResumeLinkDto;
import org.backend.resume.dto.ResumeProfileDto;
import org.backend.resume.dto.ResumeSectionGroupDto;
import org.backend.resume.dto.ResumeSectionItemDto;
import org.backend.resume.dto.ResumeSkillDto;
import org.backend.resume.dto.ResumeSnapshot;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApplicationAiCvDocumentTest {
    @Test
    void referencesEachCvEntryButExcludesContactAndUrls() {
        ResumeExperienceDto experience = new ResumeExperienceDto();
        experience.setId(21L);
        experience.setPosition("Backend Developer");
        experience.setCompanyName("Company A");
        experience.setDescription("<p>Built Java APIs</p>");
        ResumeSectionItemDto custom = new ResumeSectionItemDto();
        custom.setTitle("Open source contribution");
        custom.setUrl("https://private.example.com");
        ResumeSnapshot snapshot = ResumeSnapshot.builder()
                .profile(new ResumeProfileDto("Private Name", "Java engineer", null,
                        "private@example.com", "0900000000", "2000-01-01", "Female", "Hà Nội",
                        "Private street", null))
                .skills(List.of(new ResumeSkillDto(11L, "Java")))
                .experiences(List.of(experience))
                .links(List.of(new ResumeLinkDto(31L, "Portfolio", "https://private.example.com")))
                .sectionItems(List.of(new ResumeSectionGroupDto("ACTIVITIES", List.of(custom))))
                .build();

        var document = ApplicationAiCvDocument.from(snapshot, new ObjectMapper());
        assertEquals(List.of("profile:headline", "skills:0", "experiences:0", "links:0", "sectionItems:0:0"),
                document.refs().stream().map(ApplicationAiCvDocument.ItemRef::key).toList());
        String sent = document.candidate().toString();
        assertTrue(sent.contains("Built Java APIs"));
        assertFalse(sent.contains("Private Name"));
        assertFalse(sent.contains("private@example.com"));
        assertFalse(sent.contains("0900000000"));
        assertFalse(sent.contains("private.example.com"));
    }
}
