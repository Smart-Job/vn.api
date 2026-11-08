package org.backend.notification.inapp.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;
import org.backend.common.dto.BaseFilter;
import org.backend.common.specification.Condition;
import org.backend.common.specification.SpecificationUtil;
import org.backend.common.specification.Where;
import org.backend.notification.inapp.entity.Notification;
import org.backend.notification.inapp.enums.NotificationTargetType;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

@Getter
@Setter
public class NotificationFilterRequest extends BaseFilter<Notification> {

    /** true: chỉ thông báo chưa đọc. */
    private Boolean unreadOnly;

    private NotificationTargetType targetType;

    @JsonIgnore
    private Long recipientId;

    @Override
    public Specification<Notification> toSpecification() {
        Specification<Notification> specification = SpecificationUtil.<Notification>bySearchQuery(new Condition()
                .append(new Where("recipientId", recipientId))
                .append(new Where("targetType", targetType))).and(createdAtSpecification());
        if (Boolean.TRUE.equals(unreadOnly)) {
            specification = specification.and((root, query, cb) -> cb.isNull(root.get("readAt")));
        }
        return specification;
    }

    @Override
    protected Sort sort() {
        return Sort.by(Sort.Direction.DESC, ID);
    }
}
