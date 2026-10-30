package org.backend.resume.service.parse;

import com.fasterxml.jackson.databind.JsonNode;
import org.backend.resume.dto.ResumeCertificateDto;
import org.backend.resume.dto.ResumeEducationDto;
import org.backend.resume.dto.ResumeExperienceDto;
import org.backend.resume.dto.ResumeLanguageDto;
import org.backend.resume.dto.ResumeLinkDto;
import org.backend.resume.dto.ResumeProfileDto;
import org.backend.resume.dto.ResumeProjectDto;
import org.backend.resume.dto.ResumeSectionGroupDto;
import org.backend.resume.dto.ResumeSectionItemDto;
import org.backend.resume.dto.ResumeSkillDto;
import org.backend.resume.dto.response.ResumeDraftResponse;
import org.backend.resume.enums.ResumeSectionCode;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the model's JSON into a draft that passes the resume save rules (lengths, dates, urls, GPA, section
 * limits). The model is not trusted: a value that does not fit is cut or dropped, a row without its name is
 * dropped. Field limits mirror ResumeServiceImpl and ResumeChildStore.
 */
public final class ResumeDraftMapper {

    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern ISO_DATE = Pattern.compile("(\\d{4})(?:-(\\d{1,2}))?(?:-(\\d{1,2}))?");
    private static final Pattern DAY_MONTH_YEAR = Pattern.compile("(?:(\\d{1,2})[/.-])?(\\d{1,2})[/.-](\\d{4})");
    private static final Pattern LIST_SPLIT = Pattern.compile("\\s*[;•●\\n]\\s*");
    private static final Pattern COMMA = Pattern.compile("\\s*,\\s*");
    /** "Docker, Redis" is a list; "Thuyết trình tốt, có thể giao tiếp trước đám đông" is one soft skill. */
    private static final int MAX_LIST_ITEM_WORDS = 3;
    private static final int MAX_LINKS = 10;
    private static final int MAX_DESCRIPTION = 5000;
    private static final int MAX_SUMMARY = 5000;

    private ResumeDraftMapper() {
    }

    public static ResumeDraftResponse map(JsonNode root, LocalDate today) {
        return ResumeDraftResponse.builder()
                .profile(profile(root.path("profile"), today))
                .links(links(root.path("links")))
                .experiences(rows(root.path("experiences"), ResumeSectionCode.EXPERIENCE, ResumeDraftMapper::experience))
                .educations(rows(root.path("educations"), ResumeSectionCode.EDUCATION, ResumeDraftMapper::education))
                .skills(skills(root.path("skills")))
                .projects(rows(root.path("projects"), ResumeSectionCode.PROJECT, ResumeDraftMapper::project))
                .certificates(rows(root.path("certificates"), ResumeSectionCode.CERTIFICATE, ResumeDraftMapper::certificate))
                .languages(rows(root.path("languages"), ResumeSectionCode.LANGUAGE, ResumeDraftMapper::language))
                .sectionItems(sectionItems(root.path("sectionItems")))
                .build();
    }

    private static ResumeProfileDto profile(JsonNode node, LocalDate today) {
        return new ResumeProfileDto(text(node.path("fullName"), 100), text(node.path("headline"), 150), null,
                email(node.path("email")), phone(node.path("phone")), birthDate(node.path("dateOfBirth"), today),
                text(node.path("genderText"), 50), text(node.path("locationText"), 150),
                text(node.path("addressDetail"), 255), description(node.path("summary"), MAX_SUMMARY));
    }

    private static List<ResumeLinkDto> links(JsonNode array) {
        Map<String, ResumeLinkDto> byUrl = new LinkedHashMap<>();
        for (JsonNode node : array) {
            String url = url(node.isTextual() ? node : node.path("url"));
            if (url == null || byUrl.size() >= MAX_LINKS) continue;
            String label = text(node.path("label"), 100);
            byUrl.putIfAbsent(url.toLowerCase(Locale.ROOT), new ResumeLinkDto(null, label == null ? labelOf(url) : label, url));
        }
        return List.copyOf(byUrl.values());
    }

    private static ResumeExperienceDto experience(JsonNode node) {
        String company = text(node.path("companyName"), 150);
        if (company == null) return null;
        Period period = period(node.path("startDate"), node.path("endDate"), bool(node.path("current")));
        return new ResumeExperienceDto(null, company, text(node.path("position"), 150), period.start, period.end,
                period.current, description(node.path("description"), MAX_DESCRIPTION));
    }

    private static ResumeEducationDto education(JsonNode node) {
        String school = text(node.path("schoolName"), 200);
        if (school == null) return null;
        Period period = period(node.path("startDate"), node.path("endDate"), bool(node.path("current")));
        BigDecimal gpa = decimal(node.path("gpa"));
        BigDecimal scale = decimal(node.path("gpaScale"));
        if (gpa != null && scale == null) {
            scale = gpa.compareTo(BigDecimal.valueOf(4)) <= 0 ? BigDecimal.valueOf(4) : BigDecimal.TEN;
        }
        boolean gpaFits = gpa != null && scale != null && gpa.signum() >= 0 && gpa.compareTo(scale) <= 0
                && (scale.compareTo(BigDecimal.valueOf(4)) == 0 || scale.compareTo(BigDecimal.TEN) == 0);
        return new ResumeEducationDto(null, school, text(node.path("major"), 150), text(node.path("degreeName"), 150),
                gpaFits ? gpa : null, gpaFits ? scale : null, period.start, period.end, period.current,
                description(node.path("description"), MAX_DESCRIPTION));
    }

    private static List<ResumeSkillDto> skills(JsonNode array) {
        Set<String> seen = new HashSet<>();
        List<ResumeSkillDto> skills = new ArrayList<>();
        for (JsonNode node : array) {
            String raw = text(node.isTextual() ? node : node.path("name"), Integer.MAX_VALUE);
            if (raw == null) continue;
            for (String line : LIST_SPLIT.split(raw)) {
                for (String part : commaList(line)) {
                    String name = cut(part.replaceFirst("^[-+*]\\s*", "").trim(), 100);
                    if (name != null && skills.size() < ResumeSectionCode.SKILL.getMaxItems()
                            && seen.add(name.toLowerCase(Locale.ROOT))) {
                        skills.add(new ResumeSkillDto(null, name));
                    }
                }
            }
        }
        return skills;
    }

    /** Split on commas only when every part is a short name; a sentence with a comma stays whole. */
    private static List<String> commaList(String line) {
        List<String> parts = List.of(COMMA.split(line));
        boolean names = parts.stream().allMatch(part -> part.isBlank() || part.trim().split("\\s+").length <= MAX_LIST_ITEM_WORDS);
        return names ? parts : List.of(line);
    }

    private static ResumeProjectDto project(JsonNode node) {
        String name = text(node.path("name"), 200);
        if (name == null) return null;
        Period period = period(node.path("startDate"), node.path("endDate"), bool(node.path("current")));
        return new ResumeProjectDto(null, name, text(node.path("role"), 150), url(node.path("url")), period.start,
                period.end, period.current, description(node.path("description"), MAX_DESCRIPTION));
    }

    private static ResumeCertificateDto certificate(JsonNode node) {
        String name = text(node.path("name"), 200);
        if (name == null) return null;
        Period period = period(node.path("issuedDate"), node.path("expiredDate"), false);
        return new ResumeCertificateDto(null, name, text(node.path("issuer"), 200), period.start, period.end,
                url(node.path("url")));
    }

    private static ResumeLanguageDto language(JsonNode node) {
        String name = text(node.path("languageName"), 100);
        if (name == null) return null;
        return new ResumeLanguageDto(null, name, text(node.path("proficiencyText"), 100),
                text(node.path("certificateName"), 100), text(node.path("score"), 20));
    }

    /** Only the generic sections are free-form; a repeated code is merged into the first group. */
    private static List<ResumeSectionGroupDto> sectionItems(JsonNode array) {
        Map<ResumeSectionCode, List<ResumeSectionItemDto>> groups = new LinkedHashMap<>();
        for (JsonNode group : array) {
            ResumeSectionCode code = ResumeSectionCode.find(text(group.path("sectionCode"), 50)).orElse(null);
            if (code == null || !code.isGeneric()) continue;
            List<ResumeSectionItemDto> items = groups.computeIfAbsent(code, unused -> new ArrayList<>());
            for (JsonNode node : group.path("items")) {
                String title = text(node.path("title"), 200);
                if (title == null || items.size() >= code.getMaxItems()) continue;
                Period period = period(node.path("startDate"), node.path("endDate"), false);
                items.add(new ResumeSectionItemDto(null, title, text(node.path("subtitle"), 200), period.start,
                        period.end, url(node.path("url")), description(node.path("description"), MAX_DESCRIPTION)));
            }
        }
        return groups.entrySet().stream().filter(entry -> !entry.getValue().isEmpty())
                .map(entry -> new ResumeSectionGroupDto(entry.getKey().name(), entry.getValue())).toList();
    }

    private static <T> List<T> rows(JsonNode array, ResumeSectionCode code, Function<JsonNode, T> mapper) {
        List<T> rows = new ArrayList<>();
        for (JsonNode node : array) {
            T row = node.isObject() ? mapper.apply(node) : null;
            if (row != null && rows.size() < code.getMaxItems()) rows.add(row);
        }
        return rows;
    }

    /** Current wins over an end date; an end before the start is dropped, as the save would reject it. */
    private static Period period(JsonNode startNode, JsonNode endNode, boolean current) {
        String start = partialDate(startNode);
        String end = current ? null : partialDate(endNode);
        if (start != null && end != null && lastDay(end).isBefore(firstDay(start))) end = null;
        return new Period(start, end, current);
    }

    /** "YYYY", "YYYY-MM" or "YYYY-MM-DD", also read from "MM/YYYY" and "DD/MM/YYYY". */
    static String partialDate(JsonNode node) {
        String value = text(node, 30);
        if (value == null) return null;
        try {
            Matcher iso = ISO_DATE.matcher(value);
            if (iso.matches()) return format(Integer.parseInt(iso.group(1)), iso.group(2), iso.group(3));
            Matcher dmy = DAY_MONTH_YEAR.matcher(value);
            if (dmy.matches()) return format(Integer.parseInt(dmy.group(3)), dmy.group(2), dmy.group(1));
        } catch (RuntimeException ignored) {
            // A month 13 or a 31 February is not a date.
        }
        return null;
    }

    private static String format(int year, String month, String day) {
        if (year < 1900 || year > 2100) return null;
        if (month == null) return String.format("%04d", year);
        YearMonth yearMonth = YearMonth.of(year, Integer.parseInt(month));
        if (day == null) return yearMonth.toString();
        return yearMonth.atDay(Integer.parseInt(day)).toString();
    }

    private static LocalDate firstDay(String date) {
        return switch (date.length()) {
            case 4 -> LocalDate.of(Integer.parseInt(date), 1, 1);
            case 7 -> YearMonth.parse(date).atDay(1);
            default -> LocalDate.parse(date);
        };
    }

    private static LocalDate lastDay(String date) {
        return switch (date.length()) {
            case 4 -> LocalDate.of(Integer.parseInt(date), 12, 31);
            case 7 -> YearMonth.parse(date).atEndOfMonth();
            default -> LocalDate.parse(date);
        };
    }

    /** The profile keeps a full date only, never in the future. */
    private static String birthDate(JsonNode node, LocalDate today) {
        String date = partialDate(node);
        return date != null && date.length() == 10 && !LocalDate.parse(date).isAfter(today) ? date : null;
    }

    private static String email(JsonNode node) {
        String value = text(node, 100);
        if (value == null) return null;
        value = value.replaceFirst("(?i)^mailto:", "").replace(" ", "");
        return EMAIL.matcher(value).matches() ? value : null;
    }

    /** Digits with an optional leading "+"; dots, dashes and brackets are dropped. */
    private static String phone(JsonNode node) {
        String value = text(node, 50);
        if (value == null) return null;
        String digits = value.replaceAll("\\D", "");
        String phone = (value.startsWith("+") ? "+" : "") + digits;
        return digits.length() >= 8 && phone.length() <= 20 ? phone : null;
    }

    /** PDF text often splits a link at a line break, so inner spaces are removed; scheme defaults to https. */
    private static String url(JsonNode node) {
        String value = text(node, 1000);
        if (value == null) return null;
        value = value.replaceAll("\\s+", "");
        if (!value.matches("(?i)^https?://.*")) value = "https://" + value;
        if (value.length() > 500) return null;
        try {
            URI uri = URI.create(value);
            return uri.getHost() != null && uri.getHost().contains(".") ? value : null;
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static String labelOf(String url) {
        String host = URI.create(url).getHost().toLowerCase(Locale.ROOT).replaceFirst("^www\\.", "");
        if (host.endsWith("github.com")) return "GitHub";
        if (host.endsWith("linkedin.com")) return "LinkedIn";
        if (host.endsWith("gitlab.com")) return "GitLab";
        if (host.endsWith("facebook.com")) return "Facebook";
        return cut(host, 100);
    }

    /** One line, cut to max; null for missing, blank or "null". */
    private static String text(JsonNode node, int max) {
        if (node == null || !(node.isTextual() || node.isNumber())) return null;
        String value = node.asText().replaceAll("\\s+", " ").trim();
        return "null".equalsIgnoreCase(value) ? null : cut(value, max);
    }

    /** Keeps line breaks; an array of points becomes "- " lines. */
    private static String description(JsonNode node, int max) {
        if (node == null) return null;
        String value;
        if (node.isArray()) {
            List<String> lines = new ArrayList<>();
            for (JsonNode line : node) {
                String text = text(line, max);
                if (text != null) lines.add(text.startsWith("- ") ? text : "- " + text);
            }
            value = String.join("\n", lines);
        } else if (node.isTextual()) {
            value = node.asText().replaceAll("[ \\t]+", " ").replaceAll(" ?\\n\\s*", "\n").trim();
        } else {
            return null;
        }
        return cut(value, max);
    }

    private static boolean bool(JsonNode node) {
        return node.isBoolean() ? node.asBoolean() : node.isTextual() && "true".equalsIgnoreCase(node.asText().trim());
    }

    private static BigDecimal decimal(JsonNode node) {
        if (node.isNumber()) return node.decimalValue();
        if (!node.isTextual()) return null;
        try {
            return new BigDecimal(node.asText().trim().replace(',', '.'));
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static String cut(String value, int max) {
        if (value == null) return null;
        String result = value.length() > max ? value.substring(0, max).trim() : value;
        return result.isEmpty() ? null : result;
    }

    private record Period(String start, String end, boolean current) {
    }
}
