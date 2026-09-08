package org.backend.company.dto.response.admin;

import lombok.Builder;
import lombok.Getter;
import org.backend.company.entity.Company;
import org.backend.company.enums.CompanyType;
import org.backend.company.enums.CompanyVerificationStatus;

import java.time.Instant;

@Getter
@Builder
public class AdminCompanySummaryResponse {

    private Long id;
    private String name;
    private String tradeName;
    private String taxCode;
    private CompanyType companyType;
    private CompanyVerificationStatus verificationStatus;
    private Long ownerUserId;
    private String ownerEmail;
    private String ownerFullName;
    private String provinceName;
    private String wardName;
    private String detailAddress;
    private Instant createdAt;
    private Instant updatedAt;

    public static AdminCompanySummaryResponse from(Company company) {
        return AdminCompanySummaryResponse.builder()
                .id(company.getId())
                .name(company.getName())
                .tradeName(company.getTradeName())
                .taxCode(company.getTaxCode())
                .companyType(company.getCompanyType())
                .verificationStatus(company.getVerificationStatus())
                .ownerUserId(company.getOwner() == null ? null : company.getOwner().getId())
                .ownerEmail(company.getOwner() == null ? null : company.getOwner().getEmail())
                .ownerFullName(company.getOwner() == null ? null : company.getOwner().getFullName())
                .provinceName(company.getAddress() == null || company.getAddress().getProvince() == null ? null : company.getAddress().getProvince().getName())
                .wardName(company.getAddress() == null || company.getAddress().getWard() == null ? null : company.getAddress().getWard().getName())
                .detailAddress(company.getAddress() == null ? null : company.getAddress().getDetailAddress())
                .createdAt(company.getCreatedAt())
                .updatedAt(company.getLastModifiedAt())
                .build();
    }
}
