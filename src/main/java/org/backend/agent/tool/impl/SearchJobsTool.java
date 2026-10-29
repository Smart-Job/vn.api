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
import org.backend.post.dto.response.EmployerPostResponse;
import org.backend.post.dto.response.EmployerSalaryResponse;
import org.backend.post.enums.SalaryMode;
import org.backend.post.service.EmployerPostService;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Tìm tin đang mở theo tiêu chí trong câu hỏi, qua đúng bộ lọc của API /posts/search.
 * Bộ lọc đó chỉ nhận một kỹ năng và không lọc lương/số năm kinh nghiệm, nên mỗi kỹ năng một truy vấn,
 * gộp lại rồi lọc lương/kinh nghiệm và xếp theo số kỹ năng trùng ở đây.
 */
@Component
@RequiredArgsConstructor
public class SearchJobsTool implements AgentTool {

    public static final String NAME = "search_jobs";
    private static final int RESULT_LIMIT = AgentContext.MAX_JOBS;
    private static final int POOL_SIZE = 30;
    private static final int MAX_SKILL_QUERIES = 3;
    // Giá trị work_type/job_type đang lưu trong employer_posts.
    private static final List<String> WORK_TYPES = List.of("ONSITE", "HYBRID", "REMOTE");
    private static final List<String> JOB_TYPES = List.of("FULL_TIME", "PART_TIME", "INTERNSHIP");

    private static final FunctionDeclaration DECLARATION = new FunctionDeclaration(NAME,
            "Tìm tin tuyển dụng đang mở theo tiêu chí người dùng nêu. Chỉ điền các tiêu chí người dùng thật sự yêu cầu.",
            Map.of("type", "object", "properties", Map.of(
                    "skills", Map.of("type", "array", "items", Map.of("type", "string"),
                            "description", "Kỹ năng/công nghệ, vd: Java, ReactJS, Kế toán"),
                    "position", Map.of("type", "string", "description", "Vị trí/chức danh, vd: Backend Developer"),
                    "keyword", Map.of("type", "string",
                            "description", "Từ khóa trong tiêu đề hoặc tên công ty; chỉ dùng khi không diễn đạt được bằng skills/position"),
                    "province", Map.of("type", "string", "description", "Tỉnh/thành phố, vd: Hà Nội, Hồ Chí Minh"),
                    "work_type", Map.of("type", "string", "enum", WORK_TYPES,
                            "description", "Hình thức làm việc"),
                    "job_type", Map.of("type", "string", "enum", JOB_TYPES,
                            "description", "Loại công việc"),
                    "min_salary", Map.of("type", "integer",
                            "description", "Lương tối thiểu mong muốn, VND/tháng, số đầy đủ, vd 20 triệu = 20000000"),
                    "experience_years", Map.of("type", "number",
                            "description", "Số năm kinh nghiệm của người dùng"))));

    private final EmployerPostService employerPostService;
    private final AgentLookupResolver lookupResolver;

    @Override
    public FunctionDeclaration declaration() {
        return DECLARATION;
    }

    @Override
    public Object execute(Map<String, Object> args, AgentContext context) {
        List<String> unresolved = new ArrayList<>();
        Map<String, Object> applied = new LinkedHashMap<>();

        List<LookupValue> skills = new ArrayList<>();
        for (String text : ToolArgs.texts(args, "skills")) {
            lookupResolver.skill(text).ifPresentOrElse(skill -> {
                if (skills.stream().noneMatch(own -> own.getCode().equals(skill.getCode()))) skills.add(skill);
            }, () -> unresolved.add(text));
        }
        String positionText = ToolArgs.text(args, "position");
        LookupValue position = lookupResolver.jobPosition(positionText).orElse(null);
        if (positionText != null && position == null) unresolved.add(positionText);
        String provinceText = ToolArgs.text(args, "province");
        Province province = lookupResolver.province(provinceText).orElse(null);
        if (provinceText != null && province == null) unresolved.add(provinceText);
        String workType = ToolArgs.oneOf(args, "work_type", WORK_TYPES);
        String jobType = ToolArgs.oneOf(args, "job_type", JOB_TYPES);
        Number salaryArg = ToolArgs.number(args, "min_salary");
        Long minSalary = salaryArg == null ? null : salaryArg.longValue();
        Number yearsArg = ToolArgs.number(args, "experience_years");
        Double experienceYears = yearsArg == null ? null : yearsArg.doubleValue();
        // Kỹ năng không có trong danh mục vẫn có thể nằm trong tiêu đề tin.
        String keyword = ToolArgs.text(args, "keyword");
        if (keyword == null && skills.isEmpty() && position == null && !unresolved.isEmpty()) {
            keyword = unresolved.get(0);
        }

        if (!skills.isEmpty()) applied.put("skills", skills.stream().map(skill -> LookupValueResponse.from(skill).getName()).toList());
        if (position != null) applied.put("position", LookupValueResponse.from(position).getName());
        if (province != null) applied.put("province", province.getName());
        if (keyword != null) applied.put("keyword", keyword);
        if (workType != null) applied.put("workType", workType);
        if (jobType != null) applied.put("jobType", jobType);
        if (minSalary != null) applied.put("minSalary", minSalary);
        if (experienceYears != null) applied.put("experienceYears", experienceYears);

        Map<Long, EmployerPostResponse> pool = new LinkedHashMap<>();
        List<String> skillQueries = skills.isEmpty() ? Collections.singletonList(null)
                : skills.stream().limit(MAX_SKILL_QUERIES).map(LookupValue::getCode).toList();
        for (String skillCode : skillQueries) {
            PublicPostFilterRequest filter = new PublicPostFilterRequest();
            filter.setSkillCode(skillCode);
            filter.setJobPositionCode(position == null ? null : position.getCode());
            filter.setProvinceCode(province == null ? null : province.getCode());
            filter.setKeyword(keyword);
            filter.setWorkType(workType);
            filter.setJobType(jobType);
            filter.setSize(POOL_SIZE);
            employerPostService.searchPublicPosts(filter).getContent().forEach(job -> pool.putIfAbsent(job.getId(), job));
        }

        Set<String> wantedCodes = skills.stream().map(LookupValue::getCode).collect(Collectors.toSet());
        List<EmployerPostResponse> matches = pool.values().stream()
                .filter(job -> salaryReaches(job.getSalary(), minSalary))
                .filter(job -> experienceFits(job, experienceYears))
                // Sắp xếp ổn định: cùng số kỹ năng trùng thì giữ thứ tự mới nhất của API tìm kiếm.
                .sorted(Comparator.comparingInt((EmployerPostResponse job) -> sharedSkills(job, wantedCodes).size()).reversed())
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

    /** Lương thỏa thuận hoặc chưa nhập không bị loại: chưa biết là thấp hơn. */
    static boolean salaryReaches(EmployerSalaryResponse salary, Long minSalary) {
        if (minSalary == null || salary == null || salary.getSalaryMode() == null
                || salary.getSalaryMode() == SalaryMode.NEGOTIABLE) {
            return true;
        }
        Integer top = salary.getSalaryMode() == SalaryMode.FIXED ? salary.getAmount() : salary.getMax();
        return top == null || top >= minSalary;
    }

    static boolean experienceFits(EmployerPostResponse job, Double years) {
        return years == null || job.getMinExperience() == null || job.getMinExperience() <= years;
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
