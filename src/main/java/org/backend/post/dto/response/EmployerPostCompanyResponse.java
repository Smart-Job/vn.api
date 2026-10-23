package org.backend.post.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.company.entity.Company;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.file.service.FileUrlResolver;

@Getter
@Builder
public class EmployerPostCompanyResponse implements java.io.Serializable {
    private static final long serialVersionUID = 1L;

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
                .logoUrl(FileUrlResolver.absolute(company.getLogoUrl()))
                .verificationStatus(company.getVerificationStatus())
                .build();
    }
}
