package org.backend.payment.service;

import lombok.RequiredArgsConstructor;
import org.backend.audit.AdminAuditService;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.company.entity.Company;
import org.backend.company.repository.CompanyRepository;
import org.backend.payment.dto.response.GatewayLogResponse;
import org.backend.payment.dto.response.PaymentOrderResponse;
import org.backend.payment.entity.PaymentOrder;
import org.backend.payment.enums.GatewayResultType;
import org.backend.payment.permissions.PaymentPermission;
import org.backend.payment.repository.PaymentGatewayLogRepository;
import org.backend.payment.repository.PaymentOrderRepository;
import org.backend.role.service.AdminAccessPolicy;
import org.backend.user.entity.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AdminPaymentOrderService {
    private final PaymentOrderRepository orderRepository;
    private final PaymentGatewayLogRepository logRepository;
    private final CompanyRepository companyRepository;
    private final AdminAccessPolicy access;
    private final AdminAuditService auditService;

    @Transactional(readOnly = true)
    public User requireRequeryAccess(String code) {
        User actor = access.requireAdmin(PaymentPermission.PAYMENT_ADMIN_WALLET_ADJUST);
        orderRepository.findByCode(code)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.PAYMENT_ORDER_NOT_FOUND));
        return actor;
    }

    @Transactional
    public void recordRequery(User actor, String code, GatewayResultType result) {
        Long orderId = orderRepository.findByCode(code).map(PaymentOrder::getId).orElse(null);
        auditService.record(actor, "PAYMENT_ORDER_REQUERY", "PAYMENT_ORDER", orderId, Map.of(),
                Map.of("result", result == null ? "NOT_PENDING" : result.name()));
    }

    @Transactional(readOnly = true)
    public PaymentOrderResponse getOrder(String code) {
        access.requireAdmin(PaymentPermission.PAYMENT_ADMIN_READ);
        PaymentOrder order = orderRepository.findByCode(code)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.PAYMENT_ORDER_NOT_FOUND));
        String companyName = companyRepository.findAllById(List.of(order.getCompanyId())).stream()
                .filter(company -> company.getName() != null)
                .map(Company::getName)
                .findFirst().orElse(null);
        return PaymentOrderResponse.forAdmin(order)
                .companyName(companyName)
                .gatewayLogs(logRepository.findByOrderCodeOrderByCreatedAtAscIdAsc(code).stream()
                        .map(GatewayLogResponse::from).toList())
                .build();
    }
}
