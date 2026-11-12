package org.backend.resume.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.resume.dto.*;
import org.backend.resume.dto.request.UpdateResumeRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Repository
@RequiredArgsConstructor
public class ResumeChildStore {
    private static final String NEXT_ID = "SELECT nextval('resume_child_item_id_seq')";

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public void saveAll(Long resumeId, UpdateResumeRequest request) {
        saveAll(resumeId, new ResumeChildrenDto(request.getLinks(), request.getExperiences(), request.getEducations(),
                request.getSkills(), request.getProjects(), request.getCertificates(), request.getLanguages(),
                request.getSectionItems()));
    }

    public void saveAll(Long resumeId, ResumeChildrenDto data) {
        ResumeChildrenDto content = normalize(data);
        assignIds(content);
        try {
            jdbc.update("UPDATE resumes SET content_json = ?::jsonb WHERE id = ?",
                    mapper.writeValueAsString(content), resumeId);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot serialize resume content", exception);
        }
    }

    public ResumeChildrenDto loadAll(Long resumeId) {
        String json = jdbc.queryForObject("SELECT content_json::text FROM resumes WHERE id = ?",
                String.class, resumeId);
        if (json == null) return empty();
        try {
            return mapper.readValue(json, ResumeChildrenDto.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot deserialize resume content", exception);
        }
    }

    private ResumeChildrenDto normalize(ResumeChildrenDto data) {
        if (data == null) return empty();
        List<ResumeLinkDto> links = new ArrayList<>();
        for (ResumeLinkDto row : items(data.getLinks())) {
            required(row);
            links.add(new ResumeLinkDto(null, text(row.getLabel(), 100, true), url(row.getUrl(), true)));
        }
        List<ResumeExperienceDto> experiences = new ArrayList<>();
        for (ResumeExperienceDto row : items(data.getExperiences())) {
            required(row);
            PartialDate start = partialDate(row.getStartDate());
            PartialDate end = partialDate(row.getEndDate());
            validateRange(start, end, row.getCurrent());
            experiences.add(new ResumeExperienceDto(null, text(row.getCompanyName(), 150, true),
                    text(row.getPosition(), 150, false), dateText(start), dateText(end),
                    Boolean.TRUE.equals(row.getCurrent()), row.getDescription()));
        }
        List<ResumeEducationDto> educations = new ArrayList<>();
        for (ResumeEducationDto row : items(data.getEducations())) {
            required(row);
            PartialDate start = partialDate(row.getStartDate());
            PartialDate end = partialDate(row.getEndDate());
            validateRange(start, end, row.getCurrent());
            validateGpa(row.getGpa(), row.getGpaScale());
            educations.add(new ResumeEducationDto(null, text(row.getSchoolName(), 200, true),
                    text(row.getMajor(), 150, false), text(row.getDegreeName(), 150, false),
                    row.getGpa(), row.getGpaScale(), dateText(start), dateText(end),
                    Boolean.TRUE.equals(row.getCurrent()), row.getDescription()));
        }
        List<ResumeSkillDto> skills = new ArrayList<>();
        for (ResumeSkillDto row : items(data.getSkills())) {
            required(row);
            skills.add(new ResumeSkillDto(null, text(row.getName(), 100, true)));
        }
        List<ResumeProjectDto> projects = new ArrayList<>();
        for (ResumeProjectDto row : items(data.getProjects())) {
            required(row);
            PartialDate start = partialDate(row.getStartDate());
            PartialDate end = partialDate(row.getEndDate());
            validateRange(start, end, row.getCurrent());
            projects.add(new ResumeProjectDto(null, text(row.getName(), 200, true),
                    text(row.getRole(), 150, false), url(row.getUrl(), false), dateText(start), dateText(end),
                    Boolean.TRUE.equals(row.getCurrent()), row.getDescription()));
        }
        List<ResumeCertificateDto> certificates = new ArrayList<>();
        for (ResumeCertificateDto row : items(data.getCertificates())) {
            required(row);
            PartialDate issued = partialDate(row.getIssuedDate());
            PartialDate expired = partialDate(row.getExpiredDate());
            validateRange(issued, expired, false);
            certificates.add(new ResumeCertificateDto(null, text(row.getName(), 200, true),
                    text(row.getIssuer(), 200, false), dateText(issued), dateText(expired), url(row.getUrl(), false)));
        }
        List<ResumeLanguageDto> languages = new ArrayList<>();
        for (ResumeLanguageDto row : items(data.getLanguages())) {
            required(row);
            languages.add(new ResumeLanguageDto(null, text(row.getLanguageName(), 100, true),
                    text(row.getProficiencyText(), 100, false), text(row.getCertificateName(), 100, false),
                    text(row.getScore(), 20, false)));
        }
        List<ResumeSectionGroupDto> sections = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (ResumeSectionGroupDto group : items(data.getSectionItems())) {
            required(group);
            if (group.getSectionCode() == null || !group.getSectionCode().matches("[A-Z0-9_]{2,50}")
                    || !seen.add(group.getSectionCode())) {
                throw new BadRequestException(ErrorMessage.RESUME_SECTION_INVALID);
            }
            List<ResumeSectionItemDto> sectionItems = new ArrayList<>();
            for (ResumeSectionItemDto row : items(group.getItems())) {
                required(row);
                PartialDate start = partialDate(row.getStartDate());
                PartialDate end = partialDate(row.getEndDate());
                validateRange(start, end, false);
                sectionItems.add(new ResumeSectionItemDto(null, text(row.getTitle(), 200, true),
                        text(row.getSubtitle(), 200, false), dateText(start), dateText(end),
                        url(row.getUrl(), false), row.getDescription()));
            }
            if (!sectionItems.isEmpty()) sections.add(new ResumeSectionGroupDto(group.getSectionCode(), sectionItems));
        }
        return new ResumeChildrenDto(links, experiences, educations, skills, projects, certificates, languages, sections);
    }

    private void assignIds(ResumeChildrenDto data) {
        data.getLinks().forEach(row -> row.setId(nextId()));
        data.getExperiences().forEach(row -> row.setId(nextId()));
        data.getEducations().forEach(row -> row.setId(nextId()));
        data.getSkills().forEach(row -> row.setId(nextId()));
        data.getProjects().forEach(row -> row.setId(nextId()));
        data.getCertificates().forEach(row -> row.setId(nextId()));
        data.getLanguages().forEach(row -> row.setId(nextId()));
        data.getSectionItems().forEach(group -> group.getItems().forEach(row -> row.setId(nextId())));
    }

    private Long nextId() { return jdbc.queryForObject(NEXT_ID, Long.class); }

    private ResumeChildrenDto empty() {
        return new ResumeChildrenDto(List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of());
    }

    private <T> List<T> items(List<T> rows) { return rows == null ? List.of() : rows; }

    private void required(Object value) {
        if (value == null) throw new BadRequestException(ErrorMessage.RESUME_SECTION_INVALID);
    }

    private String text(String value, int max, boolean required) {
        String result = value == null ? null : value.trim();
        if (result != null && result.isEmpty()) result = null;
        if ((required && result == null) || (result != null && result.length() > max)) {
            throw new BadRequestException(ErrorMessage.RESUME_SECTION_INVALID);
        }
        return result;
    }

    private String url(String value, boolean required) {
        String result = text(value, 500, required);
        if (result == null) return null;
        try {
            URI uri = URI.create(result);
            if (!("http".equals(uri.getScheme()) || "https".equals(uri.getScheme())) || uri.getHost() == null) {
                throw new BadRequestException(ErrorMessage.RESUME_SECTION_INVALID);
            }
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException(ErrorMessage.RESUME_SECTION_INVALID);
        }
        return result;
    }

    private void validateGpa(BigDecimal gpa, BigDecimal scale) {
        if (gpa == null && scale == null) return;
        if (gpa == null || scale == null ||
                !(scale.compareTo(BigDecimal.valueOf(4)) == 0 || scale.compareTo(BigDecimal.TEN) == 0) ||
                gpa.signum() < 0 || gpa.compareTo(scale) > 0) {
            throw new BadRequestException(ErrorMessage.RESUME_SECTION_INVALID);
        }
    }

    private record PartialDate(LocalDate date, String precision) {
        LocalDate lastDay() {
            return switch (precision) {
                case "YEAR" -> date.withMonth(12).withDayOfMonth(31);
                case "MONTH" -> date.withDayOfMonth(date.lengthOfMonth());
                default -> date;
            };
        }
    }

    private PartialDate partialDate(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            if (value.matches("\\d{4}")) return new PartialDate(LocalDate.of(Integer.parseInt(value), 1, 1), "YEAR");
            if (value.matches("\\d{4}-\\d{2}")) return new PartialDate(YearMonth.parse(value).atDay(1), "MONTH");
            if (value.matches("\\d{4}-\\d{2}-\\d{2}")) return new PartialDate(LocalDate.parse(value), "DAY");
        } catch (RuntimeException ignored) { }
        throw new BadRequestException(ErrorMessage.RESUME_DATE_INVALID);
    }

    private void validateRange(PartialDate start, PartialDate end, Boolean current) {
        if (Boolean.TRUE.equals(current) && end != null) throw new BadRequestException(ErrorMessage.RESUME_DATE_INVALID);
        if (start != null && end != null && end.lastDay().isBefore(start.date)) {
            throw new BadRequestException(ErrorMessage.RESUME_DATE_INVALID);
        }
    }

    private String dateText(PartialDate value) {
        if (value == null) return null;
        return switch (value.precision) {
            case "YEAR" -> String.format("%04d", value.date.getYear());
            case "MONTH" -> String.format("%04d-%02d", value.date.getYear(), value.date.getMonthValue());
            default -> value.date.toString();
        };
    }
}
