package org.backend.application.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;
import org.backend.application.entity.ApplicationOffer;
import org.backend.application.enums.OfferStatus;

import java.time.Instant;
import java.time.LocalDate;

@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApplicationOfferResponse {
    private Long id;
    private String position;
    private Long salary;
    private LocalDate startDate;
    private String note;
    private Instant expiresAt;
    private OfferStatus status;
    /** {@code SENT} và đã quá {@code expiresAt}: ứng viên không chấp nhận được, NTD gửi lại với hạn mới. */
    private boolean expired;
    private Instant sentAt;
    private Instant respondedAt;
    private String declineReason;
    private Long version;

    public static ApplicationOfferResponse from(ApplicationOffer offer, Instant now) {
        return ApplicationOfferResponse.builder()
                .id(offer.getId())
                .position(offer.getPosition())
                .salary(offer.getSalary())
                .startDate(offer.getStartDate())
                .note(offer.getNote())
                .expiresAt(offer.getExpiresAt())
                .status(offer.getStatus())
                .expired(offer.isExpired(now))
                .sentAt(offer.getSentAt())
                .respondedAt(offer.getRespondedAt())
                .declineReason(offer.getDeclineReason())
                .version(offer.getVersion())
                .build();
    }
}
