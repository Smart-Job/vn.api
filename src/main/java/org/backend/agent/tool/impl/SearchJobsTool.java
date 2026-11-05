package org.backend.agent.tool.impl;

import lombok.RequiredArgsConstructor;
import org.backend.agent.dto.AgentJobSummary;
import org.backend.agent.llm.dto.GenerateContentRequest.FunctionDeclaration;
import org.backend.agent.tool.AgentContext;
import org.backend.agent.tool.AgentLookupResolver;
import org.backend.agent.tool.AgentTool;
import org.backend.address.entity.Province;
import org.backend.home.dto.response.HomeJobResponse;
import org.backend.lookup.dto.response.LookupValueResponse;
import org.backend.lookup.entity.LookupValue;
import org.backend.post.dto.request.PublicPostFilterRequest;
import org.backend.post.dto.request.PublicPostFilterRequest.PublicPostSort;
import org.backend.home.service.JobMatchScorer;
import org.backend.post.dto.response.EmployerPostResponse;
import org.backend.post.dto.response.EmployerSalaryResponse;
import org.backend.post.enums.SalaryMode;
import org.backend.post.service.EmployerPostService;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Tìm tin đang mở theo tiêu chí trong câu hỏi, qua đúng bộ lọc của API /posts/search (PublicPostFilterRequest):
 * mọi tiêu chí lọc ở DB trong một truy vấn, ở đây chấm điểm khớp (Criteria) và xếp tin khớp nhất lên trước.
 */
@Component
@RequiredArgsConstructor
public class SearchJobsTool implements AgentTool {

    public static final String NAME = "search_jobs";
    private static final int RESULT_LIMIT = AgentContext.MAX_JOBS;
    private static final int POOL_SIZE = 30;
    // Lương trong employer_post_salaries hiện đều là VND/tháng.
    private static final String SALARY_CURRENCY = "VND";
    // Giá trị work_type/job_type đang lưu trong employer_posts.
    private static final List<String> WORK_TYPES = List.of("ONSITE", "HYBRID", "REMOTE");
    private static final List<String> JOB_TYPES = List.of("FULL_TIME", "PART_TIME", "INTERNSHIP");
    private static final List<String> SORTS = List.of(PublicPostSort.NEWEST.name(), PublicPostSort.EXPIRING_SOON.name());

    private static final FunctionDeclaration DECLARATION = new FunctionDeclaration(NAME,
            "Search open job posts by the criteria the user states. Fill in only criteria the user actually asked for.",
            Map.of("type", "object", "properties", Map.ofEntries(
                    Map.entry("skills", texts("Skills/technologies; a post matches if it has at least one, e.g. Java, ReactJS, Kế toán")),
                    Map.entry("positions", texts("Positions/job titles, e.g. Backend Developer")),
                    Map.entry("keyword", Map.of("type", "string",
                            "description", "Keyword in the post title or company name; use only when no other criterion can express it")),
                    Map.entry("provinces", texts("Provinces/cities, e.g. Hà Nội, Hồ Chí Minh")),
                    Map.entry("experience_level", Map.of("type", "string",
                            "description", "Seniority level, e.g. Intern, Fresher, Junior, Senior, Team Lead")),
                    Map.entry("work_types", Map.of("type", "array", "items", Map.of("type", "string", "enum", WORK_TYPES),
                            "description", "Work arrangement")),
                    Map.entry("job_types", Map.of("type", "array", "items", Map.of("type", "string", "enum", JOB_TYPES),
                            "description", "Employment type")),
                    Map.entry("benefits", texts("Wanted benefits, e.g. Bảo hiểm sức khỏe, Thưởng tháng 13")),
                    Map.entry("min_salary", Map.of("type", "integer",
                            "description", "Minimum wanted salary in VND per month, full number, e.g. 20 triệu = 20000000")),
                    Map.entry("max_salary", Map.of("type", "integer",
                            "description", "Maximum salary in VND per month, full number; only when the user states an upper limit")),
                    Map.entry("experience_years", Map.of("type", "integer",
                            "description", "The user's years of experience")),
                    Map.entry("posted_within_days", Map.of("type", "integer",
                            "description", "Only posts published in the last N days, e.g. 'this week' = 7")),
                    Map.entry("featured_only", Map.of("type", "boolean",
                            "description", "Only featured posts")),
                    Map.entry("sort", Map.of("type", "string", "enum", SORTS,
                            "description", "NEWEST: newest first; EXPIRING_SOON: closing soonest first. Leave empty for best match first")))));

    private final EmployerPostService employerPostService;
    private final AgentLookupResolver lookupResolver;

    @Override
    public FunctionDeclaration declaration() {
        return DECLARATION;
    }

    @Override
    public boolean isAvailable(AgentContext context) {
        return !context.creatingResume();
    }

    @Override
    public Object execute(Map<String, Object> args, AgentContext context) {
        List<String> unresolved = new ArrayList<>();
        Map<String, Object> applied = new LinkedHashMap<>();

        List<LookupValue> skills = resolveAll(ToolArgs.texts(args, "skills"), lookupResolver::skill, LookupValue::getCode, unresolved);
        List<LookupValue> positions = resolveAll(ToolArgs.texts(args, "positions"), lookupResolver::jobPosition,
                LookupValue::getCode, unresolved);
        // Kỹ năng/vị trí không có trong danh mục vẫn có thể nằm trong tiêu đề tin.
        String keyword = ToolArgs.text(args, "keyword");
        if (keyword == null && skills.isEmpty() && positions.isEmpty() && !unresolved.isEmpty()) {
            keyword = unresolved.get(0);
        }
        List<Province> provinces = resolveAll(ToolArgs.texts(args, "provinces"), lookupResolver::province,
                Province::getCode, unresolved);
        List<LookupValue> benefits = resolveAll(ToolArgs.texts(args, "benefits"), lookupResolver::benefit,
                LookupValue::getCode, unresolved);
        LookupValue level = resolveAll(ToolArgs.texts(args, "experience_level").stream().limit(1).toList(),
                lookupResolver::experienceLevel, LookupValue::getCode, unresolved).stream().findFirst().orElse(null);
        List<String> workTypes = ToolArgs.allOf(args, "work_types", WORK_TYPES);
        List<String> jobTypes = ToolArgs.allOf(args, "job_types", JOB_TYPES);
        Integer minSalary = integer(ToolArgs.number(args, "min_salary"));
        Integer maxSalary = integer(ToolArgs.number(args, "max_salary"));
        Integer experienceYears = integer(ToolArgs.number(args, "experience_years"));
        Integer postedWithinDays = integer(ToolArgs.number(args, "posted_within_days"));
        boolean featuredOnly = ToolArgs.flag(args, "featured_only");
        String sort = ToolArgs.oneOf(args, "sort", SORTS);

        if (!skills.isEmpty()) applied.put("skills", names(skills));
        if (!positions.isEmpty()) applied.put("positions", names(positions));
        if (keyword != null) applied.put("keyword", keyword);
        if (!provinces.isEmpty()) applied.put("provinces", provinces.stream().map(Province::getName).toList());
        if (level != null) applied.put("experienceLevel", LookupValueResponse.from(level).getName());
        if (!workTypes.isEmpty()) applied.put("workTypes", workTypes);
        if (!jobTypes.isEmpty()) applied.put("jobTypes", jobTypes);
        if (!benefits.isEmpty()) applied.put("benefits", names(benefits));
        if (minSalary != null) applied.put("minSalary", minSalary);
        if (maxSalary != null) applied.put("maxSalary", maxSalary);
        if (experienceYears != null) applied.put("experienceYears", experienceYears);
        if (postedWithinDays != null) applied.put("postedWithinDays", postedWithinDays);
        if (featuredOnly) applied.put("featuredOnly", true);
        if (sort != null) applied.put("sort", sort);

        PublicPostFilterRequest filter = new PublicPostFilterRequest();
        filter.setSkillCodes(codes(skills));
        filter.setJobPositionCodes(codes(positions));
        filter.setKeyword(keyword);
        filter.setProvinceCodes(provinces.isEmpty() ? null : provinces.stream().map(Province::getCode).toList());
        filter.setExperienceLevelCode(level == null ? null : level.getCode());
        filter.setWorkTypes(workTypes.isEmpty() ? null : workTypes);
        filter.setJobTypes(jobTypes.isEmpty() ? null : jobTypes);
        filter.setBenefitCodes(codes(benefits));
        if (minSalary != null || maxSalary != null) {
            filter.setSalaryMin(minSalary);
            filter.setSalaryMax(maxSalary);
            filter.setCurrency(SALARY_CURRENCY);
            // Lương thỏa thuận không bị loại: chưa biết là thấp hơn.
            filter.setIncludeNegotiable(true);
        }
        filter.setExperienceYears(experienceYears);
        filter.setPostedWithinDays(postedWithinDays);
        filter.setFeaturedOnly(featuredOnly ? Boolean.TRUE : null);
        filter.setSort(sort == null ? null : PublicPostSort.valueOf(sort));
        filter.setSize(POOL_SIZE);
        List<EmployerPostResponse> pool = employerPostService.searchPublicPosts(filter).getContent();

        Set<String> wantedCodes = skills.stream().map(LookupValue::getCode).collect(Collectors.toSet());
        Criteria criteria = new Criteria(wantedCodes, keyword, minSalary, maxSalary, experienceYears);
        // Điểm chỉ để xếp thứ tự, không đưa vào thẻ (matchScore của thẻ là điểm theo CV) và không gửi cho model.
        // Sắp xếp ổn định: cùng điểm thì giữ thứ tự của API tìm kiếm. Người dùng chọn sort thì giữ nguyên thứ tự đó.
        List<EmployerPostResponse> matches = sort != null || !criteria.ranks() ? pool : pool.stream()
                .sorted(Comparator.comparingInt(criteria::score).reversed())
                .toList();
        List<HomeJobResponse> cards = matches.stream().limit(RESULT_LIMIT)
                .map(job -> new HomeJobResponse(job, false, false, null, sharedSkills(job, wantedCodes)))
                .toList();
        context.addJobs(cards);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", matches.size());
        result.put("appliedFilters", applied);
        if (!unresolved.isEmpty()) result.put("unrecognized", unresolved);
        result.put("jobs", cards.stream().map(AgentJobSummary::from).toList());
        return result;
    }

    private static Map<String, Object> texts(String description) {
        return Map.of("type", "array", "items", Map.of("type", "string"), "description", description);
    }

    /** Đổi từng chữ sang giá trị thật, bỏ trùng theo mã; chữ không nhận ra được ghi vào unresolved. */
    private static <T> List<T> resolveAll(List<String> texts, Function<String, Optional<T>> resolver,
                                          Function<T, Object> code, List<String> unresolved) {
        Map<Object, T> resolved = new LinkedHashMap<>();
        for (String text : texts) {
            resolver.apply(text).ifPresentOrElse(value -> resolved.putIfAbsent(code.apply(value), value),
                    () -> unresolved.add(text));
        }
        return List.copyOf(resolved.values());
    }

    private static List<String> codes(List<LookupValue> values) {
        return values.isEmpty() ? null : values.stream().map(LookupValue::getCode).toList();
    }

    private static List<String> names(List<LookupValue> values) {
        return values.stream().map(value -> LookupValueResponse.from(value).getName()).toList();
    }

    private static Integer integer(Number number) {
        return number == null ? null : (int) Math.min(number.longValue(), Integer.MAX_VALUE);
    }

    /**
     * Điểm khớp 0–100 với các tiêu chí người dùng nêu mà bộ lọc DB chỉ giữ/loại chứ không phân hạng:
     * kỹ năng (khớp bất kỳ), lương (giữ cả tin thỏa thuận), kinh nghiệm (giữ cả tin không ghi), từ khóa (tiêu đề hoặc
     * tên công ty). Vị trí, tỉnh, hình thức... đã lọc cứng nên tin nào còn lại cũng khớp như nhau, không tính.
     * Không có tiêu chí nào thì không chấm (null), giữ thứ tự của API.
     */
    record Criteria(Set<String> skillCodes, String keyword, Integer minSalary, Integer maxSalary, Integer experienceYears) {

        private static final double SKILL_WEIGHT = 50;
        private static final double SALARY_WEIGHT = 25;
        private static final double KEYWORD_WEIGHT = 15;
        private static final double EXPERIENCE_WEIGHT = 10;
        // Chưa biết (thỏa thuận, không ghi): xếp sau tin chắc chắn khớp, trước tin chỉ khớp một phần.
        private static final double UNKNOWN = 0.4;
        private static final double PARTIAL = 0.7;

        boolean ranks() {
            return !skillCodes.isEmpty() || keyword != null || minSalary != null || maxSalary != null
                    || experienceYears != null;
        }

        Integer score(EmployerPostResponse job) {
            if (!ranks()) {
                return null;
            }
            double total = 0;
            double weights = 0;
            if (!skillCodes.isEmpty()) {
                total += SKILL_WEIGHT * sharedSkills(job, skillCodes).size() / skillCodes.size();
                weights += SKILL_WEIGHT;
            }
            if (minSalary != null || maxSalary != null) {
                total += SALARY_WEIGHT * salaryFit(job.getSalary());
                weights += SALARY_WEIGHT;
            }
            if (keyword != null) {
                total += KEYWORD_WEIGHT * keywordFit(job);
                weights += KEYWORD_WEIGHT;
            }
            if (experienceYears != null) {
                total += EXPERIENCE_WEIGHT * experienceFit(job);
                weights += EXPERIENCE_WEIGHT;
            }
            return (int) Math.round(100 * total / weights);
        }

        /** 1: chắc chắn trong khoảng mong muốn; PARTIAL: khoảng lương chỉ chạm một phần; UNKNOWN: thỏa thuận/không ghi. */
        private double salaryFit(EmployerSalaryResponse salary) {
            if (salary == null || salary.getSalaryMode() == null || salary.getSalaryMode() == SalaryMode.NEGOTIABLE) {
                return UNKNOWN;
            }
            Integer low = salary.getSalaryMode() == SalaryMode.FIXED ? salary.getAmount() : salary.getMin();
            Integer high = salary.getSalaryMode() == SalaryMode.FIXED ? salary.getAmount() : salary.getMax();
            if (low == null && high == null) {
                return UNKNOWN;
            }
            boolean aboveMin = minSalary == null || (low != null && low >= minSalary);
            boolean belowMax = maxSalary == null || (high != null && high <= maxSalary);
            if (aboveMin && belowMax) {
                return 1;
            }
            boolean reachesMin = minSalary == null || high == null || high >= minSalary;
            boolean underMax = maxSalary == null || low == null || low <= maxSalary;
            return reachesMin && underMax ? PARTIAL : 0;
        }

        private double keywordFit(EmployerPostResponse job) {
            String wanted = JobMatchScorer.normalize(keyword);
            if (JobMatchScorer.normalize(job.getTitle()).contains(wanted)) {
                return 1;
            }
            // Bộ lọc khớp cả tên công ty: kém hơn trùng tiêu đề.
            return PARTIAL;
        }

        private double experienceFit(EmployerPostResponse job) {
            Integer min = job.getMinExperience();
            Integer max = job.getMaxExperience();
            if (min == null && max == null) {
                return UNKNOWN;
            }
            boolean fits = (min == null || min <= experienceYears) && (max == null || max >= experienceYears);
            return fits ? 1 : 0;
        }
    }

    private static List<String> sharedSkills(EmployerPostResponse job, Collection<String> wantedCodes) {
        if (wantedCodes.isEmpty() || job.getSkills() == null) {
            return List.of();
        }
        return job.getSkills().stream()
                .filter(skill -> skill.getCode() != null && wantedCodes.contains(skill.getCode().toUpperCase(Locale.ROOT)))
                .map(LookupValueResponse::getName).toList();
    }
}
