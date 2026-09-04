package org.backend.lookup.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.lookup.entity.LookupValue;

@Getter
@Builder
public class LookupValueResponse {

    private Long id;
    private String type;
    private String code;
    private String name;
    private String description;
    private Integer displayOrder;

    public static LookupValueResponse from(LookupValue lookupValue) {
        return LookupValueResponse.builder()
                .id(lookupValue.getId())
                .type(lookupValue.getType())
                .code(lookupValue.getCode())
                .name(lookupValue.getName())
                .description(lookupValue.getDescription())
                .displayOrder(lookupValue.getDisplayOrder())
                .build();
    }
}
