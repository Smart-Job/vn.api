package org.backend.company.dto.request.admin;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.backend.company.enums.CompanyVerificationStatus;

@Getter
@Setter
public class AdminUpdateCompanyVerificationStatusRequest {

    @NotNull(message = "Trạng thái xác minh không được để trống")
    private CompanyVerificationStatus verificationStatus;

    @Size(max = 500, message = "Ghi chú không được vượt quá 500 ký tự")
    private String note;
}
