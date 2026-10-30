package org.backend.home.service.ai;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.backend.lookup.dto.response.LookupValueResponse;
import org.backend.post.dto.response.EmployerPostResponse;
import org.backend.resume.dto.ResumeCertificateDto;
import org.backend.resume.dto.ResumeChildrenDto;
import org.backend.resume.dto.ResumeEducationDto;
import org.backend.resume.dto.ResumeExperienceDto;
import org.backend.resume.dto.ResumeLanguageDto;
import org.backend.resume.dto.ResumeLinkDto;
import org.backend.resume.dto.ResumeProjectDto;
import org.backend.resume.dto.ResumeSectionGroupDto;
import org.backend.resume.dto.ResumeSectionItemDto;
import org.backend.resume.dto.ResumeSkillDto;
import org.backend.resume.entity.Resume;
import org.backend.user.enums.Language;
import org.jsoup.Jsoup;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * What the model reads. The whole CV except who the candidate is (name, contact, birth date, gender, avatar,
 * street address, link URLs), and each post with its lookups resolved to names. HTML is sent as plain text.
 */
public final class JobMatchDocuments {

    private JobMatchDocuments() {
    }

    public static CandidateDoc candidate(Resume resume, ResumeChildrenDto children, double experienceYears,
                                         Language language, int maxTextChars) {
        Function<String, String> text = value -> plain(value, maxTextChars);
        return new CandidateDoc(
                language == Language.EN ? "English" : "Vietnamese",
                resume.getTitle(),
                resume.getHeadline(),
                text.apply(resume.getSummary()),
                resume.getLocationText(),
                Math.round(experienceYears * 10) / 10.0,
                map(children.getSkills(), ResumeSkillDto::getName),
                map(children.getExperiences(), row -> new Experience(row.getCompanyName(), row.getPosition(),
                        row.getStartDate(), row.getEndDate(), row.getCurrent(), text.apply(row.getDescription()))),
                map(children.getEducations(), row -> new Education(row.getSchoolName(), row.getMajor(),
                        row.getDegreeName(), row.getGpa(), row.getGpaScale(), row.getStartDate(), row.getEndDate(),
                        row.getCurrent(), text.apply(row.getDescription()))),
                map(children.getProjects(), row -> new Project(row.getName(), row.getRole(), row.getStartDate(),
                        row.getEndDate(), row.getCurrent(), text.apply(row.getDescription()))),
                map(children.getCertificates(), row -> new Certificate(row.getName(), row.getIssuer(),
                        row.getIssuedDate(), row.getExpiredDate())),
                map(children.getLanguages(), row -> new LanguageSkill(row.getLanguageName(), row.getProficiencyText(),
                        row.getCertificateName(), row.getScore())),
                sections(children.getSectionItems(), text),
                map(children.getLinks(), ResumeLinkDto::getLabel));
    }

    public static PostDoc post(EmployerPostResponse job, int maxDescriptionChars) {
        var company = job.getCompany();
        var location = job.getLocation();
        var salary = job.getSalary();
        return new PostDoc(
                job.getId(),
                job.getTitle(),
                company == null ? null : StringUtils.hasText(company.getTradeName()) ? company.getTradeName() : company.getName(),
                name(job.getJobPosition()),
                name(job.getExperienceLevel()),
                job.getMinExperience(),
                job.getMaxExperience(),
                job.getWorkType(),
                job.getJobType(),
                job.getPositions(),
                map(job.getSkills(), LookupValueResponse::getName),
                map(job.getBenefits(), LookupValueResponse::getName),
                salary == null ? null : new Salary(
                        salary.getSalaryMode() == null ? null : salary.getSalaryMode().name(),
                        salary.getSalaryTarget() == null ? null : salary.getSalaryTarget().name(),
                        salary.getMin(), salary.getMax(), salary.getAmount(), salary.getCurrency(), salary.getPeriod()),
                location == null || location.getProvince() == null ? null : location.getProvince().getName(),
                location == null || location.getWard() == null ? null : location.getWard().getName(),
                plain(job.getDescription(), maxDescriptionChars),
                job.getExpireDate() == null ? null : job.getExpireDate().toString());
    }

    private static List<Section> sections(List<ResumeSectionGroupDto> groups, Function<String, String> text) {
        if (groups == null) {
            return List.of();
        }
        return groups.stream().filter(Objects::nonNull)
                .flatMap(group -> group.getItems() == null ? java.util.stream.Stream.<Section>empty()
                        : group.getItems().stream().filter(Objects::nonNull).map((ResumeSectionItemDto item) ->
                        new Section(group.getSectionCode(), item.getTitle(), item.getSubtitle(), item.getStartDate(),
                                item.getEndDate(), text.apply(item.getDescription()))))
                .toList();
    }

    private static String name(LookupValueResponse value) {
        return value == null ? null : value.getName();
    }

    private static <T, R> List<R> map(Collection<T> rows, Function<T, R> mapper) {
        return rows == null ? List.of() : rows.stream().filter(Objects::nonNull).map(mapper).filter(Objects::nonNull)
                .filter(value -> !(value instanceof String text) || StringUtils.hasText(text)).toList();
    }

    /** Plain text of possibly-HTML content, whitespace collapsed and cut to {@code maxChars}. */
    static String plain(String html, int maxChars) {
        if (!StringUtils.hasText(html)) {
            return null;
        }
        String text = Jsoup.parseBodyFragment(html).text().replaceAll("\\s+", " ").trim();
        if (text.isEmpty()) {
            return null;
        }
        return maxChars > 0 && text.length() > maxChars ? text.substring(0, maxChars) + "…" : text;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record CandidateDoc(String language, String resumeTitle, String headline, String summary, String location,
                               Double totalExperienceYears, List<String> skills, List<Experience> experiences,
                               List<Education> educations, List<Project> projects, List<Certificate> certificates,
                               List<LanguageSkill> languages, List<Section> otherSections, List<String> links) {
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record Experience(String company, String position, String startDate, String endDate, Boolean current,
                             String description) {
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record Education(String school, String major, String degree, BigDecimal gpa, BigDecimal gpaScale,
                            String startDate, String endDate, Boolean current, String description) {
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record Project(String name, String role, String startDate, String endDate, Boolean current,
                          String description) {
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record Certificate(String name, String issuer, String issuedDate, String expiredDate) {
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record LanguageSkill(String language, String proficiency, String certificate, String score) {
    }

    /** Custom CV sections (awards, activities, ...) by their section code. */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record Section(String section, String title, String subtitle, String startDate, String endDate,
                          String description) {
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record PostDoc(Long postId, String title, String company, String jobPosition, String experienceLevel,
                          Integer minExperience, Integer maxExperience, String workType, String jobType,
                          Integer positions, List<String> requiredSkills, List<String> benefits, Salary salary,
                          String province, String ward, String description, String expireDate) {
    }

    /** mode NEGOTIABLE / RANGE (min–max) / FIXED (amount); full amounts, e.g. 15000000 VND per MONTH. */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record Salary(String mode, String target, Integer min, Integer max, Integer amount, String currency,
                         String period) {
    }
}
