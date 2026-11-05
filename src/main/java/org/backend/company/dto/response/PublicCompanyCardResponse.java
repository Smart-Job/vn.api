package org.backend.company.dto.response;

import org.backend.file.service.FileUrlResolver;

/** A compact, public company card for home and company search. */
public record PublicCompanyCardResponse(
        Long id,
        String name,
        String tradeName,
        String logoUrl,
        Long provinceCode,
        String provinceName,
        String planCode,
        String planName,
        String badgeLabel,
        int listingPriority,
        long openPostCount) {

    public PublicCompanyCardResponse {
        logoUrl = FileUrlResolver.absolute(logoUrl);
    }
}
