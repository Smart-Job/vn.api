package org.backend.home.service.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.agent.config.LlmProperties;
import org.backend.agent.llm.LlmClient;
import org.backend.agent.llm.dto.GenerateContentRequest;
import org.backend.agent.llm.LlmException;
import org.backend.agent.llm.dto.GenerateContentResponse;
import org.backend.agent.llm.dto.LlmContent;
import org.backend.home.config.HomeAiProperties;
import org.junit.jupiter.api.Test;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiJobMatcherTest {

    private static final JobMatchDocuments.CandidateDoc CANDIDATE = new JobMatchDocuments.CandidateDoc("Vietnamese",
            "CV Java", "Java Backend", null, "Hà Nội", 3.0, List.of("Java"), List.of(), List.of(), List.of(),
            List.of(), List.of(), List.of(), List.of());
    private static final List<JobMatchDocuments.PostDoc> POSTS = List.of(post(1L), post(2L));

    private final LlmClient llmClient = mock(LlmClient.class);
    private final AiJobMatcher matcher = new AiJobMatcher(llmClient, configured(), new HomeAiProperties(),
            new ObjectMapper(), new ConcurrentMapCacheManager());

    @Test
    void parsesFencedAnswerDroppingUnknownAndRepeatedPostsAndClampingScores() {
        var ranking = matcher.parse("""
                ```json
                {"results":[
                  {"postId":1,"score":130,"reason":" Khớp Java ","matchedSkills":["Java",""],"missingSkills":["Kafka"]},
                  {"postId":1,"score":10},
                  {"postId":99,"score":90},
                  {"postId":"2","score":-5}
                ]}
                ```""", Set.of(1L, 2L));

        assertThat(ranking.matches()).extracting(AiJobMatch::postId).containsExactly(1L, 2L);
        AiJobMatch first = ranking.matches().get(0);
        assertThat(first.score()).isEqualTo(100);
        assertThat(first.reason()).isEqualTo("Khớp Java");
        assertThat(first.matchedSkills()).containsExactly("Java");
        assertThat(first.missingSkills()).containsExactly("Kafka");
        assertThat(ranking.matches().get(1).score()).isZero();
    }

    @Test
    void answerWithoutUsableResultIsRejected() {
        assertThatThrownBy(() -> matcher.parse("{\"results\":[{\"postId\":7,\"score\":50}]}", Set.of(1L)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> matcher.parse("Xin lỗi, tôi không thể", Set.of(1L)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rankCachesTheAnswerForTheSameInput() {
        when(llmClient.generate(any())).thenReturn(answer("""
                {"results":[{"postId":2,"score":88,"reason":"ok"},{"postId":1,"score":40}]}"""));

        var first = matcher.rank(CANDIDATE, POSTS);
        var second = matcher.rank(CANDIDATE, POSTS);

        assertThat(first).isPresent();
        assertThat(first.get().get(2L).score()).isEqualTo(88);
        assertThat(second.get()).isEqualTo(first.get());
        verify(llmClient, times(1)).generate(any());
    }

    @Test
    void chosenModelIsSentAndCachedSeparately() {
        when(llmClient.generate(any())).thenReturn(answer("""
                {"results":[{"postId":2,"score":88}]}"""));
        var requests = org.mockito.ArgumentCaptor.forClass(GenerateContentRequest.class);

        matcher.rank(CANDIDATE, POSTS);
        matcher.rank(CANDIDATE, POSTS, "gemini-3.5-flash-lite");
        matcher.rank(CANDIDATE, POSTS, "gemini-3.5-flash-lite");

        verify(llmClient, times(2)).generate(requests.capture());
        assertThat(requests.getAllValues().get(0).model()).isNull();
        assertThat(requests.getAllValues().get(1).model()).isEqualTo("gemini-3.5-flash-lite");
    }

    @Test
    void failingModelGivesEmptyResult() {
        when(llmClient.generate(any())).thenThrow(new LlmException("down"));

        assertThat(matcher.rank(CANDIDATE, POSTS)).isEmpty();
    }

    @Test
    void notConfiguredSkipsTheModel() {
        var unconfigured = new AiJobMatcher(llmClient, new LlmProperties(), new HomeAiProperties(),
                new ObjectMapper(), new ConcurrentMapCacheManager());

        assertThat(unconfigured.isAvailable()).isFalse();
        assertThat(unconfigured.rank(CANDIDATE, POSTS)).isEmpty();
        verify(llmClient, times(0)).generate(any());
    }

    private static LlmProperties configured() {
        LlmProperties properties = new LlmProperties();
        properties.setBaseUrl("http://llm.local");
        properties.setApiKey("key");
        return properties;
    }

    private static GenerateContentResponse answer(String text) {
        return new GenerateContentResponse(List.of(new GenerateContentResponse.Candidate(
                new LlmContent(LlmContent.ROLE_MODEL, List.of(LlmContent.Part.text(text))), "STOP", null, 0)),
                null, null, null);
    }

    private static JobMatchDocuments.PostDoc post(Long id) {
        return new JobMatchDocuments.PostDoc(id, "Java Developer", "Acme", null, null, 2, 4, "ONSITE", "FULL_TIME",
                1, List.of("Java"), List.of(), null, "Hà Nội", null, null, null);
    }
}
