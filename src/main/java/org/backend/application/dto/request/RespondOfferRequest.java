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
public class RespondOfferRequest {

    /** Lý do, chỉ dùng khi từ chối. */
    @Size(max = 500, message = "APPLICATION_VALID_OFFER_DECLINE_REASON_MAX_500")
    private String reason;

    /** Phiên bản của đề nghị ({@code ApplicationOfferResponse.version}) để không phản hồi bản NTD vừa sửa. */
    @NotNull(message = "APPLICATION_VALID_OFFER_VERSION_REQUIRED")
    private Long offerVersion;
}
