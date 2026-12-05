package org.backend.agent.llm.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * error: wrapper trả HTTP 200 kèm lỗi của Gemini ({"error":{code,message,status}}) thay vì mã lỗi HTTP.
 * promptFeedback.blockReason: prompt bị bộ lọc chặn nên không có candidate.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GenerateContentResponse(List<Candidate> candidates, UsageMetadata usageMetadata, String modelVersion,
                                      String responseId, ApiError error, PromptFeedback promptFeedback) {

    public GenerateContentResponse(List<Candidate> candidates, UsageMetadata usageMetadata, String modelVersion,
                                   String responseId) {
        this(candidates, usageMetadata, modelVersion, responseId, null, null);
    }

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

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ApiError(Integer code, String message, String status) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PromptFeedback(String blockReason, String blockReasonMessage) {
    }

    /** Vì sao không có candidate dùng được, để ghi log thay cho câu chung chung. */
    public String failureReason() {
        if (error != null) {
            return "LLM error " + error.code() + " " + error.status() + ": " + error.message();
        }
        if (promptFeedback != null && promptFeedback.blockReason() != null) {
            return "LLM blocked the prompt: " + promptFeedback.blockReason()
                    + (promptFeedback.blockReasonMessage() == null ? "" : " " + promptFeedback.blockReasonMessage());
        }
        if (candidates != null && !candidates.isEmpty()) {
            return "LLM returned no content, finishReason=" + candidates.get(0).finishReason();
        }
        return "LLM returned no candidate";
    }
}
