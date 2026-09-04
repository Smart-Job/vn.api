package org.backend.company.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.address.dto.request.AddressRequest;
import org.backend.company.enums.CompanyType;

import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateCompanyRequest {

    @NotNull(message = "COMPANY_VALID_TYPE_REQUIRED")
    private CompanyType companyType;

    @NotBlank(message = "COMPANY_VALID_TAX_CODE_REQUIRED")
    @Size(max = 50, message = "COMPANY_VALID_TAX_CODE_MAX_50")
    private String taxCode;

    @NotBlank(message = "COMPANY_VALID_NAME_REQUIRED")
    @Size(max = 150, message = "COMPANY_VALID_NAME_MAX_150")
    private String name;

    @Size(max = 150, message = "COMPANY_VALID_TRADE_NAME_MAX_150")
    private String tradeName;

    private boolean tradeNameSameAsRegisteredName;

    @Size(max = 500, message = "COMPANY_VALID_TRADE_LICENSE_URL_MAX_500")
    private String tradeLicenseUrl;

    @Size(max = 255, message = "COMPANY_VALID_WEBSITE_MAX_255")
    private String website;

    private boolean noWebsite;

    @NotEmpty(message = "COMPANY_VALID_ACTIVITY_FIELDS_REQUIRED")
    @Size(max = 20, message = "COMPANY_VALID_ACTIVITY_FIELDS_MAX_20")
    private List<@Size(max = 50, message = "COMPANY_VALID_ACTIVITY_FIELD_CODE_MAX_50") String> activityFieldCodes;

    @NotBlank(message = "COMPANY_VALID_MAIN_ACTIVITY_REQUIRED")
    @Size(max = 50, message = "COMPANY_VALID_MAIN_ACTIVITY_CODE_MAX_50")
    private String mainActivityCode;

    @Size(max = 100, message = "COMPANY_VALID_MARKET_MAX_100")
    private String market;

    @Size(max = 100, message = "COMPANY_VALID_TARGET_CUSTOMERS_MAX_100")
    private String targetCustomers;

    @Size(max = 30, message = "COMPANY_VALID_PHONE_MAX_30")
    private String phone;

    @Valid
    @NotNull(message = "COMPANY_VALID_ADDRESS_REQUIRED")
    private AddressRequest address;

    @Size(max = 500, message = "COMPANY_VALID_LOGO_URL_MAX_500")
    private String logoUrl;

    private boolean noLogo;

    @NotBlank(message = "COMPANY_VALID_DESCRIPTION_REQUIRED")
    @Size(max = 10000, message = "COMPANY_VALID_DESCRIPTION_MAX_10000")
    private String description;

    @Size(max = 10000, message = "COMPANY_VALID_EMPLOYEE_BENEFITS_MAX_10000")
    private String employeeBenefits;

    @Size(max = 10, message = "COMPANY_VALID_IMAGE_URLS_MAX_10")
    private List<@Size(max = 500, message = "COMPANY_VALID_IMAGE_URL_MAX_500") String> imageUrls;
}
