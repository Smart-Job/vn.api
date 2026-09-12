package org.backend.post.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.company.entity.Company;
import org.backend.company.enums.CompanyVerificationStatus;

@Getter
@Builder
public class EmployerPostCompanyResponse {

    private Long id;
    private String name;
    private String tradeName;
    private String logoUrl;
    private CompanyVerificationStatus verificationStatus;

    public static EmployerPostCompanyResponse from(Company company) {
        if (company == null) {
            return null;
        }

        return EmployerPostCompanyResponse.builder()
                .id(company.getId())
                .name(company.getName())
                .tradeName(company.getTradeName())
                .logoUrl(company.getLogoUrl())
                .verificationStatus(company.getVerificationStatus())
                .build();
    }
}
