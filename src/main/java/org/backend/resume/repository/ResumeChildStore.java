package org.backend.resume.repository;

import lombok.RequiredArgsConstructor;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.resume.dto.ResumeChildrenDto;
import org.backend.resume.dto.*;
import org.backend.resume.dto.request.UpdateResumeRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.net.URI;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Repository
@RequiredArgsConstructor
public class ResumeChildStore {
    private static final List<String> TABLES = List.of("resume_links", "resume_experiences", "resume_educations",
            "resume_skills", "resume_projects", "resume_certificates", "resume_languages", "resume_section_items");

    private final JdbcTemplate jdbc;

    public void saveAll(Long resumeId, UpdateResumeRequest request) {
        saveAll(resumeId, new ResumeChildrenDto(request.getLinks(), request.getExperiences(), request.getEducations(),
                request.getSkills(), request.getProjects(), request.getCertificates(), request.getLanguages(),
                request.getSectionItems()));
    }

    public void saveAll(Long resumeId, ResumeChildrenDto data) {
        saveLinks(resumeId, data.getLinks());
        saveExperiences(resumeId, data.getExperiences());
        saveEducations(resumeId, data.getEducations());
        saveSkills(resumeId, data.getSkills());
        saveProjects(resumeId, data.getProjects());
        saveCertificates(resumeId, data.getCertificates());
        saveLanguages(resumeId, data.getLanguages());
        saveSectionItems(resumeId, data.getSectionItems());
    }

    public void deleteAll(Long resumeId) {
        for (String table : TABLES) jdbc.update("DELETE FROM " + table + " WHERE resume_id=?", resumeId);
    }

    public ResumeChildrenDto loadAll(Long resumeId) {
        return new ResumeChildrenDto(loadLinks(resumeId), loadExperiences(resumeId), loadEducations(resumeId),
                loadSkills(resumeId), loadProjects(resumeId), loadCertificates(resumeId),
                loadLanguages(resumeId), loadSectionItems(resumeId));
    }

    private void saveLinks(Long resumeId, List<ResumeLinkDto> rows) {
        for (ResumeLinkDto row : items(rows)) {
            required(row);
            jdbc.update("INSERT INTO resume_links(resume_id,label,url) VALUES (?,?,?)",
                    resumeId, text(row.getLabel(), 100, true), url(row.getUrl(), true));
        }
    }

    private List<ResumeLinkDto> loadLinks(Long resumeId) {
        return jdbc.query("SELECT id,label,url FROM resume_links WHERE resume_id=? ORDER BY id",
                (rs, number) -> new ResumeLinkDto(rs.getLong("id"),
                        rs.getString("label"), rs.getString("url")), resumeId);
    }

    private void saveExperiences(Long resumeId, List<ResumeExperienceDto> rows) {
        for (ResumeExperienceDto row : items(rows)) {
            required(row);
            PartialDate start = partialDate(row.getStartDate());
            PartialDate end = partialDate(row.getEndDate());
            validateRange(start, end, row.getCurrent());
            jdbc.update("INSERT INTO resume_experiences(resume_id,company_name,position,start_date,start_precision,end_date,end_precision,is_current,description) VALUES (?,?,?,?,?,?,?,?,?)",
                    // Position may be missing on an imported CV; PUT /resumes/{id} still requires it.
                    resumeId, text(row.getCompanyName(), 150, true), text(row.getPosition(), 150, false),
                    sqlDate(start), precision(start), sqlDate(end), precision(end), Boolean.TRUE.equals(row.getCurrent()), row.getDescription());
        }
    }

    private List<ResumeExperienceDto> loadExperiences(Long resumeId) {
        return jdbc.query("SELECT * FROM resume_experiences WHERE resume_id=? ORDER BY id",
                (rs, number) -> new ResumeExperienceDto(rs.getLong("id"),
                        rs.getString("company_name"), rs.getString("position"), dateText(rs, "start"),
                        dateText(rs, "end"), rs.getBoolean("is_current"), rs.getString("description")), resumeId);
    }

    private void saveEducations(Long resumeId, List<ResumeEducationDto> rows) {
        for (ResumeEducationDto row : items(rows)) {
            required(row);
            PartialDate start = partialDate(row.getStartDate());
            PartialDate end = partialDate(row.getEndDate());
            validateRange(start, end, row.getCurrent());
            validateGpa(row.getGpa(), row.getGpaScale());
            jdbc.update("INSERT INTO resume_educations(resume_id,school_name,major,degree_name,gpa,gpa_scale,start_date,start_precision,end_date,end_precision,is_current,description) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",
                    resumeId, text(row.getSchoolName(), 200, true), text(row.getMajor(), 150, false),
                    text(row.getDegreeName(), 150, false), row.getGpa(), row.getGpaScale(), sqlDate(start), precision(start),
                    sqlDate(end), precision(end), Boolean.TRUE.equals(row.getCurrent()), row.getDescription());
        }
    }

    private List<ResumeEducationDto> loadEducations(Long resumeId) {
        return jdbc.query("SELECT * FROM resume_educations WHERE resume_id=? ORDER BY id",
                (rs, number) -> new ResumeEducationDto(rs.getLong("id"),
                        rs.getString("school_name"), rs.getString("major"), rs.getString("degree_name"),
                        rs.getBigDecimal("gpa"), rs.getBigDecimal("gpa_scale"), dateText(rs, "start"),
                        dateText(rs, "end"), rs.getBoolean("is_current"), rs.getString("description")), resumeId);
    }

    private void saveSkills(Long resumeId, List<ResumeSkillDto> rows) {
        for (ResumeSkillDto row : items(rows)) {
            required(row);
            jdbc.update("INSERT INTO resume_skills(resume_id,name) VALUES (?,?)",
                    resumeId, text(row.getName(), 100, true));
        }
    }

    private List<ResumeSkillDto> loadSkills(Long resumeId) {
        return jdbc.query("SELECT id,name FROM resume_skills WHERE resume_id=? ORDER BY id",
                (rs, number) -> new ResumeSkillDto(rs.getLong("id"), rs.getString("name")), resumeId);
    }

    private void saveProjects(Long resumeId, List<ResumeProjectDto> rows) {
        for (ResumeProjectDto row : items(rows)) {
            required(row);
            PartialDate start = partialDate(row.getStartDate());
            PartialDate end = partialDate(row.getEndDate());
            validateRange(start, end, row.getCurrent());
            jdbc.update("INSERT INTO resume_projects(resume_id,name,role,url,start_date,start_precision,end_date,end_precision,is_current,description) VALUES (?,?,?,?,?,?,?,?,?,?)",
                    resumeId, text(row.getName(), 200, true), text(row.getRole(), 150, false),
                    url(row.getUrl(), false), sqlDate(start), precision(start), sqlDate(end), precision(end),
                    Boolean.TRUE.equals(row.getCurrent()), row.getDescription());
        }
    }

    private List<ResumeProjectDto> loadProjects(Long resumeId) {
        return jdbc.query("SELECT * FROM resume_projects WHERE resume_id=? ORDER BY id",
                (rs, number) -> new ResumeProjectDto(rs.getLong("id"),
                        rs.getString("name"), rs.getString("role"), rs.getString("url"),
                        dateText(rs, "start"), dateText(rs, "end"), rs.getBoolean("is_current"),
                        rs.getString("description")), resumeId);
    }

    private void saveCertificates(Long resumeId, List<ResumeCertificateDto> rows) {
        for (ResumeCertificateDto row : items(rows)) {
            required(row);
            PartialDate issued = partialDate(row.getIssuedDate());
            PartialDate expired = partialDate(row.getExpiredDate());
            validateRange(issued, expired, false);
            jdbc.update("INSERT INTO resume_certificates(resume_id,name,issuer,issued_date,issued_precision,expired_date,expired_precision,url) VALUES (?,?,?,?,?,?,?,?)",
                    resumeId, text(row.getName(), 200, true), text(row.getIssuer(), 200, false),
                    sqlDate(issued), precision(issued), sqlDate(expired), precision(expired), url(row.getUrl(), false));
        }
    }

    private List<ResumeCertificateDto> loadCertificates(Long resumeId) {
        return jdbc.query("SELECT * FROM resume_certificates WHERE resume_id=? ORDER BY id",
                (rs, number) -> new ResumeCertificateDto(rs.getLong("id"),
                        rs.getString("name"), rs.getString("issuer"), dateText(rs, "issued"),
                        dateText(rs, "expired"), rs.getString("url")), resumeId);
    }

    private void saveLanguages(Long resumeId, List<ResumeLanguageDto> rows) {
        for (ResumeLanguageDto row : items(rows)) {
            required(row);
            jdbc.update("INSERT INTO resume_languages(resume_id,language_name,proficiency_text,certificate_name,score) VALUES (?,?,?,?,?)",
                    resumeId, text(row.getLanguageName(), 100, true),
                    text(row.getProficiencyText(), 100, false), text(row.getCertificateName(), 100, false),
                    text(row.getScore(), 20, false));
        }
    }

    private List<ResumeLanguageDto> loadLanguages(Long resumeId) {
        return jdbc.query("SELECT * FROM resume_languages WHERE resume_id=? ORDER BY id",
                (rs, number) -> new ResumeLanguageDto(rs.getLong("id"),
                        rs.getString("language_name"), rs.getString("proficiency_text"),
                        rs.getString("certificate_name"), rs.getString("score")), resumeId);
    }

    private void saveSectionItems(Long resumeId, List<ResumeSectionGroupDto> groups) {
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (ResumeSectionGroupDto group : items(groups)) {
            required(group);
            if (group.getSectionCode() == null || !group.getSectionCode().matches("[A-Z0-9_]{2,50}")
                    || !seen.add(group.getSectionCode())) {
                throw new BadRequestException(ErrorMessage.RESUME_SECTION_INVALID);
            }
            for (ResumeSectionItemDto row : items(group.getItems())) {
                required(row);
                PartialDate start = partialDate(row.getStartDate());
                PartialDate end = partialDate(row.getEndDate());
                validateRange(start, end, false);
                jdbc.update("INSERT INTO resume_section_items(resume_id,section_code,title,subtitle,start_date,start_precision,end_date,end_precision,url,description) VALUES (?,?,?,?,?,?,?,?,?,?)",
                        resumeId, group.getSectionCode(), text(row.getTitle(), 200, true),
                        text(row.getSubtitle(), 200, false), sqlDate(start), precision(start),
                        sqlDate(end), precision(end), url(row.getUrl(), false), row.getDescription());
            }
        }
    }

    private List<ResumeSectionGroupDto> loadSectionItems(Long resumeId) {
        Map<String, List<ResumeSectionItemDto>> groups = new LinkedHashMap<>();
        jdbc.query("SELECT * FROM resume_section_items WHERE resume_id=? ORDER BY id",
                rs -> {
                    String code = rs.getString("section_code");
                    groups.computeIfAbsent(code, unused -> new ArrayList<>()).add(
                            new ResumeSectionItemDto(rs.getLong("id"),
                                    rs.getString("title"), rs.getString("subtitle"), dateText(rs, "start"),
                                    dateText(rs, "end"), rs.getString("url"), rs.getString("description")));
                }, resumeId);
        return groups.entrySet().stream()
                .map(entry -> new ResumeSectionGroupDto(entry.getKey(), entry.getValue())).toList();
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

    private static final class PartialDate {
        private final LocalDate date;
        private final String precision;

        private PartialDate(LocalDate date, String precision) {
            this.date = date;
            this.precision = precision;
        }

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

    private Date sqlDate(PartialDate value) { return value == null ? null : Date.valueOf(value.date); }
    private String precision(PartialDate value) { return value == null ? null : value.precision; }

    private String dateText(ResultSet rs, String prefix) throws SQLException {
        Date value = rs.getDate(prefix + "_date");
        if (value == null) return null;
        LocalDate date = value.toLocalDate();
        return switch (rs.getString(prefix + "_precision")) {
            case "YEAR" -> String.format("%04d", date.getYear());
            case "MONTH" -> String.format("%04d-%02d", date.getYear(), date.getMonthValue());
            default -> date.toString();
        };
    }
}
