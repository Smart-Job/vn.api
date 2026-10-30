package org.backend.home.service.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.lookup.dto.response.LookupValueResponse;
import org.backend.post.dto.response.EmployerPostResponse;
import org.backend.resume.dto.ResumeChildrenDto;
import org.backend.resume.dto.ResumeExperienceDto;
import org.backend.resume.dto.ResumeSkillDto;
import org.backend.resume.entity.Resume;
import org.backend.user.enums.Language;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class JobMatchDocumentsTest {

    @Test
    void candidateKeepsTheCvButNotWhoTheCandidateIs() throws Exception {
        Resume resume = Resume.builder().id(3L).title("CV Java").headline("Java Backend").fullName("Nguyễn Văn A")
                .email("a@example.com").phone("0900000000").dateOfBirth(LocalDate.of(2000, 1, 1)).genderText("Nam")
                .locationText("Hà Nội").addressDetail("12 Phố Huế").summary("<p>Thích <b>Spring</b></p>").build();
        ResumeChildrenDto children = new ResumeChildrenDto(List.of(),
                List.of(new ResumeExperienceDto(1L, "Acme", "Backend Developer", "2022-01", null, true,
                        "<ul><li>Viết API</li></ul>")),
                List.of(), List.of(new ResumeSkillDto(1L, "Java"), new ResumeSkillDto(2L, " ")), List.of(), List.of(),
                List.of(), List.of());

        var document = JobMatchDocuments.candidate(resume, children, 2.83, Language.VI, 1500);
        String json = new ObjectMapper().writeValueAsString(document);

        assertThat(document.summary()).isEqualTo("Thích Spring");
        assertThat(document.skills()).containsExactly("Java");
        assertThat(document.totalExperienceYears()).isEqualTo(2.8);
        assertThat(document.experiences().get(0).description()).isEqualTo("Viết API");
        assertThat(json).doesNotContain("Nguyễn Văn A", "a@example.com", "0900000000", "2000-01-01", "Nam\"",
                "12 Phố Huế");
    }

    @Test
    void postResolvesLookupsAndCutsTheDescription() {
        EmployerPostResponse job = EmployerPostResponse.builder().id(8L).title("Java Developer")
                .description("<p>" + "x".repeat(50) + "</p>")
                .skills(List.of(LookupValueResponse.builder().code("JAVA").name("Java").build()))
                .jobPosition(LookupValueResponse.builder().code("JAVA_DEVELOPER").name("Lập trình viên Java").build())
                .build();

        var document = JobMatchDocuments.post(job, 10);

        assertThat(document.requiredSkills()).containsExactly("Java");
        assertThat(document.jobPosition()).isEqualTo("Lập trình viên Java");
        assertThat(document.description()).isEqualTo("x".repeat(10) + "…");
    }
}
