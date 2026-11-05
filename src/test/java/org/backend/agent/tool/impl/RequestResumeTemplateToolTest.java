package org.backend.agent.tool.impl;

import org.backend.agent.enums.AgentActionType;
import org.backend.agent.tool.AgentContext;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.resume.service.ResumeService;
import org.backend.user.entity.User;
import org.backend.user.service.UserService;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RequestResumeTemplateToolTest {

    private final UserService users = mock(UserService.class);
    private final ResumeService resumes = mock(ResumeService.class);
    private final RequestResumeTemplateTool tool = new RequestResumeTemplateTool(users, resumes);

    @Test
    void asksFeToShowTemplatesAndCreatesNothing() {
        when(users.findCurrentUserLogin()).thenReturn(Optional.of(User.builder().id(7L).build()));
        AgentContext context = new AgentContext(null);

        tool.execute(Map.of(), context);

        assertEquals(AgentActionType.SELECT_RESUME_TEMPLATE, context.action().type());
        assertTrue(context.resumeStatus().contains("No CV exists yet"));
    }

    @Test
    void guestIsAskedToLogIn() {
        when(users.findCurrentUserLogin()).thenReturn(Optional.empty());
        AgentContext context = new AgentContext(null);

        tool.execute(Map.of(), context);

        assertNull(context.action());
        assertTrue(context.resumeStatus().contains("log in"));
        verify(resumes, never()).ensureCapacity();
    }

    @Test
    void fullAccountIsNotShownTemplates() {
        when(users.findCurrentUserLogin()).thenReturn(Optional.of(User.builder().id(7L).build()));
        doThrow(new BadRequestException(ErrorMessage.RESUME_LIMIT_EXCEEDED)).when(resumes).ensureCapacity();
        AgentContext context = new AgentContext(null);

        tool.execute(Map.of(), context);

        assertNull(context.action());
        assertTrue(context.resumeStatus().contains("maximum number of CVs"));
    }

    @Test
    void notOfferedOnceTemplateIsChosen() {
        assertTrue(tool.isAvailable(new AgentContext(null)));
        assertFalse(tool.isAvailable(new AgentContext(null, 5L)));
    }
}
