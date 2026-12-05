package org.backend.agent.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.agent.llm.dto.ChatMessage;
import org.backend.agent.llm.dto.ChatTextRequest;
import org.backend.agent.llm.dto.ChatTextResponse;
import org.backend.agent.llm.dto.GenerateContentRequest;
import org.backend.agent.llm.dto.GenerateContentRequest.FunctionCallingMode;
import org.backend.agent.llm.dto.GenerateContentRequest.FunctionDeclaration;
import org.backend.agent.llm.dto.GenerateContentRequest.Tool;
import org.backend.agent.llm.dto.GenerateContentRequest.ToolConfig;
import org.backend.agent.llm.dto.GenerateContentResponse;
import org.backend.agent.llm.dto.LlmContent;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LlmDtoContractTest {
    private static final ObjectMapper JSON = new ObjectMapper();

    // Rút gọn từ response thật của wrapper (gemini-3.8-flash, mode ANY).
    private static final String FUNCTION_CALL_RESPONSE = """
            {"candidates":[{"content":{"parts":[{"functionCall":{"name":"get_campaign_customer_id",
            "args":{"customer_id":"1234"},"id":"call_104691"},"thoughtSignature":"EuiOAQ=="}],"role":"model"},
            "finishReason":"STOP","index":0,"finishMessage":"Model generated function call(s)."}],
            "usageMetadata":{"promptTokenCount":870,"candidatesTokenCount":25,"totalTokenCount":5510,
            "promptTokensDetails":[{"modality":"TEXT","tokenCount":870}],"thoughtsTokenCount":4615,
            "serviceTier":"standard"},"modelVersion":"gemini-3.8-flash","responseId":"sr3iav6FKuON1e8P2tWF2A0"}
            """;

    @Test
    void requestUsesGeminiFieldNamesAndSkipsNulls() {
        GenerateContentRequest request = GenerateContentRequest.builder()
                .systemInstruction(LlmContent.systemText("system"))
                .contents(List.of(LlmContent.userText("hello")))
                .tools(List.of(new Tool(List.of(new FunctionDeclaration("get_x", "desc",
                        Map.of("type", "object"))))))
                .toolConfig(ToolConfig.of(FunctionCallingMode.ANY))
                .build();

        JsonNode json = JSON.valueToTree(request);

        assertEquals("system", json.at("/systemInstruction/parts/0/text").asText());
        assertFalse(json.path("systemInstruction").has("role"));
        assertEquals("user", json.at("/contents/0/role").asText());
        assertEquals("get_x", json.at("/tools/0/functionDeclarations/0/name").asText());
        assertEquals("ANY", json.at("/toolConfig/functionCallingConfig/mode").asText());
        assertFalse(json.has("generationConfig"));
        assertFalse(json.at("/contents/0/parts/0").has("functionCall"));
    }

    @Test
    void parsesFunctionCallAndKeepsThoughtSignature() throws Exception {
        GenerateContentResponse response = JSON.readValue(FUNCTION_CALL_RESPONSE, GenerateContentResponse.class);

        LlmContent content = response.firstCandidate().content();
        LlmContent.FunctionCall call = content.functionCalls().get(0);
        assertEquals("call_104691", call.id());
        assertEquals("get_campaign_customer_id", call.name());
        assertEquals(Map.of("customer_id", "1234"), call.args());
        assertNull(content.text());
        assertEquals(4615, response.usageMetadata().thoughtsTokenCount());

        // Lượt model gửi lại phải còn nguyên thoughtSignature.
        JsonNode echoed = JSON.valueToTree(content);
        assertEquals("EuiOAQ==", echoed.at("/parts/0/thoughtSignature").asText());
        assertEquals("model", echoed.path("role").asText());
    }

    @Test
    void chatTextUsesSnakeCaseAndReadsWrapperEnvelope() throws Exception {
        JsonNode json = JSON.valueToTree(new ChatTextRequest("hỏi", "system", 1000,
                List.of(new ChatMessage("assistant", "đáp"))));

        assertEquals("hỏi", json.path("user_prompt").asText());
        assertEquals("system", json.path("system_prompt").asText());
        assertEquals(1000, json.path("max_token").asInt());
        assertEquals("assistant", json.at("/chat_history/0/role").asText());

        var response = JSON.readValue("""
                {"response_code":0,"key_message":"common.success","message":"Thành công","data":"Xin chào!",
                 "timestamp":"2026-10-23T16:54:49.159284+07:00","path":"/api/core-ai/chat/text"}
                """, ChatTextResponse.class);
        assertEquals("Xin chào!", response.data());
        assertTrue(response.isSuccess());
    }

    @Test
    void wrapperErrorInsideHttp200IsReadWithItsReason() throws Exception {
        // Response thật của wrapper khi Gemini từ chối tham số: HTTP 200, không có candidates.
        GenerateContentResponse response = JSON.readValue("""
                {"error":{"code":400,"message":"Thinking level MINIMAL is not supported for this model.",
                 "status":"INVALID_ARGUMENT"}}
                """, GenerateContentResponse.class);

        assertNull(response.firstCandidate());
        assertEquals("LLM error 400 INVALID_ARGUMENT: Thinking level MINIMAL is not supported for this model.",
                response.failureReason());

        GenerateContentResponse blocked = JSON.readValue("""
                {"promptFeedback":{"blockReason":"SAFETY"}}
                """, GenerateContentResponse.class);
        assertEquals("LLM blocked the prompt: SAFETY", blocked.failureReason());
    }

    @Test
    void modelIsSentOnlyWhenSet() {
        GenerateContentRequest request = GenerateContentRequest.builder()
                .contents(List.of(LlmContent.userText("hi"))).build();
        assertFalse(JSON.valueToTree(request).has("model"));
        GenerateContentRequest withModel = GenerateContentRequest.builder().model("gemini-3.5-flash-lite")
                .contents(List.of(LlmContent.userText("hi"))).build();
        assertEquals("gemini-3.5-flash-lite", JSON.valueToTree(withModel).path("model").asText());
    }

    @Test
    void textSkipsThoughtParts() {
        LlmContent content = new LlmContent(LlmContent.ROLE_MODEL, List.of(
                new LlmContent.Part("thinking...", true, null, null, null),
                LlmContent.Part.text("Xin chào")));

        assertEquals("Xin chào", content.text());
    }
}
