package org.backend.home.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.common.cache.CacheConfig;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.security.CurrentUserPrincipal;
import org.backend.home.dto.response.HomeCategoryResponse;
import org.backend.home.dto.response.HomeFeaturedJobsResponse;
import org.backend.home.dto.response.HomeJobResponse;
import org.backend.home.dto.response.HomeKeywordResponse;
import org.backend.home.dto.response.HomeKeywordResponse.HomeKeywordType;
import org.backend.home.dto.response.HomeResponse;
import org.backend.home.repository.HomeQueryRepository;
import org.backend.home.repository.HomeQueryRepository.RankedPost;
import org.backend.home.service.CandidateProfileResolver;
import org.backend.home.service.HomeService;
import org.backend.home.service.JobMatchScorer;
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
import org.backend.resume.repository.ResumeRepository;
import org.backend.user.enums.UserRole;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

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

    @Override
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheConfig.HOME_SUMMARY, key = "T(org.backend.common.cache.CacheKeys).home()")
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
    @Transactional(readOnly = true)
    public HomeFeaturedJobsResponse getFeaturedJobs(Integer limit, Long resumeId) {
        int size = limit == null || limit < 1 ? DEFAULT_FEATURED_LIMIT : Math.min(limit, MAX_FEATURED_LIMIT);
        Optional<CandidateProfileResolver.Profile> profile = currentResume(resumeId).map(candidateProfileResolver::resolve);
        if (profile.isEmpty()) {
            return generalFeaturedJobs(size);
        }

        // Posts the CV points at by code come first; the general list is added so posts that only
        // match on title (no skills/position set) are still scored.
        JobMatchScorer.Candidate candidate = profile.get().candidate();
        List<RankedPost> pool = new ArrayList<>(homeQueryRepository.rankOpenPostsForCandidate(
                profile.get().skillCodes(), candidate.jobPositionCodes(), candidate.categoryJobPositionCodes(),
                MATCH_POOL_SIZE));
        Set<Long> pooled = pool.stream().map(RankedPost::id).collect(Collectors.toSet());
        homeQueryRepository.rankOpenPosts(GENERAL_POOL_SIZE).stream()
                .filter(rank -> pooled.add(rank.id()))
                .forEach(pool::add);

        List<EmployerPost> posts = loadInRankOrder(pool);
        Map<String, LookupValue> skills = lookups(LookupTypes.POST_SKILL,
                posts.stream().flatMap(post -> post.getSkillCodes().stream()).toList());
        Map<String, LookupValue> positions = lookups(LookupTypes.POST_JOB_POSITION,
                posts.stream().map(EmployerPost::getJobPositionCode).filter(Objects::nonNull).toList());

        // Stable sort keeps the query's relevance order among equal scores.
        record Scored(EmployerPost post, JobMatchScorer.Result result) {
        }
        List<Scored> best = posts.stream()
                .map(post -> new Scored(post, JobMatchScorer.score(candidate, matchFacts(post, skills, positions))))
                .filter(scored -> scored.result().score() >= MIN_MATCH_SCORE)
                .sorted(Comparator.comparingInt((Scored scored) -> scored.result().score()).reversed())
                .limit(size)
                .toList();
        if (best.isEmpty()) {
            // Nothing fits this CV well enough; show the general list rather than an empty block.
            return generalFeaturedJobs(size);
        }

        Map<Long, RankedPost> rankById = byId(pool);
        List<EmployerPostResponse> responses = employerPostService.toPublicResponses(
                best.stream().map(Scored::post).toList());
        List<HomeJobResponse> jobs = new ArrayList<>();
        for (int index = 0; index < best.size(); index++) {
            RankedPost rank = rankById.get(best.get(index).post().getId());
            JobMatchScorer.Result match = best.get(index).result();
            jobs.add(new HomeJobResponse(responses.get(index), rank.featured(), rank.urgentHiring(),
                    match.score(), match.matchedSkills()));
        }
        return new HomeFeaturedJobsResponse(true, profile.get().resumeId(), profile.get().resumeTitle(), jobs);
    }

    private HomeFeaturedJobsResponse generalFeaturedJobs(int size) {
        List<RankedPost> ranked = homeQueryRepository.rankOpenPosts(size);
        List<EmployerPostResponse> responses = employerPostService.toPublicResponses(loadInRankOrder(ranked));
        Map<Long, RankedPost> rankById = byId(ranked);
        List<HomeJobResponse> jobs = responses.stream().map(job -> {
            RankedPost rank = rankById.get(job.getId());
            return new HomeJobResponse(job, rank.featured(), rank.urgentHiring(), null, List.of());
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
}
