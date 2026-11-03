package org.backend.agent.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.backend.home.dto.response.HomeJobResponse;
import org.backend.lookup.dto.response.LookupValueResponse;
import org.backend.post.dto.response.EmployerPostResponse;
import org.backend.post.dto.response.EmployerSalaryResponse;

import java.util.List;

/**
 * Bản rút gọn của một tin tuyển dụng gửi cho model: không có mô tả dài để prompt nhỏ và nhanh.
 * Không có matchScore: điểm chỉ để BE xếp thứ tự, model không được nêu điểm hay phần trăm với người dùng.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AgentJobSummary(Long id, String title, String company, String province, String workType, String jobType,
                              Salary salary, Integer minExperience, Integer maxExperience, String experienceLevel,
                              List<String> skills, List<String> matchedSkills) {

    public static AgentJobSummary from(HomeJobResponse card) {
        EmployerPostResponse job = card.job();
        var location = job.getLocation();
        return new AgentJobSummary(job.getId(), job.getTitle(),
                job.getCompany() == null ? null : job.getCompany().getName(),
                location == null || location.getProvince() == null ? null : location.getProvince().getName(),
                job.getWorkType(), job.getJobType(), Salary.from(job.getSalary()),
                job.getMinExperience(), job.getMaxExperience(),
                job.getExperienceLevel() == null ? null : job.getExperienceLevel().getName(),
                job.getSkills() == null ? List.of() : job.getSkills().stream().map(LookupValueResponse::getName).toList(),
                card.matchedSkills() == null || card.matchedSkills().isEmpty() ? null : card.matchedSkills());
    }

    /** mode: NEGOTIABLE (thỏa thuận), RANGE (min–max) hoặc FIXED (amount); số tiền đầy đủ, vd 15000000 VND/MONTH. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Salary(String mode, Integer min, Integer max, Integer amount, String currency, String period) {

        static Salary from(EmployerSalaryResponse salary) {
            if (salary == null) {
                return null;
            }
            return new Salary(salary.getSalaryMode() == null ? null : salary.getSalaryMode().name(), salary.getMin(),
                    salary.getMax(), salary.getAmount(), salary.getCurrency(), salary.getPeriod());
        }
    }
}
