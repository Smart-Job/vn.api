package org.backend.home.service.impl;

import org.backend.home.repository.HomeQueryRepository.RankedPost;
import org.backend.home.service.JobMatchScorer;
import org.backend.home.service.ai.AiJobMatch;
import org.backend.post.dto.response.EmployerPostResponse;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class HomeAiMatchTest {

    private static final HomeServiceImpl.ScoredJob JOB = new HomeServiceImpl.ScoredJob(
            EmployerPostResponse.builder().id(8L).build(), new RankedPost(8L, true),
            new JobMatchScorer.Result(50, List.of("Java", "Docker")));

    @Test
    void usesAiScoreDirectlyAndMergesSkillsWithoutDuplicates() {
        var verdict = new AiJobMatch(8L, 90, "Khớp Java", List.of("java", "Kafka"), List.of("AWS"));

        var card = HomeServiceImpl.matchResponse(JOB, verdict);

        assertThat(card.matchScore()).isEqualTo(90);
        assertThat(card.ruleScore()).isEqualTo(50);
        assertThat(card.aiScore()).isEqualTo(90);
        assertThat(card.matchedSkills()).containsExactly("Java", "Docker", "Kafka");
        assertThat(card.missingSkills()).containsExactly("AWS");
        assertThat(card.matchReason()).isEqualTo("Khớp Java");
        assertThat(card.featured()).isTrue();
    }

    @Test
    void missingAiVerdictDoesNotExposeRuleScoreAsMatchPercentage() {
        var card = HomeServiceImpl.matchResponse(JOB, null);

        assertThat(card.matchScore()).isNull();
        assertThat(card.ruleScore()).isEqualTo(50);
        assertThat(card.aiScore()).isNull();
        assertThat(card.matchReason()).isNull();
    }
}
