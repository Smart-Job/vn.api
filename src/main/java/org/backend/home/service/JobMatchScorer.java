package org.backend.home.service;

import org.springframework.util.StringUtils;

import java.text.Normalizer;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Rule-based resume/post match used to rank the home screen. Explainable on purpose: skills 50,
 * title/position 25, location 15, experience 10. A post without skills is scored on title/position for
 * the skill part; a blank location or experience range scores neutral (0.5).
 */
public final class JobMatchScorer {

    private static final double SKILL_WEIGHT = 50;
    private static final double TITLE_WEIGHT = 25;
    private static final double LOCATION_WEIGHT = 15;
    private static final double EXPERIENCE_WEIGHT = 10;
    private static final double NEUTRAL = 0.5;

    private static final Set<String> STOP_WORDS = Set.of("va", "and", "the", "of", "for", "cho", "tai", "in", "at",
            "cong", "ty", "nhan", "vien", "staff", "senior", "junior", "middle", "intern", "fresher", "lead");
    // Words that say "a job" rather than which job: "Backend Developer" is identified by "backend" alone.
    private static final Set<String> GENERIC_POSITION_WORDS = Set.of("developer", "engineer", "specialist", "officer",
            "executive", "staff", "lap", "trinh", "vien", "ky", "su", "chuyen", "gia", "nhan");
    private static final List<String> PROVINCE_PREFIXES = List.of("thanh pho ", "tinh ", "tp ");
    private static final Map<String, List<String>> PROVINCE_ALIASES = Map.of(
            "ho chi minh", List.of("hcm", "sai gon", "saigon"),
            "ha noi", List.of("hn", "hanoi"),
            "da nang", List.of("danang"));
    private static final Pattern PARTIAL_DATE = Pattern.compile("^(\\d{4})(?:-(\\d{1,2}))?");

    private JobMatchScorer() {
    }

    public static Result score(Candidate candidate, Post post) {
        List<String> candidateSkills = candidate.skills().stream()
                .map(JobMatchScorer::normalize).filter(StringUtils::hasText).distinct().toList();

        List<String> matchedSkills = new ArrayList<>();
        for (PostSkill skill : post.skills()) {
            if (candidateSkills.stream().anyMatch(own -> matchesSkill(own, skill.variants()))) {
                matchedSkills.add(skill.displayName());
            }
        }
        double titleScore = titleScore(candidate, post);
        double skillScore;
        if (post.skills().isEmpty()) {
            // A post without skills is judged on what it is (title/position) for that part too;
            // a flat neutral score let unrelated skill-less posts outrank real matches.
            skillScore = titleScore;
        } else if (candidateSkills.isEmpty()) {
            skillScore = 0;
        } else {
            skillScore = (double) matchedSkills.size() / post.skills().size();
        }

        double total = SKILL_WEIGHT * skillScore
                + TITLE_WEIGHT * titleScore
                + LOCATION_WEIGHT * locationScore(candidate, post)
                + EXPERIENCE_WEIGHT * experienceScore(candidate, post);
        return new Result((int) Math.max(0, Math.min(100, Math.round(total))), List.copyOf(matchedSkills));
    }

    private static double titleScore(Candidate candidate, Post post) {
        String positionCode = post.jobPositionCode() == null ? null : post.jobPositionCode().toUpperCase(Locale.ROOT);
        if (positionCode != null && candidate.jobPositionCodes().contains(positionCode)) {
            return 1;
        }
        // Same field as the CV (e.g. both IT) is worth half even when the titles share no words.
        double floor = positionCode != null && candidate.categoryJobPositionCodes().contains(positionCode) ? NEUTRAL : 0;
        Set<String> wanted = tokens(post.titles());
        if (wanted.isEmpty()) {
            return Math.max(floor, NEUTRAL);
        }
        List<String> own = new ArrayList<>(candidate.positions());
        own.add(candidate.headline());
        own.addAll(candidate.skills());
        Set<String> have = tokens(own);
        long hits = wanted.stream().filter(have::contains).count();
        return Math.max(floor, (double) hits / wanted.size());
    }

    /** Whether a free-text CV skill names the lookup skill given by its code/vi/en variants. */
    public static boolean matchesSkill(String ownSkill, Collection<String> variants) {
        String own = normalize(ownSkill);
        return StringUtils.hasText(own) && variants.stream().map(JobMatchScorer::normalize)
                .filter(StringUtils::hasText).anyMatch(variant -> sameSkill(own, variant));
    }

    /**
     * Whether CV titles (headline, experience positions) name a job position: every distinctive word
     * of the vi or en position name appears in one CV title. "Backend Java" names "Backend Developer".
     */
    public static boolean matchesPosition(Collection<String> ownTitles, Collection<String> positionNames) {
        List<Set<String>> owns = ownTitles.stream().map(title -> tokens(List.of(title))).filter(t -> !t.isEmpty()).toList();
        for (String name : positionNames) {
            Set<String> wanted = tokens(name == null ? List.of() : List.of(name));
            wanted.removeAll(GENERIC_POSITION_WORDS);
            if (!wanted.isEmpty() && owns.stream().anyMatch(own -> own.containsAll(wanted))) {
                return true;
            }
        }
        return false;
    }

    private static double locationScore(Candidate candidate, Post post) {
        if ("REMOTE".equalsIgnoreCase(post.workType())) {
            return 1;
        }
        if (!StringUtils.hasText(normalize(post.provinceName())) || !StringUtils.hasText(normalize(candidate.location()))) {
            return NEUTRAL;
        }
        return matchesProvince(candidate.location(), post.provinceName()) ? 1 : 0;
    }

    /** Whether free text (a CV location, "HCM", "Sài Gòn") names the province, by name or common alias. */
    public static boolean matchesProvince(String text, String provinceName) {
        String province = normalize(provinceName);
        String own = normalize(text);
        if (!StringUtils.hasText(province) || !StringUtils.hasText(own)) {
            return false;
        }
        for (String prefix : PROVINCE_PREFIXES) {
            if (province.startsWith(prefix)) {
                province = province.substring(prefix.length());
            }
        }
        List<String> names = new ArrayList<>(List.of(province));
        names.addAll(PROVINCE_ALIASES.getOrDefault(province, List.of()));
        return names.stream().anyMatch(name -> containsPhrase(own, name));
    }

    private static double experienceScore(Candidate candidate, Post post) {
        Integer min = post.minExperience();
        Integer max = post.maxExperience();
        if (min == null && max == null) {
            return NEUTRAL;
        }
        double years = candidate.experienceYears();
        if (min != null && years < min) {
            return min <= 0 ? 1 : years / min;
        }
        // Overqualified candidates still fit, just less precisely.
        return max != null && years > max + 1 ? 0.7 : 1;
    }

    /** Total years across experience rows given as YYYY, YYYY-MM or YYYY-MM-DD; open-ended rows run to now. */
    public static double experienceYears(Collection<ExperienceRange> rows, YearMonth now) {
        long months = 0;
        for (ExperienceRange row : rows) {
            YearMonth start = partial(row.startDate());
            if (start == null) {
                continue;
            }
            YearMonth end = Boolean.TRUE.equals(row.current()) ? now : partial(row.endDate());
            if (end == null) {
                end = now;
            }
            if (end.isAfter(now)) {
                end = now;
            }
            if (!end.isBefore(start)) {
                months += (end.getYear() - start.getYear()) * 12L + end.getMonthValue() - start.getMonthValue() + 1;
            }
        }
        return months / 12.0;
    }

    private static YearMonth partial(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        Matcher matcher = PARTIAL_DATE.matcher(value.trim());
        if (!matcher.find()) {
            return null;
        }
        int month = matcher.group(2) == null ? 1 : Integer.parseInt(matcher.group(2));
        return month < 1 || month > 12 ? null : YearMonth.of(Integer.parseInt(matcher.group(1)), month);
    }

    private static boolean sameSkill(String own, String variant) {
        // Word-boundary containment both ways: "java backend" has JAVA, "spring" fits "spring boot",
        // but "java" never matches "javascript".
        return own.equals(variant) || containsPhrase(own, variant) || containsPhrase(variant, own);
    }

    private static boolean containsPhrase(String text, String phrase) {
        return (" " + text + " ").contains(" " + phrase + " ");
    }

    private static Set<String> tokens(Collection<String> texts) {
        return texts.stream()
                .map(JobMatchScorer::normalize)
                .filter(StringUtils::hasText)
                .flatMap(text -> Arrays.stream(text.split(" ")))
                .filter(token -> token.length() > 1 && !STOP_WORDS.contains(token))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** Lower-case ASCII words: accents and "đ" removed, punctuation other than + and # turned into spaces. */
    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String ascii = Normalizer.normalize(text.replace('đ', 'd').replace('Đ', 'D'), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        return ascii.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9+#]+", " ").trim();
    }

    /**
     * {@code jobPositionCodes} are the positions the CV names; {@code categoryJobPositionCodes} every
     * position in the same categories. Both are upper-case lookup codes.
     */
    public record Candidate(List<String> skills, String headline, List<String> positions, String location,
                            double experienceYears, Set<String> jobPositionCodes,
                            Set<String> categoryJobPositionCodes) {
    }

    /** {@code titles} holds the post title plus its job position names; skill variants are code, vi and en names. */
    public record Post(List<String> titles, String jobPositionCode, List<PostSkill> skills, String provinceName,
                       String workType, Integer minExperience, Integer maxExperience) {
    }

    public record PostSkill(String displayName, List<String> variants) {
    }

    public record ExperienceRange(String startDate, String endDate, Boolean current) {
    }

    public record Result(int score, List<String> matchedSkills) {
    }
}
