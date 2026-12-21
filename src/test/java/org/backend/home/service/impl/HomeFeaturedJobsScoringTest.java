package org.backend.home.service.impl;

import org.backend.application.repository.ApplicationRepository;
import org.backend.common.security.CurrentUserPrincipal;
import org.backend.home.config.HomeAiProperties;
import org.backend.home.repository.HomeQueryRepository;
import org.backend.home.repository.HomeQueryRepository.RankedPost;
import org.backend.home.service.CandidateProfileResolver;
import org.backend.home.service.JobMatchScorer;
import org.backend.home.service.ai.AiJobMatch;
import org.backend.home.service.ai.AiJobMatcher;
import org.backend.home.service.ai.JobMatchDocuments;
import org.backend.lookup.constant.LookupTypes;
import org.backend.lookup.entity.LookupValue;
import org.backend.lookup.repository.LookupValueRepository;
import org.backend.lookup.service.JobCategoryCatalog;
import org.backend.lookup.service.LookupService;
import org.backend.post.dto.response.EmployerPostResponse;
import org.backend.post.entity.EmployerPost;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.post.service.EmployerPostService;
import org.backend.resume.dto.ResumeChildrenDto;
import org.backend.resume.entity.Resume;
import org.backend.resume.repository.ResumeChildStore;
import org.backend.resume.repository.ResumeRepository;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HomeFeaturedJobsScoringTest {
    private final HomeQueryRepository queries = mock(HomeQueryRepository.class);
    private final LookupValueRepository lookups = mock(LookupValueRepository.class);
    private final EmployerPostRepository posts = mock(EmployerPostRepository.class);
    private final EmployerPostService postService = mock(EmployerPostService.class);
    private final ResumeRepository resumes = mock(ResumeRepository.class);
    private final CandidateProfileResolver profiles = mock(CandidateProfileResolver.class);
    private final ResumeChildStore children = mock(ResumeChildStore.class);
    private final AiJobMatcher matcher = mock(AiJobMatcher.class);
    private final HomeAiProperties aiProperties = new HomeAiProperties();
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final HomeServiceImpl service = new HomeServiceImpl(queries, mock(JobCategoryCatalog.class),
            mock(LookupService.class), lookups, posts, postService, resumes, profiles, children,
            mock(ApplicationRepository.class), matcher, aiProperties, transactions);

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new CurrentUserPrincipal(9L, "test@example.com", "Test", UserRole.JOB_SEEKER, true),
                null, List.of()));
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        Resume resume = Resume.builder().id(7L).title("CV Java")
                .user(User.builder().id(9L).build()).build();
        when(resumes.findByIdAndUser_Id(7L, 9L)).thenReturn(Optional.of(resume));
        when(profiles.resolve(resume)).thenReturn(new CandidateProfileResolver.Profile(7L, "CV Java",
                new JobMatchScorer.Candidate(List.of("Java"), "Java", List.of(), "Hà Nội", 3,
                        Set.of(), Set.of()), Set.of("JAVA")));
        when(children.loadAll(7L)).thenReturn(new ResumeChildrenDto());
        List<RankedPost> ranks = List.of(new RankedPost(1L, false), new RankedPost(2L, false),
                new RankedPost(3L, false));
        when(queries.rankOpenPostsForCandidate(anyCollection(), anyCollection(), anyCollection(), eq(200)))
                .thenReturn(ranks);
        when(queries.rankOpenPosts(50)).thenReturn(ranks);
        when(queries.rankOpenPosts(6)).thenReturn(ranks);
        when(posts.findAllById(any())).thenReturn(List.of(post(1L, "JAVA"), post(2L, "PYTHON"),
                post(3L, "JAVA")));
        when(lookups.findByTypeAndCodeIn(eq(LookupTypes.POST_SKILL), anyCollection())).thenReturn(List.of(
                LookupValue.builder().code("JAVA").name("Java").nameEn("Java").build(),
                LookupValue.builder().code("PYTHON").name("Python").nameEn("Python").build()));
        when(postService.toPublicResponses(anyList())).thenAnswer(invocation ->
                invocation.<List<EmployerPost>>getArgument(0).stream().map(post ->
                        EmployerPostResponse.builder().id(post.getId()).title(post.getTitle()).build()).toList());
        when(matcher.isAvailable()).thenReturn(true);
        when(matcher.rank(any(), anyList(), any())).thenReturn(Optional.empty());
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aiScoreDeterminesPercentageOrderAndThresholdRegardlessOfRuleScore() {
        when(matcher.rank(any(), anyList(), any())).thenReturn(Optional.of(Map.of(
                1L, verdict(1L, 60), 2L, verdict(2L, 85), 3L, verdict(3L, 29))));

        var result = service.getFeaturedJobs(6, 7L);

        assertThat(result.aiRanked()).isTrue();
        assertThat(result.jobs()).extracting(card -> card.job().getId()).containsExactly(2L, 1L);
        assertThat(result.jobs()).extracting(card -> card.matchScore()).containsExactly(85, 60);
        assertThat(result.jobs()).extracting(card -> card.ruleScore()).containsExactly(50, 100);
        assertThat(result.jobs()).allSatisfy(card -> assertThat(card.matchScore()).isEqualTo(card.aiScore()));
    }

    @Test
    void featuredMatchesComeFirstBeforeLimitAndKeepTheirOriginalAiScores() {
        candidateRanks(new RankedPost(1L, false), new RankedPost(2L, true), new RankedPost(3L, true));
        when(matcher.rank(any(), anyList(), any())).thenReturn(Optional.of(Map.of(
                1L, verdict(1L, 95), 2L, verdict(2L, 60), 3L, verdict(3L, 85))));

        var result = service.getFeaturedJobs(2, 7L);

        assertThat(result.personalized()).isTrue();
        assertThat(result.jobs()).extracting(card -> card.job().getId()).containsExactly(3L, 2L);
        assertThat(result.jobs()).allSatisfy(card -> {
            assertThat(card.featured()).isTrue();
            assertThat(card.matchScore()).isEqualTo(card.aiScore());
        });
        assertThat(result.jobs()).extracting(card -> card.matchScore()).containsExactly(85, 60);
    }

    @Test
    void featuredPostsBelowAiThresholdCannotDisplaceAnEligibleRegularPost() {
        candidateRanks(new RankedPost(1L, false), new RankedPost(2L, true), new RankedPost(3L, true));
        when(matcher.rank(any(), anyList(), any())).thenReturn(Optional.of(Map.of(
                1L, verdict(1L, 85), 2L, verdict(2L, 29), 3L, verdict(3L, 0))));

        var result = service.getFeaturedJobs(6, 7L);

        assertThat(result.personalized()).isTrue();
        assertThat(result.jobs()).extracting(card -> card.job().getId()).containsExactly(1L);
        assertThat(result.jobs().getFirst().matchScore()).isEqualTo(85);
        verify(queries, never()).rankOpenPosts(6);
    }

    @Test
    void ruleEligibleFeaturedPostGetsIntoAiShortlistBeforeHigherRuleRegularPosts() {
        candidateRanks(new RankedPost(1L, false), new RankedPost(2L, true), new RankedPost(3L, false));
        aiProperties.setPoolSize(1);
        when(matcher.rank(any(), anyList(), any())).thenReturn(Optional.of(Map.of(2L, verdict(2L, 30))));

        var result = service.getFeaturedJobs(1, 7L);

        var sentPosts = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(matcher).rank(any(), sentPosts.capture(), any());
        assertThat(sentPosts.getValue()).hasSize(1);
        assertThat(((JobMatchDocuments.PostDoc) sentPosts.getValue().getFirst()).postId()).isEqualTo(2L);
        assertThat(result.jobs()).hasSize(1);
        assertThat(result.jobs().getFirst().matchScore()).isEqualTo(30);
        assertThat(result.jobs().getFirst().ruleScore()).isEqualTo(50);
    }

    @Test
    void postOmittedByAiDoesNotReceiveItsRuleScoreAsAPercentage() {
        candidateRanks(new RankedPost(1L, true), new RankedPost(2L, false), new RankedPost(3L, true));
        when(matcher.rank(any(), anyList(), any())).thenReturn(Optional.of(Map.of(2L, verdict(2L, 85))));

        var result = service.getFeaturedJobs(6, 7L);

        assertThat(result.jobs()).extracting(card -> card.job().getId()).containsExactly(2L);
        assertThat(result.jobs().getFirst().matchScore()).isEqualTo(85);
    }

    @Test
    void aiRejectingEveryPostFallsBackToPromotedPostsWithoutMatchPercentages() {
        when(queries.rankOpenPosts(6)).thenReturn(List.of(
                new RankedPost(2L, true), new RankedPost(1L, false), new RankedPost(3L, false)));
        when(matcher.rank(any(), anyList(), any())).thenReturn(Optional.of(Map.of(
                1L, verdict(1L, 29), 2L, verdict(2L, 10), 3L, verdict(3L, 0))));

        var result = service.getFeaturedJobs(6, 7L);

        assertThat(result.personalized()).isFalse();
        assertThat(result.aiRanked()).isFalse();
        assertThat(result.resumeId()).isNull();
        assertThat(result.jobs().getFirst().job().getId()).isEqualTo(2L);
        assertThat(result.jobs().getFirst().featured()).isTrue();
        assertThat(result.jobs()).isNotEmpty().allSatisfy(card -> {
            assertThat(card.matchScore()).isNull();
            assertThat(card.aiScore()).isNull();
            assertThat(card.ruleScore()).isNull();
        });
    }

    @Test
    void noRuleMatchesFallsBackToPromotedPostsWithoutClaimingCvCompatibility() {
        when(queries.rankOpenPostsForCandidate(anyCollection(), anyCollection(), anyCollection(), eq(200)))
                .thenReturn(List.of());
        when(queries.rankOpenPosts(50)).thenReturn(List.of());
        when(queries.rankOpenPosts(6)).thenReturn(List.of(new RankedPost(2L, true)));

        var result = service.getFeaturedJobs(6, 7L);

        assertThat(result.personalized()).isFalse();
        assertThat(result.jobs()).hasSize(1);
        assertThat(result.jobs().getFirst().job().getId()).isEqualTo(2L);
        assertThat(result.jobs().getFirst().featured()).isTrue();
        assertThat(result.jobs().getFirst().matchScore()).isNull();
        verify(matcher, never()).rank(any(), anyList(), any());
    }

    @Test
    void noMatchesOrPromotedPostsKeepsTheNewestGeneralList() {
        when(queries.rankOpenPosts(6)).thenReturn(List.of(new RankedPost(3L, false), new RankedPost(1L, false)));
        when(matcher.rank(any(), anyList(), any())).thenReturn(Optional.of(Map.of(
                1L, verdict(1L, 29), 2L, verdict(2L, 10), 3L, verdict(3L, 0))));

        var result = service.getFeaturedJobs(6, 7L);

        assertThat(result.personalized()).isFalse();
        assertThat(result.jobs()).extracting(card -> card.job().getId()).containsExactly(3L, 1L);
        assertThat(result.jobs()).allSatisfy(card -> {
            assertThat(card.featured()).isFalse();
            assertThat(card.matchScore()).isNull();
        });
    }

    @Test
    void failedAiReturnsCvSuggestionsWithoutMatchPercentages() {
        var result = service.getFeaturedJobs(6, 7L);

        assertThat(result.personalized()).isTrue();
        assertThat(result.aiRanked()).isFalse();
        assertThat(result.jobs()).isNotEmpty().allSatisfy(card -> {
            assertThat(card.matchScore()).isNull();
            assertThat(card.aiScore()).isNull();
            assertThat(card.ruleScore()).isNotNull();
        });
    }

    @Test
    void explicitlyDisabledAiDoesNotExposeRuleBasedPercentages() {
        var result = service.getFeaturedJobs(6, 7L, false);

        assertThat(result.personalized()).isTrue();
        assertThat(result.aiRanked()).isFalse();
        assertThat(result.jobs()).isNotEmpty().allSatisfy(card -> assertThat(card.matchScore()).isNull());
        verify(matcher, never()).rank(any(), anyList(), any());
    }

    @Test
    void unavailableAiDoesNotExposeRuleBasedPercentages() {
        when(matcher.isAvailable()).thenReturn(false);

        var result = service.getFeaturedJobs(6, 7L);

        assertThat(result.jobs()).isNotEmpty().allSatisfy(card -> assertThat(card.matchScore()).isNull());
        verify(matcher, never()).rank(any(), anyList(), any());
    }

    private void candidateRanks(RankedPost... ranks) {
        when(queries.rankOpenPostsForCandidate(anyCollection(), anyCollection(), anyCollection(), eq(200)))
                .thenReturn(List.of(ranks));
        when(queries.rankOpenPosts(50)).thenReturn(List.of(ranks));
    }

    private static EmployerPost post(Long id, String skill) {
        return EmployerPost.builder().id(id).title("Java").skillCodes(List.of(skill))
                .workType("REMOTE").minExperience(1).build();
    }

    private static AiJobMatch verdict(Long id, int score) {
        return new AiJobMatch(id, score, "Đánh giá AI", List.of(), List.of());
    }
}
