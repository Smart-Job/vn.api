package org.backend.post.dto.request;

import lombok.Getter;
import lombok.Setter;
import org.backend.common.dto.BaseFilter;
import org.backend.common.specification.Condition;
import org.backend.common.specification.SpecificationUtil;
import org.backend.common.specification.Where;
import org.backend.post.entity.EmployerPost;
import org.backend.post.enums.PostStatus;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

@Getter
@Setter
public class EmployerPostFilterRequest extends BaseFilter<EmployerPost> {

    private String keyword;
    private PostStatus status;
    private Long companyId;
    private Long employerId;

    @Override
    public Specification<EmployerPost> toSpecification() {
        Condition condition = new Condition()
                .append(new Where("company.id", companyId))
                .append(new Where("employer.id", employerId))
                .append(new Where("status", status));
        return SpecificationUtil.<EmployerPost>bySearchQuery(condition)
                .and(createdAtSpecification())
                .and(SpecificationUtil.likeIgnoreCase(keyword,
                        "title", "description", "company.name", "employer.email", "employer.fullName"));
    }

    @Override
    protected Sort sort() {
        return Sort.by(Sort.Direction.DESC, LAST_MODIFIED_AT);
    }
}
