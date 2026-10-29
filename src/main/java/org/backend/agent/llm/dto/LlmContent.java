package org.backend.agent.llm.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Một lượt hội thoại. role: "user" (cả câu hỏi lẫn functionResponse) hoặc "model".
 * Lượt model phải gửi lại nguyên văn, kể cả thoughtSignature, nếu không lượt gọi hàm kế tiếp bị từ chối.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public record LlmContent(String role, List<Part> parts) {

    public static final String ROLE_USER = "user";
    public static final String ROLE_MODEL = "model";

    public static LlmContent userText(String text) {
        return new LlmContent(ROLE_USER, List.of(Part.text(text)));
    }

    public static LlmContent systemText(String text) {
        return new LlmContent(null, List.of(Part.text(text)));
    }

    public static LlmContent functionResponses(List<FunctionResponse> responses) {
        return new LlmContent(ROLE_USER, responses.stream().map(Part::functionResponse).toList());
    }

    public List<FunctionCall> functionCalls() {
        return parts == null ? List.of() : parts.stream()
                .map(Part::functionCall).filter(Objects::nonNull).toList();
    }

    /** Ghép các part văn bản, bỏ phần suy nghĩ của model. */
    public String text() {
        if (parts == null) {
            return null;
        }
        String text = parts.stream()
                .filter(part -> part.text() != null && !Boolean.TRUE.equals(part.thought()))
                .map(Part::text).reduce("", String::concat);
        return text.isEmpty() ? null : text;
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Part(String text, Boolean thought, FunctionCall functionCall,
                       FunctionResponse functionResponse, String thoughtSignature) {

        public static Part text(String text) {
            return new Part(text, null, null, null, null);
        }

        public static Part functionResponse(FunctionResponse response) {
            return new Part(null, null, null, response, null);
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record FunctionCall(String id, String name, Map<String, Object> args) {
    }

    /** id và name lấy từ FunctionCall tương ứng; response là object JSON bất kỳ. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record FunctionResponse(String id, String name, Map<String, Object> response) {
    }
}
