package org.backend.company.permissions;

import lombok.Getter;
import org.backend.permission.permissions.AppPermission;

@Getter
public enum CompanyPermission implements AppPermission {
    COMPANY_VERIFICATION_READ("company_verification_read"),
    COMPANY_VERIFICATION_REVIEW("company_verification_review");

    private final String value;

    CompanyPermission(String value) {
        this.value = value;
    }
}
