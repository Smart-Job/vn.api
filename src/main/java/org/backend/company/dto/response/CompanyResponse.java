package org.backend.company.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.address.dto.response.AddressResponse;
import org.backend.company.entity.Company;
import org.backend.company.enums.CompanyType;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.file.service.FileUrlResolver;

import java.util.List;

@Getter
@Builder
public class CompanyResponse {

    private Long id;
    private Long ownerUserId;
    private CompanyType companyType;
    private String taxCode;
    private String name;
    private String tradeName;
    private boolean tradeNameSameAsRegisteredName;
    private String website;
    private boolean noWebsite;
    private List<String> activityFieldCodes;
    private String mainActivityCode;
    private String market;
    private String targetCustomers;
    private String phone;
    private AddressResponse address;
    private Long logoFileId;
    private String logoUrl;
    private boolean noLogo;
    private String description;
    private String employeeBenefits;
    private List<Long> imageFileIds;
    private List<String> imageUrls;
    private CompanyVerificationStatus verificationStatus;
    private CompanyVerificationRequestResponse latestVerificationRequest;

    public static CompanyResponse from(Company company) {
        return from(company, null);
    }

    public static CompanyResponse from(Company company, CompanyVerificationRequestResponse latestVerificationRequest) {
        if (company == null) {
            return null;
        }

        return CompanyResponse.builder()
                .id(company.getId())
                .ownerUserId(company.getOwner().getId())
                .companyType(company.getCompanyType())
                .taxCode(company.getTaxCode())
                .name(company.getName())
                .tradeName(company.getTradeName())
                .tradeNameSameAsRegisteredName(company.isTradeNameSameAsRegisteredName())
                .website(company.getWebsite())
                .noWebsite(company.isNoWebsite())
                .activityFieldCodes(company.getActivityFieldCodes() == null ? List.of() : List.copyOf(company.getActivityFieldCodes()))
                .mainActivityCode(company.getMainActivityCode())
                .market(company.getMarket())
                .targetCustomers(company.getTargetCustomers())
                .phone(company.getPhone())
                .address(AddressResponse.from(company.getAddress()))
                .logoFileId(company.getLogoFileId())
                .logoUrl(FileUrlResolver.absolute(company.getLogoUrl()))
                .noLogo(company.isNoLogo())
                .description(company.getDescription())
                .employeeBenefits(company.getEmployeeBenefits())
                .imageFileIds(company.getImageFileIds() == null ? List.of() : List.copyOf(company.getImageFileIds()))
                .imageUrls(FileUrlResolver.absolute(company.getImageUrls()))
                .verificationStatus(company.getVerificationStatus())
                .latestVerificationRequest(latestVerificationRequest)
                .build();
    }
}
