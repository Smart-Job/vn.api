package org.backend.application.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class WithdrawApplicationRequest {

    @Size(max = 500, message = "APPLICATION_VALID_WITHDRAW_REASON_MAX_500")
    private String withdrawReason;

    @NotNull(message = "APPLICATION_VALID_VERSION_REQUIRED")
    private Long version;
}
