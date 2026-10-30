package org.backend.home.service.impl;

import org.backend.home.repository.HomeQueryRepository.RankedPost;
import org.backend.home.service.JobMatchScorer;
import org.backend.home.service.ai.AiJobMatch;
import org.backend.post.dto.response.EmployerPostResponse;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class HomeAiBlendTest {

    private static final HomeServiceImpl.ScoredJob JOB = new HomeServiceImpl.ScoredJob(
            EmployerPostResponse.builder().id(8L).build(), new RankedPost(8L, true, false),
            new JobMatchScorer.Result(50, List.of("Java", "Docker")));

    @Test
    void blendsScoresAndMergesSkillsWithoutDuplicates() {
        var verdict = new AiJobMatch(8L, 90, "Khớp Java", List.of("java", "Kafka"), List.of("AWS"));

        var card = HomeServiceImpl.blend(JOB, verdict, 0.6);

        // 0.4 * 50 + 0.6 * 90
        assertThat(card.matchScore()).isEqualTo(74);
        assertThat(card.ruleScore()).isEqualTo(50);
        assertThat(card.aiScore()).isEqualTo(90);
        assertThat(card.matchedSkills()).containsExactly("Java", "Docker", "Kafka");
        assertThat(card.missingSkills()).containsExactly("AWS");
        assertThat(card.matchReason()).isEqualTo("Khớp Java");
        assertThat(card.featured()).isTrue();
    }

    @Test
    void postSkippedByTheModelKeepsItsRuleScore() {
        var card = HomeServiceImpl.blend(JOB, null, 0.6);

        assertThat(card.matchScore()).isEqualTo(50);
        assertThat(card.aiScore()).isNull();
        assertThat(card.matchReason()).isNull();
    }
}
