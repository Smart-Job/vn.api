package org.backend.agent.tool.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.agent.enums.AgentActionType;
import org.backend.agent.tool.AgentContext;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.resume.dto.response.ResumeDetailResponse;
import org.backend.resume.service.ResumeService;
import org.backend.resume.service.parse.ResumeDraft;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CreateResumeToolTest {

    private final ResumeService resumes = mock(ResumeService.class);
    private final CreateResumeTool tool = new CreateResumeTool(resumes, new ObjectMapper());

    @Test
    void createsWithChosenTemplateAndCleansModelValues() {
        when(resumes.createFromDescription(any(), any(), eq(5L)))
                .thenReturn(ResumeDetailResponse.builder().id(12L).title("CV Backend").build());
        AgentContext context = new AgentContext(null, 5L);

        tool.execute(Map.of("title", "CV Backend",
                "profile", Map.of("fullName", "Nguyễn Văn A", "headline", "Backend Developer", "email", "không-phải-email"),
                "experiences", List.of(Map.of("companyName", "FPT", "position", "Dev", "startDate", "05/2023", "current", true),
                        Map.of("position", "Không có công ty")),
                "skills", List.of("Java", "java", "Spring Boot")), context);

        ArgumentCaptor<ResumeDraft> draft = ArgumentCaptor.forClass(ResumeDraft.class);
        verify(resumes).createFromDescription(eq("CV Backend"), draft.capture(), eq(5L));
        assertNull(draft.getValue().getProfile().getEmail());
        assertEquals(1, draft.getValue().getExperiences().size());
        assertEquals("2023-05", draft.getValue().getExperiences().get(0).getStartDate());
        assertEquals(2, draft.getValue().getSkills().size());
        assertEquals(AgentActionType.RESUME_CREATED, context.action().type());
        assertEquals(12L, context.action().resumeId());
        assertFalse(context.resumeStatus().contains("no position"));
    }

    @Test
    void nameOnlyIsNotEnoughToCreate() {
        AgentContext context = new AgentContext(null, 5L);

        tool.execute(Map.of("profile", Map.of("fullName", "Nguyễn Văn A", "phone", "0912345678")), context);

        verify(resumes, never()).createFromDescription(any(), any(), any());
        assertNull(context.action());
        assertTrue(context.resumeStatus().startsWith("Not created"));
    }

    @Test
    void titleFallsBackToHeadlineAndMissingPositionIsReported() {
        when(resumes.createFromDescription(any(), any(), eq(5L)))
                .thenReturn(ResumeDetailResponse.builder().id(12L).title("CV Tester").build());
        AgentContext context = new AgentContext(null, 5L);

        tool.execute(Map.of("profile", Map.of("headline", "Tester"),
                "experiences", List.of(Map.of("companyName", "FPT"))), context);

        verify(resumes).createFromDescription(eq("CV Tester"), any(), eq(5L));
        assertTrue(context.resumeStatus().contains("no position"));
    }

    @Test
    void saveFailureIsReportedNotThrown() {
        when(resumes.createFromDescription(any(), any(), eq(5L)))
                .thenThrow(new BadRequestException(ErrorMessage.RESUME_LIMIT_EXCEEDED));
        AgentContext context = new AgentContext(null, 5L);

        tool.execute(Map.of("skills", List.of("Java")), context);

        assertNull(context.action());
        assertTrue(context.resumeStatus().startsWith("Not created"));
    }

    @Test
    void offeredOnlyAfterTemplateIsChosen() {
        assertFalse(tool.isAvailable(new AgentContext(null)));
        assertTrue(tool.isAvailable(new AgentContext(null, 5L)));
    }
}
