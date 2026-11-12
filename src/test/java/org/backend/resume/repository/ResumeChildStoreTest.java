package org.backend.resume.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.common.exception.BadRequestException;
import org.backend.resume.dto.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ResumeChildStoreTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ObjectMapper mapper = new ObjectMapper();
    private final ResumeChildStore store = new ResumeChildStore(jdbc, mapper);
    private final AtomicLong ids = new AtomicLong(100);

    @BeforeEach
    void sequence() {
        when(jdbc.queryForObject(contains("nextval"), eq(Long.class))).thenAnswer(call -> ids.incrementAndGet());
    }

    @Test
    void savesAndReadsAllSectionsWithFreshIdsAndOriginalOrder() throws Exception {
        ResumeChildrenDto input = new ResumeChildrenDto(
                List.of(new ResumeLinkDto(1L, "Second", "https://example.com/second"),
                        new ResumeLinkDto(2L, "First", "https://example.com/first")),
                List.of(new ResumeExperienceDto(3L, "A", "Developer", "2025-12", "2025", false, "<p>Work</p>")),
                List.of(new ResumeEducationDto(4L, "University", null, null, null, null, null, null, false, null)),
                List.of(new ResumeSkillDto(5L, "Java")),
                List.of(new ResumeProjectDto(6L, "Project", null, null, null, null, false, null)),
                List.of(new ResumeCertificateDto(7L, "Certificate", null, null, null, null)),
                List.of(new ResumeLanguageDto(8L, "English", null, null, null)),
                List.of(new ResumeSectionGroupDto("ACTIVITY", List.of(
                        new ResumeSectionItemDto(9L, "Volunteer", null, null, null, null, null)))));

        store.saveAll(42L, input);

        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(jdbc).update(eq("UPDATE resumes SET content_json = ?::jsonb WHERE id = ?"), json.capture(), eq(42L));
        when(jdbc.queryForObject(eq("SELECT content_json::text FROM resumes WHERE id = ?"),
                eq(String.class), eq(42L))).thenReturn(json.getValue());
        ResumeChildrenDto loaded = store.loadAll(42L);

        assertEquals(List.of("Second", "First"), loaded.getLinks().stream().map(ResumeLinkDto::getLabel).toList());
        assertEquals(List.of(101L, 102L), loaded.getLinks().stream().map(ResumeLinkDto::getId).toList());
        assertEquals("2025", loaded.getExperiences().getFirst().getEndDate());
        assertEquals("<p>Work</p>", loaded.getExperiences().getFirst().getDescription());
        assertEquals(1, loaded.getEducations().size());
        assertEquals(1, loaded.getSkills().size());
        assertEquals(1, loaded.getProjects().size());
        assertEquals(1, loaded.getCertificates().size());
        assertEquals(1, loaded.getLanguages().size());
        assertEquals("ACTIVITY", loaded.getSectionItems().getFirst().getSectionCode());
        assertEquals(109L, loaded.getSectionItems().getFirst().getItems().getFirst().getId());
        assertTrue(mapper.readTree(json.getValue()).has("sectionItems"));
    }

    @Test
    void rejectsInvalidDataBeforeWritingJson() {
        assertThrows(BadRequestException.class, () -> store.saveAll(1L, children(null,
                List.of(new ResumeExperienceDto(null, "A", "Engineer", "2025-12", "2024", false, null)),
                null, null)));
        assertThrows(BadRequestException.class, () -> store.saveAll(1L, children(
                List.of(new ResumeLinkDto(null, "Portfolio", "https://")), null, null, null)));
        assertThrows(BadRequestException.class, () -> store.saveAll(1L, children(null, null,
                List.of(new ResumeEducationDto(null, "University", null, null,
                        BigDecimal.valueOf(3.5), BigDecimal.valueOf(5), null, null, false, null)), null)));
        verifyNoInteractions(jdbc);
    }

    @Test
    void omitsEmptyCustomGroupsAsTheOldTablesDid() throws Exception {
        store.saveAll(1L, children(null, null, null,
                List.of(new ResumeSectionGroupDto("ACTIVITY", List.of()))));
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(jdbc).update(anyString(), json.capture(), eq(1L));
        assertEquals(0, mapper.readTree(json.getValue()).path("sectionItems").size());
    }

    private ResumeChildrenDto children(List<ResumeLinkDto> links, List<ResumeExperienceDto> experiences,
                                       List<ResumeEducationDto> educations, List<ResumeSectionGroupDto> sections) {
        return new ResumeChildrenDto(links, experiences, educations, null, null, null, null, sections);
    }
}
