package org.backend.resume.repository;

import org.backend.common.exception.BadRequestException;
import org.backend.resume.dto.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class ResumeChildStoreTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ResumeChildStore store = new ResumeChildStore(jdbc);

    @Test
    void acceptsEndYearContainingStartMonth() {
        store.saveAll(1L, children(null, List.of(new ResumeExperienceDto(
                null, "A", "Engineer", "2025-12", "2025", false, null)), null, null));
        verify(jdbc).update(anyString(), any(Object[].class));
    }

    @Test
    void rejectsEndBeforeStart() {
        assertThrows(BadRequestException.class, () -> store.saveAll(1L, children(null,
                List.of(new ResumeExperienceDto(null, "A", "Engineer", "2025-12", "2024", false, null)),
                null, null)));
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsMalformedUrl() {
        assertThrows(BadRequestException.class, () -> store.saveAll(1L, children(
                List.of(new ResumeLinkDto(null, "Portfolio", "https://")), null, null, null)));
        verifyNoInteractions(jdbc);
    }

    @Test
    void insertsRowsInRequestArrayOrderWithoutOrderColumn() {
        store.saveAll(1L, children(List.of(
                new ResumeLinkDto(null, "Second", "https://example.com/second"),
                new ResumeLinkDto(null, "First", "https://example.com/first")), null, null, null));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> values = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc, times(2)).update(sql.capture(), values.capture());
        assertTrue(sql.getAllValues().stream().noneMatch(query -> query.contains("display_order")));
        assertEquals("Second", values.getAllValues().get(0)[1]);
        assertEquals("First", values.getAllValues().get(1)[1]);
    }

    @Test
    void allChildInsertsHaveMatchingSqlParametersAfterRemovingOrderColumn() {
        ResumeChildrenDto data = new ResumeChildrenDto(
                List.of(new ResumeLinkDto(null, "GitHub", "https://github.com/example")),
                List.of(new ResumeExperienceDto(null, "A", "Developer", null, null, false, null)),
                List.of(new ResumeEducationDto(null, "University", null, null, null, null, null, null, false, null)),
                List.of(new ResumeSkillDto(null, "Java")),
                List.of(new ResumeProjectDto(null, "Project", null, null, null, null, false, null)),
                List.of(new ResumeCertificateDto(null, "Certificate", null, null, null, null)),
                List.of(new ResumeLanguageDto(null, "English", null, null, null)),
                List.of(new ResumeSectionGroupDto("ACTIVITY", List.of(
                        new ResumeSectionItemDto(null, "Volunteer", null, null, null, null, null)))));

        store.saveAll(1L, data);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> values = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc, times(8)).update(sql.capture(), values.capture());
        for (int i = 0; i < sql.getAllValues().size(); i++) {
            assertEquals(sql.getAllValues().get(i).chars().filter(character -> character == '?').count(),
                    values.getAllValues().get(i).length, sql.getAllValues().get(i));
        }
    }

    @Test
    void rejectsGpaWithoutValidScale() {
        assertThrows(BadRequestException.class, () -> store.saveAll(1L, children(null, null,
                List.of(new ResumeEducationDto(null, "University", null, null,
                        BigDecimal.valueOf(3.5), BigDecimal.valueOf(5), null, null, false, null)), null)));
        verifyNoInteractions(jdbc);
    }

    @Test
    void storesRichTextExactlyAsReceived() {
        String description = "  <p onclick=\"x()\">Nguyên bản</p>\n";
        store.saveAll(1L, children(null, List.of(new ResumeExperienceDto(
                null, "A", "Engineer", null, null, false, description)), null, null));

        ArgumentCaptor<Object[]> values = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).update(anyString(), values.capture());
        assertTrue(Arrays.asList(values.getValue()).contains(description));
    }

    @Test
    void storesEnumSectionCodeWithoutSectionEntity() {
        store.saveAll(1L, children(null, null, null, List.of(new ResumeSectionGroupDto(
                "ACTIVITY", List.of(new ResumeSectionItemDto(
                        null, "Tình nguyện", null, null, null, null, null))))));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> values = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).update(sql.capture(), values.capture());
        assertTrue(sql.getValue().contains("section_code"));
        assertTrue(Arrays.asList(values.getValue()).contains("ACTIVITY"));
    }

    @Test
    void deleteAllClearsEveryChildTableOfTheResume() {
        store.deleteAll(9L);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc, times(8)).update(sql.capture(), eq(9L));
        assertTrue(sql.getAllValues().stream().allMatch(query -> query.endsWith("WHERE resume_id=?")));
        assertTrue(sql.getAllValues().contains("DELETE FROM resume_section_items WHERE resume_id=?"));
    }

    private ResumeChildrenDto children(List<ResumeLinkDto> links,
                                       List<ResumeExperienceDto> experiences,
                                       List<ResumeEducationDto> educations,
                                       List<ResumeSectionGroupDto> sectionItems) {
        return new ResumeChildrenDto(links, experiences, educations, null, null, null, null, sectionItems);
    }
}
