package org.backend.home.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.application.enums.ApplicationStatus;
import org.backend.application.repository.ApplicationRepository;
import org.backend.common.cache.CacheConfig;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.security.CurrentUserPrincipal;
import org.backend.home.config.HomeAiProperties;
import org.backend.home.dto.response.HomeCategoryResponse;
import org.backend.home.dto.response.HomeFeaturedJobsResponse;
import org.backend.home.dto.response.HomeJobResponse;
import org.backend.home.dto.response.HomeKeywordResponse;
import org.backend.home.dto.response.HomeKeywordResponse.HomeKeywordType;
import org.backend.home.dto.response.HomeResponse;
import org.backend.home.repository.HomeQueryRepository;
import org.backend.home.repository.HomeQueryRepository.RankedPost;
import org.backend.home.service.CandidateProfileResolver;
import org.backend.home.service.AiRankOptions;
import org.backend.home.service.HomeService;
import org.backend.home.service.JobMatchScorer;
import org.backend.home.service.ai.AiJobMatch;
import org.backend.home.service.ai.AiJobMatcher;
import org.backend.home.service.ai.JobMatchDocuments;
import org.backend.lookup.constant.LookupTypes;
import org.backend.lookup.dto.response.LookupValueResponse;
import org.backend.lookup.entity.LookupValue;
import org.backend.lookup.repository.LookupValueRepository;
import org.backend.lookup.service.JobCategoryCatalog;
import org.backend.lookup.service.LookupService;
import org.backend.post.dto.response.EmployerPostResponse;
import org.backend.post.entity.EmployerPost;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.post.service.EmployerPostService;
import org.backend.resume.entity.Resume;
import org.backend.resume.repository.ResumeChildStore;
import org.backend.resume.repository.ResumeRepository;
import org.backend.user.enums.Language;
import org.backend.user.enums.UserRole;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class HomeServiceImpl implements HomeService {

    private static final int TOP_CATEGORY_LIMIT = 6;
    private static final int KEYWORD_LIMIT = 6;
    private static final int DEFAULT_FEATURED_LIMIT = 6;
    private static final int MAX_FEATURED_LIMIT = 20;
    // Personalized ranking scores up to this many CV-related posts plus the general top list in memory.
    private static final int MATCH_POOL_SIZE = 200;
    private static final int GENERAL_POOL_SIZE = 50;
    // Below this a "match" is noise (e.g. same city only), so it is not shown as one.
    private static final int MIN_MATCH_SCORE = 30;

    private final HomeQueryRepository homeQueryRepository;
    private final JobCategoryCatalog jobCategoryCatalog;
    private final LookupService lookupService;
    private final LookupValueRepository lookupValueRepository;
    private final EmployerPostRepository employerPostRepository;
    private final EmployerPostService employerPostService;
    private final ResumeRepository resumeRepository;
    private final CandidateProfileResolver candidateProfileResolver;
    private final ResumeChildStore resumeChildStore;
    private final ApplicationRepository applicationRepository;
    private final AiJobMatcher aiJobMatcher;
    private final HomeAiProperties aiProperties;
    private final PlatformTransactionManager transactionManager;

    @Override
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheConfig.HOME_SUMMARY)
    public HomeResponse getHome() {
        List<HomeCategoryResponse> topCategories = categoriesWithCounts().stream()
                .sorted(Comparator.comparingLong(HomeCategoryResponse::jobCount).reversed())
                .limit(TOP_CATEGORY_LIMIT)
                .toList();
        return new HomeResponse(homeQueryRepository.stats(), popularKeywords(), topCategories);
    }

    @Override
    @Transactional(readOnly = true)
    public List<HomeCategoryResponse> getCategories() {
        return categoriesWithCounts();
    }

    @Override
    public HomeFeaturedJobsResponse getFeaturedJobs(Integer limit, Long resumeId) {
        return getFeaturedJobs(limit, resumeId, true);
    }

    /**
     * Database work runs in read-only transactions and the model call between them, so no connection is held
     * while Gemini answers. Eligible featured posts come first, then highest {@code matchScore} within each group.
     */
    @Override
    public HomeFeaturedJobsResponse getFeaturedJobs(Integer limit, Long resumeId, boolean aiRanked) {
        return featuredJobs(limit, resumeId, aiRanked, null);
    }

    @Override
    public HomeFeaturedJobsResponse getFeaturedJobs(Integer limit, Long resumeId, AiRankOptions aiOptions) {
        return featuredJobs(limit, resumeId, true, aiOptions);
    }

    /** {@code aiOptions} null: the {@code app.home.ai} settings, as on the home page. */
    private HomeFeaturedJobsResponse featuredJobs(Integer limit, Long resumeId, boolean aiRanked, AiRankOptions aiOptions) {
        int size = limit == null || limit < 1 ? DEFAULT_FEATURED_LIMIT : Math.min(limit, MAX_FEATURED_LIMIT);
        boolean useAi = aiRanked && aiJobMatcher.isAvailable();
        // With the model, more and weaker rule matches go in: it may lift posts that fit only by description.
        int poolSize = aiOptions != null && aiOptions.poolSize() != null ? aiOptions.poolSize() : aiProperties.getPoolSize();
        int poolLimit = useAi ? Math.max(size, poolSize) : size;
        int minRuleScore = useAi ? Math.min(aiProperties.getMinRuleScore(), MIN_MATCH_SCORE) : MIN_MATCH_SCORE;
        Personalized ranked = readOnly(() -> personalized(resumeId, poolLimit, minRuleScore, useAi));
        if (ranked == null) {
            return readOnly(() -> generalFeaturedJobs(size));
        }
        if (useAi) {
            Optional<HomeFeaturedJobsResponse> reranked = aiRanked(ranked, size, aiOptions);
            if (reranked.isPresent()) {
                return reranked.get();
            }
        }
        List<HomeJobResponse> jobs = ranked.jobs().stream()
                .filter(scored -> scored.match().score() >= MIN_MATCH_SCORE)
                .limit(size)
                .map(scored -> matchResponse(scored, null))
                .toList();
        if (jobs.isEmpty()) {
            // Nothing fits this CV well enough; show the general list rather than an empty block.
            return readOnly(() -> generalFeaturedJobs(size));
        }
        return new HomeFeaturedJobsResponse(true, ranked.profile().resumeId(), ranked.profile().resumeTitle(), jobs);
    }

    /**
     * Open posts scored against the caller's CV, best first, scoring at least {@code minScore}, at most
     * {@code limit}; null when there is no CV. Posts the caller has applied to (and not withdrawn) are left
     * out. {@code withDocument} also builds the full CV document for the model.
     */
    private Personalized personalized(Long resumeId, int limit, int minScore, boolean withDocument) {
        Optional<Resume> resume = currentResume(resumeId);
        if (resume.isEmpty()) {
            return null;
        }
        CandidateProfileResolver.Profile profile = candidateProfileResolver.resolve(resume.get());

        // Posts the CV points at by code come first; the general list is added so posts that only
        // match on title (no skills/position set) are still scored.
        JobMatchScorer.Candidate candidate = profile.candidate();
        Set<Long> pooled = new HashSet<>(applicationRepository.findAppliedPostIds(
                resume.get().getUser().getId(), ApplicationStatus.WITHDRAWN));
        List<RankedPost> pool = new ArrayList<>();
        Stream.concat(homeQueryRepository.rankOpenPostsForCandidate(profile.skillCodes(),
                                candidate.jobPositionCodes(), candidate.categoryJobPositionCodes(), MATCH_POOL_SIZE).stream(),
                        homeQueryRepository.rankOpenPosts(GENERAL_POOL_SIZE).stream())
                .filter(rank -> pooled.add(rank.id()))
                .forEach(pool::add);

        List<EmployerPost> posts = loadInRankOrder(pool);
        Map<String, LookupValue> skills = lookups(LookupTypes.POST_SKILL,
                posts.stream().flatMap(post -> post.getSkillCodes().stream()).toList());
        Map<String, LookupValue> positions = lookups(LookupTypes.POST_JOB_POSITION,
                posts.stream().map(EmployerPost::getJobPositionCode).filter(Objects::nonNull).toList());

        Map<Long, RankedPost> rankById = byId(pool);
        // Featured posts that pass the rule filter get a place in the AI shortlist first.
        // Stable sort keeps the query's relevance order among equal featured flags and scores.
        record Scored(EmployerPost post, JobMatchScorer.Result result) {
        }
        List<Scored> best = posts.stream()
                .map(post -> new Scored(post, JobMatchScorer.score(candidate, matchFacts(post, skills, positions))))
                .filter(scored -> scored.result().score() >= minScore)
                .sorted(Comparator.comparing((Scored scored) -> rankById.get(scored.post().getId()).featured())
                        .reversed().thenComparing(scored -> scored.result().score(), Comparator.reverseOrder()))
                .limit(limit)
                .toList();

        List<EmployerPostResponse> responses = employerPostService.toPublicResponses(
                best.stream().map(Scored::post).toList());
        List<ScoredJob> jobs = new ArrayList<>();
        for (int index = 0; index < best.size(); index++) {
            jobs.add(new ScoredJob(responses.get(index), rankById.get(best.get(index).post().getId()),
                    best.get(index).result()));
        }
        JobMatchDocuments.CandidateDoc document = !withDocument || jobs.isEmpty() ? null
                : JobMatchDocuments.candidate(resume.get(), resumeChildStore.loadAll(resume.get().getId()),
                candidate.experienceYears(), Language.fromTag(LocaleContextHolder.getLocale().toLanguageTag()),
                aiProperties.getResumeTextMaxChars());
        return new Personalized(profile, document, jobs);
    }

    /**
     * Uses the model's score directly, featured posts first and highest score within each group. Posts
     * without an AI verdict or below the AI threshold are omitted. Empty only when the model could not be used.
     */
    private Optional<HomeFeaturedJobsResponse> aiRanked(Personalized ranked, int size, AiRankOptions aiOptions) {
        if (ranked.jobs().isEmpty()) {
            return Optional.empty();
        }
        int descriptionMaxChars = aiOptions != null && aiOptions.descriptionMaxChars() != null
                ? aiOptions.descriptionMaxChars() : aiProperties.getDescriptionMaxChars();
        List<JobMatchDocuments.PostDoc> documents = ranked.jobs().stream()
                .map(scored -> JobMatchDocuments.post(scored.job(), descriptionMaxChars))
                .toList();
        Optional<Map<Long, AiJobMatch>> verdicts = aiJobMatcher.rank(ranked.candidateDocument(), documents,
                aiOptions == null ? null : aiOptions.model());
        if (verdicts.isEmpty()) {
            return Optional.empty();
        }
        // Promotion only changes placement; the displayed percentage remains the AI score.
        List<HomeJobResponse> jobs = ranked.jobs().stream()
                .map(scored -> matchResponse(scored, verdicts.get().get(scored.job().getId())))
                .filter(job -> job.matchScore() != null && job.matchScore() >= MIN_MATCH_SCORE)
                .sorted(Comparator.comparing(HomeJobResponse::featured).reversed()
                        .thenComparing(HomeJobResponse::matchScore, Comparator.reverseOrder()))
                .limit(size)
                .toList();
        if (jobs.isEmpty()) {
            // No AI match: show the general list (active featured posts first), without CV match percentages.
            return Optional.of(readOnly(() -> generalFeaturedJobs(size)));
        }
        return Optional.of(new HomeFeaturedJobsResponse(true, ranked.profile().resumeId(),
                ranked.profile().resumeTitle(), jobs, true));
    }

    static HomeJobResponse matchResponse(ScoredJob scored, AiJobMatch verdict) {
        int ruleScore = scored.match().score();
        if (verdict == null) {
            return new HomeJobResponse(scored.job(), scored.rank().featured(),
                    null, scored.match().matchedSkills(), ruleScore, null, null, List.of());
        }
        // Lookup matches first, then skills the model found only in the text; compared case-insensitively.
        Map<String, String> matched = new LinkedHashMap<>();
        Stream.concat(scored.match().matchedSkills().stream(), verdict.matchedSkills().stream())
                .forEach(skill -> matched.putIfAbsent(skill.toLowerCase(Locale.ROOT), skill));
        return new HomeJobResponse(scored.job(), scored.rank().featured(), verdict.score(),
                List.copyOf(matched.values()), ruleScore, verdict.score(), verdict.reason(), verdict.missingSkills());
    }

    private <T> T readOnly(Supplier<T> work) {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setReadOnly(true);
        return template.execute(status -> work.get());
    }

    private HomeFeaturedJobsResponse generalFeaturedJobs(int size) {
        List<RankedPost> ranked = homeQueryRepository.rankOpenPosts(size);
        List<EmployerPostResponse> responses = employerPostService.toPublicResponses(loadInRankOrder(ranked));
        Map<Long, RankedPost> rankById = byId(ranked);
        List<HomeJobResponse> jobs = responses.stream().map(job -> {
            RankedPost rank = rankById.get(job.getId());
            return new HomeJobResponse(job, rank.featured(), null, List.of());
        }).toList();
        return new HomeFeaturedJobsResponse(false, null, null, jobs);
    }

    private List<HomeCategoryResponse> categoriesWithCounts() {
        Map<String, Long> countByPosition = homeQueryRepository.countOpenPostsByJobPosition();
        return jobCategoryCatalog.categories().stream()
                .map(category -> new HomeCategoryResponse(category.code(), category.name(),
                        category.jobPositionCodes().stream().mapToLong(code -> countByPosition.getOrDefault(code, 0L)).sum(),
                        List.copyOf(category.jobPositionCodes())))
                .toList();
    }

    /** Most requested skills; topped up with the busiest job positions when posts list few skills. */
    private List<HomeKeywordResponse> popularKeywords() {
        List<HomeKeywordResponse> keywords = new ArrayList<>();
        Map<String, Long> skillCounts = homeQueryRepository.topOpenPostSkills(KEYWORD_LIMIT);
        for (LookupValueResponse skill : lookupService.resolveReferences(LookupTypes.POST_SKILL,
                List.copyOf(skillCounts.keySet()))) {
            keywords.add(new HomeKeywordResponse(HomeKeywordType.SKILL, skill.getCode(), skill.getName(),
                    skillCounts.get(skill.getCode())));
        }
        if (keywords.size() < KEYWORD_LIMIT) {
            Map<String, Long> positionCounts = homeQueryRepository.countOpenPostsByJobPosition();
            List<String> busiest = positionCounts.entrySet().stream()
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                    .limit(KEYWORD_LIMIT - keywords.size())
                    .map(Map.Entry::getKey)
                    .toList();
            for (LookupValueResponse position : lookupService.resolveReferences(LookupTypes.POST_JOB_POSITION, busiest)) {
                keywords.add(new HomeKeywordResponse(HomeKeywordType.JOB_POSITION, position.getCode(),
                        position.getName(), positionCounts.get(position.getCode())));
            }
        }
        return keywords;
    }

    /**
     * The CV to match against: {@code resumeId} when given (must be the caller's), else the primary CV,
     * else the most recently edited one. Only job seekers get one.
     */
    private Optional<Resume> currentResume(Long resumeId) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof CurrentUserPrincipal principal)
                || principal.role() != UserRole.JOB_SEEKER) {
            return Optional.empty();
        }
        Long userId = principal.id();
        if (resumeId != null) {
            return Optional.of(resumeRepository.findByIdAndUser_Id(resumeId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.RESUME_NOT_FOUND)));
        }
        return resumeRepository.findByUser_IdAndPrimaryTrue(userId)
                .or(() -> resumeRepository.findByUser_IdOrderByLastModifiedAtDesc(userId).stream().findFirst());
    }

    private JobMatchScorer.Post matchFacts(EmployerPost post, Map<String, LookupValue> skills,
                                           Map<String, LookupValue> positions) {
        List<String> titles = new ArrayList<>(List.of(post.getTitle()));
        LookupValue position = post.getJobPositionCode() == null ? null
                : positions.get(post.getJobPositionCode().toUpperCase(Locale.ROOT));
        if (position != null) {
            titles.add(position.getName());
            titles.add(position.getNameEn());
        }
        List<JobMatchScorer.PostSkill> postSkills = new ArrayList<>();
        for (String code : new LinkedHashSet<>(post.getSkillCodes())) {
            LookupValue skill = skills.get(code.toUpperCase(Locale.ROOT));
            if (skill != null) {
                List<String> variants = new ArrayList<>(List.of(skill.getCode(), skill.getName()));
                if (skill.getNameEn() != null) {
                    variants.add(skill.getNameEn());
                }
                postSkills.add(new JobMatchScorer.PostSkill(LookupValueResponse.from(skill).getName(), variants));
            }
        }
        var location = post.getLocation();
        String provinceName = location == null || location.getProvince() == null ? null : location.getProvince().getName();
        return new JobMatchScorer.Post(titles.stream().filter(Objects::nonNull).toList(), post.getJobPositionCode(),
                postSkills, provinceName, post.getWorkType(), post.getMinExperience(), post.getMaxExperience());
    }

    private Map<String, LookupValue> lookups(String type, List<String> codes) {
        Set<String> normalized = codes.stream().filter(StringUtils::hasText)
                .map(code -> code.trim().toUpperCase(Locale.ROOT)).collect(Collectors.toSet());
        if (normalized.isEmpty()) {
            return Map.of();
        }
        return lookupValueRepository.findByTypeAndCodeIn(type, normalized).stream()
                .collect(Collectors.toMap(LookupValue::getCode, Function.identity(), (first, second) -> first));
    }

    private List<EmployerPost> loadInRankOrder(List<RankedPost> ranked) {
        Map<Long, EmployerPost> byId = employerPostRepository.findAllById(ranked.stream().map(RankedPost::id).toList())
                .stream().collect(Collectors.toMap(EmployerPost::getId, Function.identity()));
        return ranked.stream().map(rank -> byId.get(rank.id())).filter(Objects::nonNull).toList();
    }

    private static Map<Long, RankedPost> byId(List<RankedPost> ranked) {
        return ranked.stream().collect(Collectors.toMap(RankedPost::id, Function.identity()));
    }

    record ScoredJob(EmployerPostResponse job, RankedPost rank, JobMatchScorer.Result match) {
    }

    /** {@code jobs} are best first; {@code candidateDocument} is null unless the model is asked. */
    private record Personalized(CandidateProfileResolver.Profile profile,
                                JobMatchDocuments.CandidateDoc candidateDocument, List<ScoredJob> jobs) {
    }
}
