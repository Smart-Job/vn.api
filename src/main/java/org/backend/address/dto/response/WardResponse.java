package org.backend.address.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.address.entity.Ward;

@Getter
@Builder
public class WardResponse implements java.io.Serializable {
    private static final long serialVersionUID = 1L;

    private Long code;
    private String name;
    private String nameEn;
    private String divisionType;
    private Long provinceCode;

    public static WardResponse from(Ward ward) {
        if (ward == null) {
            return null;
        }

        return WardResponse.builder()
                .code(ward.getCode())
                .name(ward.getName())
                .nameEn(ward.getNameEn())
                .divisionType(ward.getDivisionType())
                .provinceCode(ward.getProvince() == null ? null : ward.getProvince().getCode())
                .build();
    }
}
