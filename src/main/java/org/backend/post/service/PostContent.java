package org.backend.post.service;

import org.backend.post.entity.EmployerPost;
import java.util.LinkedHashMap;
import java.util.Map;

/** Reviewable content; operational status and notification preferences do not change the content revision. */
public final class PostContent {
    private PostContent() { }
    public static Map<String, Object> snapshot(EmployerPost p) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("title", p.getTitle()); values.put("description", p.getDescription());
        values.put("workType", p.getWorkType()); values.put("jobType", p.getJobType());
        values.put("positions", p.getPositions()); values.put("minExperience", p.getMinExperience());
        values.put("maxExperience", p.getMaxExperience()); values.put("experienceLevelCode", p.getExperienceLevelCode());
        values.put("skillCodes", p.getSkillCodes() == null ? null : java.util.List.copyOf(p.getSkillCodes()));
        values.put("benefitCodes", p.getBenefitCodes() == null ? null : java.util.List.copyOf(p.getBenefitCodes()));
        values.put("jobPositionCode", p.getJobPositionCode()); values.put("showContactInformation", p.isShowContactInformation());
        values.put("expireDate", p.getExpireDate() == null ? null : p.getExpireDate().toString());
        Map<String, Object> salary = new LinkedHashMap<>();
        if (p.getSalary() != null) {
            var s = p.getSalary();
            salary.put("mode", s.getSalaryMode()); salary.put("target", s.getSalaryTarget());
            salary.put("min", s.getMin()); salary.put("max", s.getMax()); salary.put("amount", s.getAmount());
            salary.put("currency", s.getCurrency()); salary.put("period", s.getPeriod());
        }
        values.put("salary", salary);
        Map<String, Object> location = new LinkedHashMap<>();
        if (p.getLocation() != null) {
            var a = p.getLocation();
            location.put("detailAddress", a.getDetailAddress());
            location.put("provinceCode", a.getProvince() == null ? null : a.getProvince().getCode());
            location.put("wardCode", a.getWard() == null ? null : a.getWard().getCode());
            location.put("latitude", a.getLatitude()); location.put("longitude", a.getLongitude());
        }
        values.put("location", location);
        return values;
    }
}
