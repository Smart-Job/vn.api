package org.backend.agent.llm.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

import java.util.List;
import java.util.Map;

/**
 * Body generateContent của Gemini; wrapper nhận đúng định dạng này.
 * model: wrapper đổi model theo trường này; null thì không gửi và wrapper dùng model mặc định.
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record GenerateContentRequest(String model, LlmContent systemInstruction, List<LlmContent> contents, List<Tool> tools,
                                     ToolConfig toolConfig, GenerationConfig generationConfig) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Tool(List<FunctionDeclaration> functionDeclarations) {
    }

    /** parameters là JSON Schema (OpenAPI subset): type, properties, required, enum, description. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record FunctionDeclaration(String name, String description, Map<String, Object> parameters) {
    }

    public record ToolConfig(FunctionCallingConfig functionCallingConfig) {

        public static ToolConfig of(FunctionCallingMode mode) {
            return new ToolConfig(new FunctionCallingConfig(mode, null));
        }
    }

    /** allowedFunctionNames chỉ dùng với mode ANY. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record FunctionCallingConfig(FunctionCallingMode mode, List<String> allowedFunctionNames) {
    }

    /** AUTO: model tự chọn trả lời hay gọi hàm. ANY: bắt buộc gọi hàm. NONE: không gọi hàm. */
    public enum FunctionCallingMode {
        AUTO, ANY, NONE
    }

    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record GenerationConfig(Double temperature, Integer maxOutputTokens, ThinkingConfig thinkingConfig) {
    }

    /** thinkingLevel: minimal / low / medium / high. Mức thấp giảm mạnh độ trễ khi chỉ cần chọn hàm. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ThinkingConfig(String thinkingLevel, Boolean includeThoughts) {
    }
}
