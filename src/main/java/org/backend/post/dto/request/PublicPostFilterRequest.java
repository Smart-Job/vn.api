package org.backend.post.dto.request;

import lombok.Getter;
import lombok.Setter;
import org.backend.common.dto.BaseFilter;
import org.backend.common.specification.Condition;
import org.backend.common.specification.SpecificationUtil;
import org.backend.common.specification.Where;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.post.entity.EmployerPost;
import org.backend.post.enums.PostStatus;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.Locale;

@Getter
@Setter
public class PublicPostFilterRequest extends BaseFilter<EmployerPost> {

    private String keyword;
    private String jobPositionCode;
    private String experienceLevelCode;
    private String workType;
    private String jobType;

    @Override
    public Specification<EmployerPost> toSpecification() {
        Condition condition = new Condition()
                .append(new Where("status", PostStatus.ACTIVE))
                .append(new Where("company.verificationStatus", CompanyVerificationStatus.VERIFIED))
                .append(new Where("jobPositionCode", upper(jobPositionCode)))
                .append(new Where("experienceLevelCode", upper(experienceLevelCode)))
                .append(new Where("workType", workType == null ? null : workType.trim()))
                .append(new Where("jobType", jobType == null ? null : jobType.trim()));
        Specification<EmployerPost> openNow = (root, query, cb) -> {
            Instant now = Instant.now();
            return cb.and(
                    cb.or(cb.isNull(root.get("activeDate")), cb.lessThanOrEqualTo(root.get("activeDate"), now)),
                    cb.or(cb.isNull(root.get("expireDate")), cb.greaterThan(root.get("expireDate"), now)));
        };
        return SpecificationUtil.<EmployerPost>bySearchQuery(condition)
                .and(openNow)
                .and(SpecificationUtil.likeIgnoreCase(keyword, "title", "company.name"));
    }

    @Override
    protected Sort sort() {
        return Sort.by(Sort.Direction.DESC, "activeDate", ID);
    }

    private String upper(String code) {
        return code == null ? null : code.trim().toUpperCase(Locale.ROOT);
    }
}
