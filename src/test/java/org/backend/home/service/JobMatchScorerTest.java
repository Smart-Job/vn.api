package org.backend.home.service;

import org.junit.jupiter.api.Test;

import java.time.YearMonth;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class JobMatchScorerTest {

    private static final JobMatchScorer.Post JAVA_BACKEND = new JobMatchScorer.Post(
            List.of("Backend Engineer (Java)", "Lập trình viên Java", "Java Developer"), "JAVA_DEVELOPER",
            List.of(skill("Java", "JAVA", "Java"), skill("Spring Boot", "SPRING_BOOT", "Spring Boot"),
                    skill("Docker", "DOCKER", "Docker"), skill("Kubernetes", "KUBERNETES", "Kubernetes")),
            "Thành phố Hà Nội", "ONSITE", 2, 4);

    @Test
    void matchingCandidateScoresHighAndListsMatchedSkills() {
        var candidate = candidate(List.of("Java backend", "Spring Boot", "Docker"),
                "Java Backend Engineer", List.of("Backend Developer"), "Cầu Giấy, Hà Nội", 3);

        var result = JobMatchScorer.score(candidate, JAVA_BACKEND);

        assertThat(result.matchedSkills()).containsExactly("Java", "Spring Boot", "Docker");
        // skills 3/4 -> 37.5, title 4/6 tokens -> 16.7, same city -> 15, 3y within 2-4 -> 10
        assertThat(result.score()).isEqualTo(79);
    }

    @Test
    void javaDoesNotMatchJavascriptAndOtherCityLowersScore() {
        var candidate = candidate(List.of("JavaScript", "React"), "Frontend Developer", List.of(), "TP. Hồ Chí Minh", 1);

        var result = JobMatchScorer.score(candidate, JAVA_BACKEND);

        assertThat(result.matchedSkills()).isEmpty();
        assertThat(result.score()).isLessThan(30);
    }

    @Test
    void positionNamedByCvGivesFullTitleScoreAndSameCategoryHalf() {
        var post = new JobMatchScorer.Post(List.of("Kỹ sư phần mềm"), "JAVA_DEVELOPER", List.of(), null, "ONSITE",
                null, null);
        var samePosition = new JobMatchScorer.Candidate(List.of(), "", List.of(), null, 0,
                Set.of("JAVA_DEVELOPER"), Set.of("JAVA_DEVELOPER", "QA_ENGINEER"));
        var sameCategory = new JobMatchScorer.Candidate(List.of(), "", List.of(), null, 0,
                Set.of("QA_ENGINEER"), Set.of("JAVA_DEVELOPER", "QA_ENGINEER"));
        var unrelated = candidate(List.of(), "", List.of(), null, 0);

        // No post skills, so the skill part follows the title part (50 + 25 weight);
        // location neutral 7.5 and experience neutral 5 come on top.
        assertThat(JobMatchScorer.score(samePosition, post).score()).isEqualTo(88);
        assertThat(JobMatchScorer.score(sameCategory, post).score()).isEqualTo(50);
        assertThat(JobMatchScorer.score(unrelated, post).score()).isEqualTo(13);
    }

    @Test
    void remoteJobIgnoresLocationAndSkillLessPostIsJudgedOnTitle() {
        var remote = new JobMatchScorer.Post(List.of("Tester"), null, List.of(), null, "REMOTE", null, null);
        var candidate = candidate(List.of("Manual testing"), "Tester", List.of(), "Đà Nẵng", 0);

        // skills follow title 50 + title 25 + remote 15 + experience neutral 5
        assertThat(JobMatchScorer.score(candidate, remote).score()).isEqualTo(95);
        // An unrelated skill-less post no longer gets free skill points.
        var unrelated = candidate(List.of("Sales"), "Sales", List.of(), "Đà Nẵng", 0);
        assertThat(JobMatchScorer.score(unrelated, remote).score()).isEqualTo(20);
    }

    @Test
    void hcmAliasMatchesProvinceName() {
        var post = new JobMatchScorer.Post(List.of("Sales"), null, List.of(), "Thành phố Hồ Chí Minh", "ONSITE", null, null);
        var inHcm = candidate(List.of(), "", List.of(), "Quận 1, TP.HCM", 0);
        var elsewhere = candidate(List.of(), "", List.of(), "Huế", 0);

        assertThat(JobMatchScorer.score(inHcm, post).score() - JobMatchScorer.score(elsewhere, post).score())
                .isEqualTo(15);
    }

    @Test
    void cvSkillTextMapsToLookupSkill() {
        assertThat(JobMatchScorer.matchesSkill("Java backend", List.of("JAVA", "Java"))).isTrue();
        assertThat(JobMatchScorer.matchesSkill("Giao tiếp", List.of("COMMUNICATION", "Giao tiếp", "Communication"))).isTrue();
        assertThat(JobMatchScorer.matchesSkill("JavaScript", List.of("JAVA", "Java"))).isFalse();
        assertThat(JobMatchScorer.matchesSkill(" ", List.of("JAVA"))).isFalse();
    }

    @Test
    void cvTitlesMapToJobPositions() {
        var titles = List.of("Backend Java", "Chăm sóc khách hàng");

        assertThat(JobMatchScorer.matchesPosition(titles, List.of("Lập trình viên Backend", "Backend Developer"))).isTrue();
        assertThat(JobMatchScorer.matchesPosition(titles, List.of("Lập trình viên Java", "Java Developer"))).isTrue();
        assertThat(JobMatchScorer.matchesPosition(titles, List.of("Chăm sóc khách hàng", "Customer Service"))).isTrue();
        assertThat(JobMatchScorer.matchesPosition(titles, List.of("Lập trình viên Frontend", "Frontend Developer"))).isFalse();
        // Generic words alone never identify a position.
        assertThat(JobMatchScorer.matchesPosition(List.of("Developer"), List.of("Software Developer", "Developer"))).isFalse();
    }

    @Test
    void experienceYearsSumsPartialDatesAndRunsCurrentRowsToNow() {
        var now = YearMonth.of(2026, 10);
        double years = JobMatchScorer.experienceYears(List.of(
                new JobMatchScorer.ExperienceRange("2020-01", "2021-12", false),
                new JobMatchScorer.ExperienceRange("2025-11-15", null, true),
                new JobMatchScorer.ExperienceRange(null, "2019", false)), now);

        assertThat(years).isEqualTo(3.0);
    }

    private static JobMatchScorer.Candidate candidate(List<String> skills, String headline, List<String> positions,
                                                      String location, double years) {
        return new JobMatchScorer.Candidate(skills, headline, positions, location, years, Set.of(), Set.of());
    }

    private static JobMatchScorer.PostSkill skill(String display, String... variants) {
        return new JobMatchScorer.PostSkill(display, List.of(variants));
    }
}
