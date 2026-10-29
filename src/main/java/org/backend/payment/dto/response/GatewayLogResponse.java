package org.backend.payment.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.payment.entity.PaymentGatewayLog;
import org.backend.payment.enums.GatewayLogKind;

import java.time.Instant;

@Getter
@Builder
public class GatewayLogResponse {
    private Long id;
    private GatewayLogKind kind;
    private String payload;
    private Boolean signatureValid;
    private String resultCode;
    private String resultMessage;
    private Instant createdAt;

    public static GatewayLogResponse from(PaymentGatewayLog log) {
        return GatewayLogResponse.builder().id(log.getId()).kind(log.getKind()).payload(log.getPayload())
                .signatureValid(log.getSignatureValid()).resultCode(log.getResultCode())
                .resultMessage(log.getResultMessage()).createdAt(log.getCreatedAt()).build();
    }
}
