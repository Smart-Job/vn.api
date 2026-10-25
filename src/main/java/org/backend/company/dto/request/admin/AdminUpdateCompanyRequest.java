package org.backend.company.dto.request.admin;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Getter;
import lombok.Setter;
import org.backend.company.dto.request.UpdateCompanyRequest;

@Getter
@Setter
public class AdminUpdateCompanyRequest extends UpdateCompanyRequest {
    @NotNull
    @PositiveOrZero
    private Long expectedVersion;
}
