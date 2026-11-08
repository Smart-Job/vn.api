package org.backend.agent.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.backend.agent.entity.Conversation;
import org.backend.common.dto.BaseFilter;
import org.backend.common.specification.Condition;
import org.backend.common.specification.SpecificationUtil;
import org.backend.common.specification.Where;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

@Getter
@Setter
public class ConversationFilterRequest extends BaseFilter<Conversation> {
    private static final String LAST_MESSAGE_AT = "lastMessageAt";

    /** Tìm theo tiêu đề đoạn chat. */
    @Size(max = 100, message = "AGENT_VALID_KEYWORD_MAX_100")
    private String keyword;

    @JsonIgnore
    private Long userId;

    @Override
    public Specification<Conversation> toSpecification() {
        return SpecificationUtil.<Conversation>bySearchQuery(new Condition().append(new Where("userId", userId)))
                .and(createdAtSpecification())
                .and(SpecificationUtil.likeIgnoreCase(keyword, "title"));
    }

    @Override
    protected Sort sort() {
        return Sort.by(Sort.Direction.DESC, LAST_MESSAGE_AT, ID);
    }
}
