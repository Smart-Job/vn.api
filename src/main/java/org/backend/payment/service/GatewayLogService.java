package org.backend.payment.service;

import lombok.RequiredArgsConstructor;
import org.backend.payment.entity.PaymentGatewayLog;
import org.backend.payment.enums.GatewayLogKind;
import org.backend.payment.enums.PaymentGatewayType;
import org.backend.payment.repository.PaymentGatewayLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Log thô từ cổng, commit riêng để vẫn còn khi xử lý nghiệp vụ rollback. */
@Service
@RequiredArgsConstructor
public class GatewayLogService {
    private static final int MAX_PAYLOAD = 4000;

    private final PaymentGatewayLogRepository repository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Long record(PaymentGatewayType gateway, GatewayLogKind kind, String orderCode, String payload,
                       Boolean signatureValid) {
        return repository.save(PaymentGatewayLog.builder().gateway(gateway).kind(kind)
                .orderCode(SubscriptionService.truncate(orderCode, 100))
                .payload(payload == null ? "" : SubscriptionService.truncate(payload, MAX_PAYLOAD))
                .signatureValid(signatureValid).build()).getId();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void result(Long logId, String code, String message) {
        if (logId == null) return;
        repository.findById(logId).ifPresent(log -> {
            log.setResultCode(code);
            log.setResultMessage(SubscriptionService.truncate(message, 255));
            repository.save(log);
        });
    }
}
