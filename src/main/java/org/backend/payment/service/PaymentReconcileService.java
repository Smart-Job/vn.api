package org.backend.payment.service;

import lombok.extern.slf4j.Slf4j;
import org.backend.payment.config.PaymentProperties;
import org.backend.payment.entity.PaymentOrder;
import org.backend.payment.enums.GatewayLogKind;
import org.backend.payment.enums.GatewayResultType;
import org.backend.payment.enums.PaymentCompletionSource;
import org.backend.payment.enums.PaymentGatewayType;
import org.backend.payment.enums.PaymentOrderStatus;
import org.backend.payment.gateway.GatewayPaymentResult;
import org.backend.payment.gateway.PaymentGatewayClient;
import org.backend.payment.gateway.vnpay.VnPayClient;
import org.backend.payment.repository.PaymentOrderRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Đối soát đơn PENDING bằng QueryDR (plan v2 cổng E). Gọi cổng <b>ngoài</b> transaction, sau đó mở transaction mới,
 * khóa đơn và kiểm lại trạng thái. Lỗi mạng / chữ ký / 94 không bao giờ làm đơn thành FAILED hay EXPIRED.
 */
@Slf4j
@Service
public class PaymentReconcileService {
    private static final int BATCH = 50;
    private static final int MAX_ATTEMPTS_BEFORE_ALERT = 12;
    private static final String SERVER_IP = "127.0.0.1";

    private final PaymentOrderRepository orderRepository;
    private final PaymentResultProcessor resultProcessor;
    private final GatewayLogService gatewayLogService;
    private final PaymentProperties properties;
    private final Clock clock;
    private final TransactionTemplate transaction;
    private final String expectedVnPayMerchant;
    private final Map<PaymentGatewayType, PaymentGatewayClient> gateways = new EnumMap<>(PaymentGatewayType.class);

    public PaymentReconcileService(PaymentOrderRepository orderRepository, PaymentResultProcessor resultProcessor,
                                   GatewayLogService gatewayLogService, PaymentProperties properties, Clock clock,
                                   PlatformTransactionManager transactionManager, VnPayClient vnPayClient,
                                   List<PaymentGatewayClient> clients) {
        this.orderRepository = orderRepository;
        this.resultProcessor = resultProcessor;
        this.gatewayLogService = gatewayLogService;
        this.properties = properties;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
        this.expectedVnPayMerchant = vnPayClient.expectedTmnCode();
        clients.forEach(client -> gateways.put(client.type(), client));
    }

    /** Một lượt job: đơn tạo quá {@code query-after-minutes} và chưa hỏi trong 5 phút gần nhất. */
    public int reconcileDue() {
        Instant now = clock.instant();
        List<String> codes = orderRepository.findReconcileCandidates(
                now.minus(properties.getQueryAfterMinutes(), ChronoUnit.MINUTES),
                now.minus(properties.getReconcileInterval()).plusSeconds(30), PageRequest.of(0, BATCH));
        int processed = 0;
        for (String code : codes) {
            try {
                reconcile(code);
                processed++;
            } catch (RuntimeException exception) {
                log.error("Cannot reconcile payment order {}", code, exception);
            }
        }
        return processed;
    }

    /** Hỏi lại cổng cho một đơn (job hoặc admin bấm "Kiểm tra lại"). Đơn không còn PENDING → null. */
    public GatewayResultType reconcile(String code) {
        PaymentOrder snapshot = orderRepository.findByCode(code).orElse(null);
        if (snapshot == null || snapshot.getStatus() != PaymentOrderStatus.PENDING) {
            return null;
        }
        PaymentGatewayClient client = gateways.get(snapshot.getGateway());
        GatewayPaymentResult result = client == null
                ? GatewayPaymentResult.of(code, GatewayResultType.QUERY_ERROR, "gateway-missing")
                : client.query(snapshot, SERVER_IP);
        if (snapshot.getGateway() == PaymentGatewayType.VNPAY) {
            gatewayLogService.record(PaymentGatewayType.VNPAY, GatewayLogKind.QUERYDR, code,
                    result.type() + " response=" + result.responseCode() + " status=" + result.transactionStatus()
                            + " txn=" + result.gatewayTxnNo() + " message=" + result.message(),
                    result.type() != GatewayResultType.QUERY_ERROR);
        }
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> markQueried(code, result.type(), now));
        if (result.type() == GatewayResultType.SUCCESS || result.type() == GatewayResultType.FAILED
                || result.type() == GatewayResultType.REVIEW_REQUIRED) {
            resultProcessor.apply(result, PaymentCompletionSource.QUERYDR, snapshot.getGateway(),
                    snapshot.getGateway() == PaymentGatewayType.VNPAY ? expectedVnPayMerchant : null);
        }
        return result.type();
    }

    private void markQueried(String code, GatewayResultType type, Instant now) {
        PaymentOrder order = orderRepository.findByCodeForUpdate(code).orElse(null);
        if (order == null || order.getStatus() != PaymentOrderStatus.PENDING) return;
        order.setLastQueriedAt(now);
        order.setQueryAttempts(order.getQueryAttempts() + 1);
        boolean pastGrace = now.isAfter(order.getExpiresAt().plus(properties.getExpiryGraceMinutes(), ChronoUnit.MINUTES));
        if (type == GatewayResultType.NOT_FOUND && pastGrace) {
            order.setNotFoundCount(order.getNotFoundCount() + 1);
            if (order.getNotFoundCount() >= properties.getNotFoundConfirmations()) {
                order.setStatus(PaymentOrderStatus.EXPIRED);
                order.setFinishedAt(now);
                order.setCompletedBy(PaymentCompletionSource.SYSTEM);
            }
        }
        if (type == GatewayResultType.QUERY_ERROR && pastGrace
                && order.getQueryAttempts() >= MAX_ATTEMPTS_BEFORE_ALERT && order.getReviewRequiredAt() == null) {
            // Giữ PENDING (không suy ra thất bại), chỉ đưa vào danh sách admin cần kiểm tra.
            order.setReviewRequiredAt(now);
            order.setReviewReason("QueryDR unreachable after " + order.getQueryAttempts() + " attempts");
        }
        orderRepository.saveAndFlush(order);
    }
}
