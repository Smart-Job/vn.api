package org.backend.payment.repository;

import org.backend.payment.entity.PaymentGatewayLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PaymentGatewayLogRepository extends JpaRepository<PaymentGatewayLog, Long> {

    List<PaymentGatewayLog> findByOrderCodeOrderByCreatedAtAscIdAsc(String orderCode);
}
