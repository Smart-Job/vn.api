package org.backend.agent.llm.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record GenerateContentResponse(List<Candidate> candidates, UsageMetadata usageMetadata, String modelVersion,
                                      String responseId) {

    /** Ứng viên đầu tiên có nội dung; generateContent mặc định chỉ trả một. */
    public Candidate firstCandidate() {
        return candidates == null ? null : candidates.stream()
                .filter(candidate -> candidate.content() != null).findFirst().orElse(null);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Candidate(LlmContent content, String finishReason, String finishMessage, Integer index) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UsageMetadata(Integer promptTokenCount, Integer candidatesTokenCount, Integer thoughtsTokenCount,
                                Integer totalTokenCount) {
    }
}
