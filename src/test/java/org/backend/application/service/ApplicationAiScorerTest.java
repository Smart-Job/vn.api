package org.backend.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.agent.config.LlmProperties;
import org.backend.agent.llm.LlmClient;
import org.backend.agent.llm.dto.GenerateContentRequest;
import org.backend.agent.llm.dto.GenerateContentResponse;
import org.backend.agent.llm.dto.LlmContent;
import org.backend.application.config.ApplicationAiProperties;
import org.backend.application.dto.response.ApplicationAiAssessmentResponse;
import org.backend.application.entity.Application;
import org.backend.application.entity.ApplicationAiAssessment;
import org.backend.application.enums.ApplicationAiStatus;
import org.backend.application.repository.ApplicationAiAssessmentRepository;
import org.backend.application.repository.ApplicationRepository;
import org.backend.company.entity.Company;
import org.backend.lookup.repository.LookupValueRepository;
import org.backend.post.entity.EmployerPost;
import org.backend.resume.dto.ResumeProfileDto;
import org.backend.resume.dto.ResumeSnapshot;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ApplicationAiScorerTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void parsesFencedAnswerAndKeepsRecruiterNote() {
        var result = ApplicationAiScorer.parse("```json\n{\"score\":82,\"note\":\"Có Java; chưa thấy AWS.\",\"reviews\":[]}\n```", mapper, List.of());
        assertEquals(82, result.score());
        assertEquals("Có Java; chưa thấy AWS.", result.note());
    }

    @Test
    void rejectsMissingOrOutOfRangeScore() {
        assertThrows(IllegalArgumentException.class,
                () -> ApplicationAiScorer.parse("{\"score\":101,\"note\":\"X\",\"reviews\":[]}", mapper, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> ApplicationAiScorer.parse("{\"score\":\"80\",\"note\":\"X\",\"reviews\":[]}", mapper, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> ApplicationAiScorer.parse("{\"score\":80,\"note\":\"\",\"reviews\":[]}", mapper, List.of()));
    }

    @Test
    void requiresSpecificReviewForEveryRequestedCvItem() {
        var refs = List.of(new ApplicationAiCvDocument.ItemRef("skills:0", "SKILL", "Java"));
        assertThrows(IllegalArgumentException.class,
                () -> ApplicationAiScorer.parse("{\"score\":80,\"note\":\"X\",\"reviews\":[]}", mapper, refs));
        var result = ApplicationAiScorer.parse("""
                {"score":80,"note":"Phù hợp Java","reviews":[{"key":"skills:0","score":90,
                "strengths":"Có Java và dự án backend.","gaps":"Chưa thể hiện Spring Security.",
                "suggestion":"Hỏi ứng viên về phân quyền trong dự án."}]}
                """, mapper, refs);
        assertEquals("SKILL", result.reviews().getFirst().section());
        assertEquals("Java", result.reviews().getFirst().title());
        assertEquals("Chưa thể hiện Spring Security.", result.reviews().getFirst().gaps());
    }

    @Test
    void scoresSubmittedSnapshotWithoutContactDetails() throws Exception {
        var applications = mock(ApplicationRepository.class);
        var assessments = mock(ApplicationAiAssessmentRepository.class);
        var llm = mock(LlmClient.class);
        var transactions = mock(PlatformTransactionManager.class);
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        var llmProperties = new LlmProperties();
        llmProperties.setBaseUrl("http://localhost");
        llmProperties.setApiKey("test");
        ResumeSnapshot snapshot = ResumeSnapshot.builder()
                .profile(new ResumeProfileDto("Private Name", "Java developer", null,
                        "private@example.com", "0900000000", "2000-01-01", "Female", "Hà Nội",
                        "Private street", "Spring Boot experience"))
                .build();
        String snapshotJson = mapper.writeValueAsString(snapshot);
        String hash = ApplicationAiScorer.hash(snapshotJson);
        when(applications.findWithPostById(9L)).thenReturn(Optional.of(Application.builder()
                .id(9L).resumeSnapshot(snapshotJson)
                .post(EmployerPost.builder().title("Backend Java")
                        .company(Company.builder().name("Acme").market("Fintech").build()).build())
                .build()));
        when(assessments.findById(9L)).thenReturn(Optional.of(ApplicationAiAssessment.builder()
                .applicationId(9L).resumeHash(hash).requestId("request-1")
                .status(ApplicationAiStatus.PENDING).build()));
        when(llm.generate(any())).thenReturn(new GenerateContentResponse(List.of(
                new GenerateContentResponse.Candidate(LlmContent.userText("""
                        {"score":81,"note":"Hợp Java","reviews":[
                        {"key":"profile:headline","score":80,"strengths":"Đúng vai trò Java.",
                         "gaps":"Chưa nêu cấp bậc.","suggestion":"Hỏi về phạm vi công việc."},
                        {"key":"profile:summary","score":82,"strengths":"Có kinh nghiệm Spring Boot.",
                         "gaps":"Chưa nêu kết quả định lượng.","suggestion":"Hỏi về dự án cụ thể."}]}
                        """),
                        null, null, 0)), null, null, null));

        new ApplicationAiScorer(applications, assessments, mock(LookupValueRepository.class), llm,
                llmProperties, new ApplicationAiProperties(), mapper, transactions).score(9L);

        ArgumentCaptor<GenerateContentRequest> request = ArgumentCaptor.forClass(GenerateContentRequest.class);
        verify(llm).generate(request.capture());
        String sent = request.getValue().contents().getFirst().text();
        assertTrue(sent.contains("Backend Java"));
        assertTrue(sent.contains("Fintech"));
        assertTrue(sent.contains("Spring Boot experience"));
        assertFalse(sent.contains("Private Name"));
        assertFalse(sent.contains("private@example.com"));
        assertFalse(sent.contains("Private street"));
        assertTrue(sent.contains("profile:headline"));
        ArgumentCaptor<String> savedReviews = ArgumentCaptor.forClass(String.class);
        verify(assessments).finish(eq(9L), eq(hash), eq("request-1"), eq(ApplicationAiStatus.COMPLETED),
                eq(81), eq("Hợp Java"), savedReviews.capture(), any(), eq(ApplicationAiStatus.PENDING));
        var saved = ApplicationAiAssessment.builder().status(ApplicationAiStatus.COMPLETED)
                .score(81).note("Hợp Java").reviewsJson(savedReviews.getValue()).build();
        assertEquals(2, ApplicationAiAssessmentResponse.from(saved, true).reviews().size());
        assertNull(ApplicationAiAssessmentResponse.from(saved, false).reviews());
    }
}
