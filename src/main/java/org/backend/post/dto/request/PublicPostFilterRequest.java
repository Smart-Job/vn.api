package org.backend.post.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import org.backend.common.dto.BaseFilter;
import org.backend.common.specification.Condition;
import org.backend.common.specification.Operator;
import org.backend.common.specification.SpecificationUtil;
import org.backend.common.specification.Where;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.post.entity.EmployerPost;
import org.backend.post.enums.PostStatus;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Getter
@Setter
public class PublicPostFilterRequest extends BaseFilter<EmployerPost> {

    private String keyword;
    private String jobPositionCode;
    private String experienceLevelCode;
    private String workType;
    private String jobType;
    /** Home-screen category, see JobCategoryCatalog. Resolved by the service into job position codes. */
    private String categoryCode;
    private Long provinceCode;
    private String skillCode;

    @JsonIgnore
    @Setter(AccessLevel.NONE)
    private List<String> categoryJobPositionCodes;

    public void applyCategoryJobPositionCodes(List<String> codes) {
        this.categoryJobPositionCodes = codes == null ? null : List.copyOf(codes);
    }

    @Override
    public Specification<EmployerPost> toSpecification() {
        Condition condition = new Condition()
                .append(new Where("status", PostStatus.ACTIVE))
                .append(new Where("company.verificationStatus", CompanyVerificationStatus.VERIFIED))
                .append(new Where("jobPositionCode", upper(jobPositionCode)))
                .append(new Where("experienceLevelCode", upper(experienceLevelCode)))
                .append(new Where("workType", workType == null ? null : workType.trim()))
                .append(new Where("jobType", jobType == null ? null : jobType.trim()))
                .append(new Where("jobPositionCode", Operator.IN, categoryJobPositionCodes))
                .append(new Where("location.province.code", provinceCode));
        return SpecificationUtil.<EmployerPost>bySearchQuery(condition)
                .and(org.backend.post.service.PostPublicationPolicy.openSpecification(Instant.now()))
                .and(SpecificationUtil.likeIgnoreCase(keyword, "title", "company.name"))
                .and(hasSkill(upper(skillCode)));
    }

    // skill_codes is a JSON array in a TEXT column, so match the quoted code.
    private static Specification<EmployerPost> hasSkill(String code) {
        if (code == null || code.isEmpty()) {
            return null;
        }
        String pattern = "%\"" + code.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "\"%";
        return (root, query, cb) -> cb.like(root.get("skillCodes").as(String.class), pattern, '\\');
    }

    @Override
    protected Sort sort() {
        // Tin của gói cao hơn lên trước (vip-subscription-design.md §3.6), rồi tin mới nhất.
        return Sort.by(Sort.Direction.DESC, "listingPriority", "activeDate", ID);
    }

    private String upper(String code) {
        return code == null ? null : code.trim().toUpperCase(Locale.ROOT);
    }
}
