package org.backend.post.service;

import org.backend.address.entity.Address;
import org.backend.post.entity.EmployerPost;
import org.backend.post.entity.EmployerPostSalary;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reviewable content; operational status and notification preferences do not change the content revision. */
public final class PostContent {
    private PostContent() { }
    public static Map<String, Object> snapshot(EmployerPost post) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("title", post.getTitle());
        values.put("description", post.getDescription());
        values.put("workType", post.getWorkType());
        values.put("jobType", post.getJobType());
        values.put("positions", post.getPositions());
        values.put("minExperience", post.getMinExperience());
        values.put("maxExperience", post.getMaxExperience());
        values.put("experienceLevelCode", post.getExperienceLevelCode());
        values.put("skillCodes", post.getSkillCodes() == null ? null : List.copyOf(post.getSkillCodes()));
        values.put("benefitCodes", post.getBenefitCodes() == null ? null : List.copyOf(post.getBenefitCodes()));
        values.put("jobPositionCode", post.getJobPositionCode());
        values.put("showContactInformation", post.isShowContactInformation());
        values.put("expireDate", post.getExpireDate() == null ? null : post.getExpireDate().toString());

        Map<String, Object> salarySnapshot = new LinkedHashMap<>();
        EmployerPostSalary salary = post.getSalary();
        if (salary != null) {
            salarySnapshot.put("mode", salary.getSalaryMode());
            salarySnapshot.put("target", salary.getSalaryTarget());
            salarySnapshot.put("min", salary.getMin());
            salarySnapshot.put("max", salary.getMax());
            salarySnapshot.put("amount", salary.getAmount());
            salarySnapshot.put("currency", salary.getCurrency());
            salarySnapshot.put("period", salary.getPeriod());
        }
        values.put("salary", salarySnapshot);

        Map<String, Object> locationSnapshot = new LinkedHashMap<>();
        Address location = post.getLocation();
        if (location != null) {
            locationSnapshot.put("detailAddress", location.getDetailAddress());
            locationSnapshot.put("provinceCode", location.getProvince() == null ? null : location.getProvince().getCode());
            locationSnapshot.put("wardCode", location.getWard() == null ? null : location.getWard().getCode());
            locationSnapshot.put("latitude", location.getLatitude());
            locationSnapshot.put("longitude", location.getLongitude());
        }
        values.put("location", locationSnapshot);
        return values;
    }
}
