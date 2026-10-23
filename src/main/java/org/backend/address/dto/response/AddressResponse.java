package org.backend.address.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.address.entity.Address;

@Getter
@Builder
public class AddressResponse implements java.io.Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;
    private String detailAddress;
    private Double longitude;
    private Double latitude;
    private WardResponse ward;
    private ProvinceResponse province;

    public static AddressResponse from(Address address) {
        if (address == null) {
            return null;
        }

        return AddressResponse.builder()
                .id(address.getId())
                .detailAddress(address.getDetailAddress())
                .longitude(address.getLongitude())
                .latitude(address.getLatitude())
                .ward(WardResponse.from(address.getWard()))
                .province(ProvinceResponse.from(address.getProvince()))
                .build();
    }
}
