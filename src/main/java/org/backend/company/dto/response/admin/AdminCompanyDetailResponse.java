package org.backend.company.dto.response.admin;

import lombok.Builder;
import lombok.Getter;
import org.backend.address.dto.response.AddressResponse;
import org.backend.company.entity.Company;
import org.backend.company.entity.CompanyVerificationRequest;
import org.backend.company.enums.CompanyType;
import org.backend.company.enums.CompanyVerificationRequestStatus;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.file.service.FileUrlResolver;

import java.time.Instant;
import java.util.List;

@Getter
@Builder
public class AdminCompanyDetailResponse {

    private Long id;
    private long version;
    private Long ownerUserId;
    private String ownerEmail;
    private String ownerFullName;
    private CompanyType companyType;
    private String taxCode;
    private String name;
    private String tradeName;
    private boolean tradeNameSameAsRegisteredName;
    private String tradeLicenseUrl;
    private String website;
    private boolean noWebsite;
    private List<String> activityFieldCodes;
    private String mainActivityCode;
    private String market;
    private String targetCustomers;
    private String phone;
    private AddressResponse address;
    private String logoUrl;
    private Long logoFileId;
    private boolean noLogo;
    private String description;
    private String employeeBenefits;
    private List<String> imageUrls;
    private List<Long> imageFileIds;
    private CompanyVerificationStatus verificationStatus;
    private String verificationNote;
    private Long latestVerificationRequestId;
    private CompanyVerificationRequestStatus latestVerificationRequestStatus;
    private Instant latestVerificationSubmittedAt;
    private Instant latestVerificationReviewedAt;
    private Instant createdAt;
    private Instant updatedAt;

    public static AdminCompanyDetailResponse from(Company company, CompanyVerificationRequest latestRequest) {
        return from(company, latestRequest, 0L, null);
    }

    public static AdminCompanyDetailResponse from(Company company, CompanyVerificationRequest latestRequest, String verificationNote) {
        return from(company, latestRequest, 0L, verificationNote);
    }

    public static AdminCompanyDetailResponse from(Company company, CompanyVerificationRequest latestRequest,
                                                   long version, String verificationNote) {
        return from(company, latestRequest, version, verificationNote, company.getMarket(), company.getTargetCustomers());
    }

    public static AdminCompanyDetailResponse from(Company company, CompanyVerificationRequest latestRequest,
                                                   long version, String verificationNote,
                                                   String market, String targetCustomers) {
        return AdminCompanyDetailResponse.builder()
                .id(company.getId())
                .version(version)
                .ownerUserId(company.getOwner() == null ? null : company.getOwner().getId())
                .ownerEmail(company.getOwner() == null ? null : company.getOwner().getEmail())
                .ownerFullName(company.getOwner() == null ? null : company.getOwner().getFullName())
                .companyType(company.getCompanyType())
                .taxCode(company.getTaxCode())
                .name(company.getName())
                .tradeName(company.getTradeName())
                .tradeNameSameAsRegisteredName(company.isTradeNameSameAsRegisteredName())
                .tradeLicenseUrl(latestRequest == null ? null : FileUrlResolver.absolute(latestRequest.getBusinessRegistrationDocumentUrl()))
                .website(company.getWebsite())
                .noWebsite(company.isNoWebsite())
                .activityFieldCodes(company.getActivityFieldCodes() == null ? List.of() : List.copyOf(company.getActivityFieldCodes()))
                .mainActivityCode(company.getMainActivityCode())
                .market(market)
                .targetCustomers(targetCustomers)
                .phone(company.getPhone())
                .address(AddressResponse.from(company.getAddress()))
                .logoUrl(FileUrlResolver.absolute(company.getLogoUrl()))
                .logoFileId(company.getLogoFileId())
                .noLogo(company.isNoLogo())
                .description(company.getDescription())
                .employeeBenefits(company.getEmployeeBenefits())
                .imageUrls(FileUrlResolver.absolute(company.getImageUrls()))
                .imageFileIds(company.getImageFileIds() == null ? List.of() : List.copyOf(company.getImageFileIds()))
                .verificationStatus(company.getVerificationStatus())
                .verificationNote(verificationNote)
                .latestVerificationRequestId(latestRequest == null ? null : latestRequest.getId())
                .latestVerificationRequestStatus(latestRequest == null ? null : latestRequest.getStatus())
                .latestVerificationSubmittedAt(latestRequest == null ? null : latestRequest.getSubmittedAt())
                .latestVerificationReviewedAt(latestRequest == null ? null : latestRequest.getReviewedAt())
                .createdAt(company.getCreatedAt())
                .updatedAt(company.getLastModifiedAt())
                .build();
    }
}
