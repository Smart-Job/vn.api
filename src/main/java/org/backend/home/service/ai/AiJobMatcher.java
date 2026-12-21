package org.backend.home.service.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.backend.agent.config.LlmProperties;
import org.backend.agent.llm.LlmClient;
import org.backend.agent.llm.dto.GenerateContentRequest;
import org.backend.agent.llm.dto.LlmContent;
import org.backend.common.cache.CacheConfig;
import org.backend.home.config.HomeAiProperties;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

/**
 * Asks Gemini (through the agent's {@link LlmClient}) to score a CV against a few posts in one call.
 * Results are cached by a hash of the exact input, so an edited CV or post is scored again. Never throws:
 * any failure, timeout or unusable answer is an empty result; the caller may keep rule-filtered suggestions
 * without displaying a match percentage.
 */
@Slf4j
@Component
public class AiJobMatcher {

    private final LlmClient llmClient;
    private final LlmProperties llmProperties;
    private final HomeAiProperties properties;
    private final ObjectMapper objectMapper;
    private final CacheManager cacheManager;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public AiJobMatcher(LlmClient llmClient, LlmProperties llmProperties, HomeAiProperties properties,
                        ObjectMapper objectMapper, CacheManager cacheManager) {
        this.llmClient = llmClient;
        this.llmProperties = llmProperties;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.cacheManager = cacheManager;
    }

    public boolean isAvailable() {
        return properties.isEnabled() && llmProperties.isConfigured();
    }

    /** Verdicts by post id, only for posts that were sent; empty when the model could not be used. */
    public Optional<Map<Long, AiJobMatch>> rank(JobMatchDocuments.CandidateDoc candidate,
                                                List<JobMatchDocuments.PostDoc> posts) {
        return rank(candidate, posts, null);
    }

    /** {@code model}: model the wrapper should use; blank means its default (the home page path). */
    public Optional<Map<Long, AiJobMatch>> rank(JobMatchDocuments.CandidateDoc candidate,
                                                List<JobMatchDocuments.PostDoc> posts, String model) {
        String chosenModel = StringUtils.hasText(model) ? model.trim() : null;
        if (!isAvailable() || candidate == null || posts.isEmpty()) {
            return Optional.empty();
        }
        String input;
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("candidate", candidate);
            body.put("posts", posts);
            input = objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException exception) {
            log.warn("AI job match: cannot serialize input", exception);
            return Optional.empty();
        }

        // Different models score differently, so a verdict is cached per model.
        String key = sha256((chosenModel == null ? "" : chosenModel + "\n")
                + properties.getSystemInstruction() + "\n" + input);
        Cache cache = cacheManager.getCache(CacheConfig.HOME_AI_MATCH);
        AiJobMatch.Ranking cached = cache == null ? null : cache.get(key, AiJobMatch.Ranking.class);
        if (cached != null) {
            return Optional.of(byPostId(cached));
        }

        Set<Long> sent = posts.stream().map(JobMatchDocuments.PostDoc::postId).collect(Collectors.toSet());
        long startedAt = System.currentTimeMillis();
        try {
            String answer = CompletableFuture.supplyAsync(() -> call(input, chosenModel), executor)
                    .get(properties.getTimeout().toMillis(), TimeUnit.MILLISECONDS);
            AiJobMatch.Ranking ranking = parse(answer, sent);
            if (cache != null) {
                cache.put(key, ranking);
            }
            log.debug("AI job match scored {}/{} posts in {}ms", ranking.matches().size(), posts.size(),
                    System.currentTimeMillis() - startedAt);
            return Optional.of(byPostId(ranking));
        } catch (TimeoutException exception) {
            log.warn("AI job match timed out after {}", properties.getTimeout());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | RuntimeException exception) {
            Throwable cause = exception instanceof ExecutionException && exception.getCause() != null
                    ? exception.getCause() : exception;
            log.warn("AI job match failed: {}", cause.getMessage());
        }
        return Optional.empty();
    }

    private String call(String input, String model) {
        String level = properties.getThinkingLevel();
        GenerateContentRequest request = GenerateContentRequest.builder()
                .model(model)
                .systemInstruction(LlmContent.systemText(properties.getSystemInstruction()))
                .contents(List.of(LlmContent.userText(input)))
                .generationConfig(GenerateContentRequest.GenerationConfig.builder()
                        .temperature(0.0)
                        .maxOutputTokens(properties.getMaxOutputTokens())
                        .thinkingConfig(StringUtils.hasText(level)
                                ? new GenerateContentRequest.ThinkingConfig(level, null) : null)
                        .build())
                .build();
        return llmClient.generate(request).firstCandidate().content().text();
    }

    /**
     * Reads {@code {"results":[{postId, score, reason, matchedSkills, missingSkills}]}}, tolerating a markdown
     * fence or text around it. Unknown or repeated post ids are dropped; scores are clamped to 0..100.
     */
    AiJobMatch.Ranking parse(String answer, Set<Long> sent) {
        if (!StringUtils.hasText(answer)) {
            throw new IllegalStateException("empty answer");
        }
        int start = answer.indexOf('{');
        int end = answer.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new IllegalStateException("answer is not JSON");
        }
        JsonNode results;
        try {
            results = objectMapper.readTree(answer.substring(start, end + 1)).path("results");
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("answer is not JSON: " + exception.getOriginalMessage());
        }
        Map<Long, AiJobMatch> matches = new LinkedHashMap<>();
        for (JsonNode row : results) {
            // The model sometimes quotes numbers; "12" is read as 12.
            Long postId = number(row.path("postId")) == null ? null : number(row.path("postId")).longValue();
            Double score = number(row.path("score"));
            if (postId == null || score == null || !sent.contains(postId) || matches.containsKey(postId)) {
                continue;
            }
            String reason = row.path("reason").asText(null);
            matches.put(postId, new AiJobMatch(postId,
                    (int) Math.max(0, Math.min(100, Math.round(score))),
                    StringUtils.hasText(reason) ? reason.trim() : null,
                    texts(row.path("matchedSkills")), texts(row.path("missingSkills"))));
        }
        if (matches.isEmpty()) {
            throw new IllegalStateException("answer has no usable result");
        }
        return new AiJobMatch.Ranking(List.copyOf(matches.values()));
    }

    private static Double number(JsonNode value) {
        if (value.isNumber()) {
            return value.asDouble();
        }
        if (value.isTextual()) {
            try {
                return Double.valueOf(value.asText().trim());
            } catch (NumberFormatException exception) {
                return null;
            }
        }
        return null;
    }

    private static List<String> texts(JsonNode array) {
        List<String> values = new ArrayList<>();
        for (JsonNode value : array) {
            if (value.isTextual() && StringUtils.hasText(value.asText())) {
                values.add(value.asText().trim());
            }
        }
        return List.copyOf(values);
    }

    private static Map<Long, AiJobMatch> byPostId(AiJobMatch.Ranking ranking) {
        return ranking.matches().stream()
                .collect(Collectors.toMap(AiJobMatch::postId, match -> match, (first, second) -> first));
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }
}
