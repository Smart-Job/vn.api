package org.backend.resume.dto.response;

import org.backend.resume.enums.ResumeSectionCode;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class ResumeSectionResponse {

    private String code;

    private String name;

    private String nameEn;

    private String kind;

    private boolean required;

    private int maxItems;

    public static ResumeSectionResponse from(ResumeSectionCode section) {
        return new ResumeSectionResponse(section.name(), section.getNameVi(), section.getNameEn(),
                section.isGeneric() ? "GENERIC" : "SYSTEM", section == ResumeSectionCode.PERSONAL,
                section.getMaxItems());
    }
}
