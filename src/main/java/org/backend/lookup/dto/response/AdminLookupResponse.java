package org.backend.lookup.dto.response;

import org.backend.lookup.constant.LookupTypes;
import org.backend.lookup.entity.LookupValue;

public record AdminLookupResponse(Long id, String type, String code, String name, String nameEn,
        String description, String descriptionEn, boolean active, Integer displayOrder, long version,
        boolean managed, boolean retirementAllowed) {
    public static AdminLookupResponse from(LookupValue v, long version) {
        boolean managed = LookupTypes.isManaged(v.getType());
        return new AdminLookupResponse(v.getId(), v.getType(), v.getCode(), v.getName(), v.getNameEn(),
                v.getDescription(), v.getDescriptionEn(), v.isActive(), v.getDisplayOrder(), version,
                managed, managed && !LookupTypes.isRequiredCode(v.getType(), v.getCode()));
    }
}
