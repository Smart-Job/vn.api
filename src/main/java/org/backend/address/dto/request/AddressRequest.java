package org.backend.address.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AddressRequest {

    private Long id;

    @NotBlank(message = "COMPANY_VALID_ADDRESS_DETAIL_REQUIRED")
    @Size(max = 255, message = "COMPANY_VALID_ADDRESS_DETAIL_MAX_255")
    private String detailAddress;

    @NotNull(message = "COMPANY_VALID_ADDRESS_PROVINCE_REQUIRED")
    private Long provinceCode;

    @NotNull(message = "COMPANY_VALID_ADDRESS_WARD_REQUIRED")
    private Long wardCode;

    private Double longitude;

    private Double latitude;
}
