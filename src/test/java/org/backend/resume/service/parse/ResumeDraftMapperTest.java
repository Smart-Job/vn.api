package org.backend.resume.service.parse;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.resume.dto.ResumeSectionGroupDto;
import org.backend.resume.dto.ResumeSkillDto;
import org.backend.resume.dto.response.ResumeDraftResponse;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class ResumeDraftMapperTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 30);
    private final ObjectMapper objectMapper = new ObjectMapper();

    private ResumeDraftResponse map(String json) throws Exception {
        return ResumeDraftMapper.map(objectMapper.readTree(json), TODAY);
    }

    @Test
    void cleansProfileContactsAndDates() throws Exception {
        var profile = map("""
                {"profile":{"fullName":"  BÙI  DUY TÙNG ","headline":"Java Back-End Developer",
                  "email":"mailto:tungbd2004@gmail.com","phone":"036.260.5011","dateOfBirth":"11/02/2004",
                  "locationText":"Hà Nội","summary":"- Ngắn hạn\\n   - Dài hạn"}}""").getProfile();

        assertThat(profile.getFullName()).isEqualTo("BÙI DUY TÙNG");
        assertThat(profile.getEmail()).isEqualTo("tungbd2004@gmail.com");
        assertThat(profile.getPhone()).isEqualTo("0362605011");
        assertThat(profile.getDateOfBirth()).isEqualTo("2004-02-11");
        assertThat(profile.getSummary()).isEqualTo("- Ngắn hạn\n- Dài hạn");
        assertThat(profile.getAvatarFileId()).isNull();
    }

    @Test
    void dropsContactsAndBirthDateTheSaveWouldReject() throws Exception {
        var profile = map("""
                {"profile":{"email":"not an email","phone":"call me","dateOfBirth":"2030-01-01"}}""").getProfile();

        assertThat(profile.getEmail()).isNull();
        assertThat(profile.getPhone()).isNull();
        assertThat(profile.getDateOfBirth()).isNull();
    }

    @Test
    void currentWinsOverEndDateAndEndBeforeStartIsDropped() throws Exception {
        var draft = map("""
                {"experiences":[
                  {"companyName":"Techmely Team","position":"Backend Developer","startDate":"11/12/2024","endDate":"2025","current":true},
                  {"companyName":"Nexus FrontierTech","position":"Intern","startDate":"2025-05","endDate":"2024-01"},
                  {"companyName":"","position":"No company"}
                ]}""");

        assertThat(draft.getExperiences()).hasSize(2);
        var first = draft.getExperiences().get(0);
        assertThat(first.getStartDate()).isEqualTo("2024-12-11");
        assertThat(first.getEndDate()).isNull();
        assertThat(first.getCurrent()).isTrue();
        assertThat(draft.getExperiences().get(1).getStartDate()).isEqualTo("2025-05");
        assertThat(draft.getExperiences().get(1).getEndDate()).isNull();
    }

    @Test
    void readsGpaOnlyOnAFourOrTenScale() throws Exception {
        var educations = map("""
                {"educations":[
                  {"schoolName":"PTIT","gpa":"3,2","startDate":"2022","current":true},
                  {"schoolName":"A","gpa":85,"gpaScale":100},
                  {"schoolName":"B","gpa":8.1}
                ]}""").getEducations();

        assertThat(educations.get(0).getGpa()).isEqualByComparingTo("3.2");
        assertThat(educations.get(0).getGpaScale()).isEqualByComparingTo(BigDecimal.valueOf(4));
        assertThat(educations.get(1).getGpa()).isNull();
        assertThat(educations.get(1).getGpaScale()).isNull();
        assertThat(educations.get(2).getGpaScale()).isEqualByComparingTo(BigDecimal.TEN);
    }

    @Test
    void splitsAndDeduplicatesSkills() throws Exception {
        var skills = map("""
                {"skills":["Java", "Docker, Redis", {"name":"java"}, "• MinIO", ""]}""").getSkills();

        assertThat(skills).extracting(ResumeSkillDto::getName).containsExactly("Java", "Docker", "Redis", "MinIO");
    }

    @Test
    void keepsASoftSkillSentenceWithACommaWhole() throws Exception {
        var skills = map("""
                {"skills":["Khả năng thuyết trình tốt, có thể giao tiếp trước đám đông",
                           "• Spring Boot, Spring Security\\n• Word, Excel, Power Point"]}""").getSkills();

        assertThat(skills).extracting(ResumeSkillDto::getName).containsExactly(
                "Khả năng thuyết trình tốt, có thể giao tiếp trước đám đông",
                "Spring Boot", "Spring Security", "Word", "Excel", "Power Point");
    }

    @Test
    void repairsLinksAndDropsInvalidOnes() throws Exception {
        var draft = map("""
                {"links":[{"url":"github.com/tungbd2004"},{"label":"Web","url":"not a link"},
                          {"url":"https://github.com/tungbd2004"}],
                 "projects":[{"name":"Book Shop API","url":"https://github.com/tungbd2004/Book-shop- backend",
                              "description":["Spring Security, JWT","- Swagger"]}]}""");

        assertThat(draft.getLinks()).hasSize(1);
        assertThat(draft.getLinks().get(0).getLabel()).isEqualTo("GitHub");
        assertThat(draft.getLinks().get(0).getUrl()).isEqualTo("https://github.com/tungbd2004");
        assertThat(draft.getProjects().get(0).getUrl()).isEqualTo("https://github.com/tungbd2004/Book-shop-backend");
        assertThat(draft.getProjects().get(0).getDescription()).isEqualTo("- Spring Security, JWT\n- Swagger");
    }

    @Test
    void keepsOnlyGenericSectionsMergingRepeatedCodes() throws Exception {
        var groups = map("""
                {"sectionItems":[
                  {"sectionCode":"AWARD","items":[{"title":"Giải nhất"}]},
                  {"sectionCode":"SKILL","items":[{"title":"Java"}]},
                  {"sectionCode":"UNKNOWN","items":[{"title":"x"}]},
                  {"sectionCode":"AWARD","items":[{"title":"Giải nhì"},{"title":""}]},
                  {"sectionCode":"INTEREST","items":[]}
                ]}""").getSectionItems();

        assertThat(groups).extracting(ResumeSectionGroupDto::getSectionCode).containsExactly("AWARD");
        assertThat(groups.get(0).getItems()).hasSize(2);
    }

    @Test
    void cutsLongTextAndToleratesMissingSections() throws Exception {
        var draft = map("{\"profile\":{\"headline\":\"" + "x".repeat(300) + "\"},\"skills\":null}");

        assertThat(draft.getProfile().getHeadline()).hasSize(150);
        assertThat(draft.getSkills()).isEmpty();
        assertThat(draft.getExperiences()).isEmpty();
        assertThat(draft.getLinks()).isEmpty();
    }

    @Test
    void readsPartialDatesInCommonCvFormats() throws Exception {
        assertThat(ResumeDraftMapper.partialDate(objectMapper.readTree("\"05/2025\""))).isEqualTo("2025-05");
        assertThat(ResumeDraftMapper.partialDate(objectMapper.readTree("\"2025-5\""))).isEqualTo("2025-05");
        assertThat(ResumeDraftMapper.partialDate(objectMapper.readTree("\"2022\""))).isEqualTo("2022");
        assertThat(ResumeDraftMapper.partialDate(objectMapper.readTree("\"31/02/2024\""))).isNull();
        assertThat(ResumeDraftMapper.partialDate(objectMapper.readTree("\"Hiện tại\""))).isNull();
    }
}
