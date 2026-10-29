package org.backend.payment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import org.backend.payment.enums.GatewayLogKind;
import org.backend.payment.enums.PaymentGatewayType;

/** Dữ liệu thô từ cổng (IPN / Return / QueryDR) để đối soát; không chứa HashSecret. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "payment_gateway_logs")
public class PaymentGatewayLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentGatewayType gateway;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private GatewayLogKind kind;

    @Column(name = "order_code", length = 100)
    private String orderCode;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String payload;

    @Column(name = "signature_valid")
    private Boolean signatureValid;

    @Column(name = "result_code", length = 10)
    private String resultCode;

    @Column(name = "result_message", length = 255)
    private String resultMessage;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
