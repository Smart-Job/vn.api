package org.backend.company.dto.response.admin;

/** Decision data only. Histories are loaded through the existing dedicated Admin history API. */
public record AdminCompanyVerificationDossierResponse(AdminCompanyDetailResponse company,
        AdminCompanyVerificationRequestResponse verificationRequest) { }
