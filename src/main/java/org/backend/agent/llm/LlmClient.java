package org.backend.agent.llm;

import lombok.extern.slf4j.Slf4j;
import org.backend.agent.config.LlmProperties;
import org.backend.agent.llm.dto.ChatTextRequest;
import org.backend.agent.llm.dto.ChatTextResponse;
import org.backend.agent.llm.dto.GenerateContentRequest;
import org.backend.agent.llm.dto.GenerateContentResponse;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Gọi wrapper Gemini (generateContent). Mọi lỗi được ném {@link LlmException}, không trả null.
 */
@Slf4j
@Component
public class LlmClient {
    static final String API_KEY_HEADER = "x-goog-api-key";

    private final LlmProperties properties;
    private final RestClient restClient;

    public LlmClient(LlmProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.getTimeout());
        requestFactory.setReadTimeout(properties.getTimeout());
        RestClient.Builder builder = restClientBuilder.clone().requestFactory(requestFactory);
        if (properties.getBaseUrl() != null) {
            builder.baseUrl(properties.getBaseUrl());
        }
        this.restClient = builder.build();
    }

    public GenerateContentResponse generate(GenerateContentRequest request) {
        if (!properties.isConfigured()) throw new LlmException("LLM is not configured");
        long startedAt = System.currentTimeMillis();
        GenerateContentResponse response;
        try {
            response = restClient.post().uri(properties.getGeneratePath())
                    .header(API_KEY_HEADER, properties.getApiKey())
                    .contentType(MediaType.APPLICATION_JSON).body(request)
                    .retrieve().body(GenerateContentResponse.class);
        } catch (RestClientException exception) {
            throw new LlmException("LLM generate failed: " + exception.getMessage(), exception);
        }
        if (response == null) {
            throw new LlmException("LLM returned an empty body");
        }
        // Lỗi của Gemini đến dưới dạng HTTP 200 + "error"; ghi rõ lý do thay vì "no candidate".
        if (response.error() != null || response.firstCandidate() == null) {
            throw new LlmException(response.failureReason());
        }
        if (log.isDebugEnabled() && response.usageMetadata() != null) {
            var usage = response.usageMetadata();
            log.debug("LLM {} (requested {}) took {}ms, tokens prompt={} thoughts={} output={}", response.modelVersion(),
                    request.model() == null ? "default" : request.model(), System.currentTimeMillis() - startedAt, usage.promptTokenCount(), usage.thoughtsTokenCount(),
                    usage.candidatesTokenCount());
        }
        return response;
    }

    /** Sinh câu trả lời văn bản qua wrapper chat/text; trả về nội dung trong data. */
    public String chatText(ChatTextRequest request) {
        if (!StringUtils.hasText(properties.getBaseUrl())) throw new LlmException("LLM is not configured");
        ChatTextResponse response;
        try {
            response = restClient.post().uri(properties.getChatPath())
                    .headers(headers -> {
                        if (StringUtils.hasText(properties.getChatToken())) headers.setBearerAuth(properties.getChatToken());
                    })
                    .contentType(MediaType.APPLICATION_JSON).body(request)
                    .retrieve().body(ChatTextResponse.class);
        } catch (RestClientException exception) {
            throw new LlmException("LLM chat failed: " + exception.getMessage(), exception);
        }
        if (response == null || !response.isSuccess() || !StringUtils.hasText(response.data())) {
            throw new LlmException("LLM chat returned no answer: "
                    + (response == null ? "empty body" : response.responseCode() + " " + response.message()));
        }
        return response.data();
    }
}
