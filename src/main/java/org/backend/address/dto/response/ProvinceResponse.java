package org.backend.address.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.address.entity.Province;

@Getter
@Builder
public class ProvinceResponse implements java.io.Serializable {
    private static final long serialVersionUID = 1L;

    private Long code;
    private String name;
    private String nameEn;
    private String divisionType;

    public static ProvinceResponse from(Province province) {
        if (province == null) {
            return null;
        }

        return ProvinceResponse.builder()
                .code(province.getCode())
                .name(province.getName())
                .nameEn(province.getNameEn())
                .divisionType(province.getDivisionType())
                .build();
    }
}
