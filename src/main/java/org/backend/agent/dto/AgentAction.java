package org.backend.agent.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.backend.agent.enums.AgentActionType;

/** resumeId, resumeTitle: chỉ có với RESUME_CREATED. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AgentAction(AgentActionType type, Long resumeId, String resumeTitle) {

    public static AgentAction selectResumeTemplate() {
        return new AgentAction(AgentActionType.SELECT_RESUME_TEMPLATE, null, null);
    }

    public static AgentAction resumeCreated(Long resumeId, String resumeTitle) {
        return new AgentAction(AgentActionType.RESUME_CREATED, resumeId, resumeTitle);
    }
}
