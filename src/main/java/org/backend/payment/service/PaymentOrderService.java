package org.backend.payment.service;

import lombok.RequiredArgsConstructor;
import org.backend.application.repository.ApplicationRepository;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ForbiddenException;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.response.PageResponse;
import org.backend.company.repository.CompanyRepository;
import org.backend.payment.config.PaymentProperties;
import org.backend.payment.dto.request.CreatePaymentOrderRequest;
import org.backend.payment.dto.request.PaymentOrderFilterRequest;
import org.backend.payment.dto.response.PaymentOrderResponse;
import org.backend.payment.dto.response.SubscriptionQuoteResponse;
import org.backend.payment.entity.PaymentOrder;
import org.backend.payment.enums.GatewayResultType;
import org.backend.payment.enums.PaymentCompletionSource;
import org.backend.payment.enums.PaymentGatewayType;
import org.backend.payment.enums.PaymentOrderStatus;
import org.backend.payment.enums.ReturnAction;
import org.backend.payment.gateway.GatewayPaymentResult;
import org.backend.payment.gateway.PaymentGatewayClient;
import org.backend.payment.repository.PaymentOrderRepository;
import org.backend.post.repository.EmployerPostRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.backend.payment.config.PaymentClockConfig.VIETNAM;

/** Đơn mua / gia hạn / nâng cấp gói phía NTD (vip-subscription-design.md §3.1); hạ tầng cổng như plan v2 §2.1, §4. */
@Service
public class PaymentOrderService {
    private static final DateTimeFormatter CODE_TIME = DateTimeFormatter.ofPattern("yyMMddHHmmss").withZone(VIETNAM);
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final PaymentOrderRepository orderRepository;
    private final CompanyRepository companyRepository;
    private final SubscriptionService subscriptionService;
    private final PaymentResultProcessor resultProcessor;
    private final PaymentAccess access;
    private final PaymentProperties properties;
    private final EmployerPostRepository postRepository;
    private final ApplicationRepository applicationRepository;
    private final Clock clock;
    private final Map<PaymentGatewayType, PaymentGatewayClient> gateways = new EnumMap<>(PaymentGatewayType.class);

    public PaymentOrderService(PaymentOrderRepository orderRepository, CompanyRepository companyRepository,
                               SubscriptionService subscriptionService,
                               PaymentResultProcessor resultProcessor, PaymentAccess access,
                               PaymentProperties properties, EmployerPostRepository postRepository,
                               ApplicationRepository applicationRepository, Clock clock,
                               List<PaymentGatewayClient> clients) {
        this.orderRepository = orderRepository;
        this.companyRepository = companyRepository;
        this.subscriptionService = subscriptionService;
        this.resultProcessor = resultProcessor;
        this.access = access;
        this.properties = properties;
        this.postRepository = postRepository;
        this.applicationRepository = applicationRepository;
        this.clock = clock;
        clients.forEach(client -> gateways.put(client.type(), client));
    }

    @Transactional
    public PaymentOrderResponse create(CreatePaymentOrderRequest request, String clientIp) {
        PaymentAccess.Actor actor = access.currentVerifiedEmployer();
        PaymentGatewayClient gateway = gateway(request.getGateway() == null ? PaymentGatewayType.VNPAY : request.getGateway());
        Map<String, Object> returnContext = validateReturnContext(request.getReturnContext(), actor.companyId());

        // Hạn mức đơn và báo giá tính dưới khóa Company để hai request song song không vượt / không lệch gói.
        companyRepository.findForUpdate(actor.companyId());
        Instant now = clock.instant();
        if (orderRepository.countByCompanyIdAndStatusAndCancelRequestedAtIsNull(actor.companyId(),
                PaymentOrderStatus.PENDING) >= properties.getMaxPendingOrders()) {
            throw new BadRequestException(ErrorMessage.PAYMENT_TOO_MANY_PENDING_ORDERS);
        }
        if (orderRepository.countByCompanyIdAndCreatedAtAfter(actor.companyId(), now.minus(1, ChronoUnit.HOURS))
                >= properties.getMaxOrdersPerHour()) {
            throw new BadRequestException(ErrorMessage.PAYMENT_TOO_MANY_ORDERS);
        }
        SubscriptionQuoteResponse quote = subscriptionService.quote(actor.companyId(), request.getPlanCode(), request.getMonths());
        if (!Objects.equals(request.getExpectedAmount(), quote.getAmount())) {
            throw new BadRequestException(ErrorMessage.PAYMENT_PRICE_CHANGED, String.valueOf(quote.getAmount()))
                    .withData(quote);
        }
        PaymentOrder order = PaymentOrder.builder()
                .code(newCode(now)).companyId(actor.companyId()).createdByUserId(actor.user().getId())
                .planId(quote.getPlanId()).planCode(quote.getPlanCode()).planName(quote.getPlanName())
                .months(quote.getMonths()).purchaseType(quote.getPurchaseType()).listAmount(quote.getListAmount())
                .discountAmount(quote.getDiscountAmount()).creditAmount(quote.getCreditAmount())
                .replacesSubscriptionId(quote.getCurrentSubscriptionId())
                .amountVnd(quote.getAmount())
                .gateway(gateway.type()).status(PaymentOrderStatus.PENDING).clientIp(clientIp)
                .expiresAt(now.plus(properties.getOrderExpireMinutes(), ChronoUnit.MINUTES))
                .returnContext(returnContext).build();
        order.setPaymentUrl(gateway.createPaymentUrl(order, request.getBankCode()));
        return PaymentOrderResponse.forEmployer(orderRepository.saveAndFlush(order), now);
    }

    @Transactional(readOnly = true)
    public PaymentOrderResponse get(String code) {
        return PaymentOrderResponse.forEmployer(owned(code), clock.instant());
    }

    @Transactional(readOnly = true)
    public PageResponse<PaymentOrderResponse> search(PaymentOrderFilterRequest request) {
        PaymentAccess.Actor actor = access.currentEmployer();
        PaymentOrderFilterRequest filter = request == null ? new PaymentOrderFilterRequest() : request;
        filter.setCompanyId(actor.companyId());
        filter.setReviewRequired(null);
        Instant now = clock.instant();
        return PageResponse.from(orderRepository.findAll(filter.toSpecification(), filter.toPageable())
                .map(order -> PaymentOrderResponse.forEmployer(order, now)));
    }

    /**
     * Huỷ chỉ ghi nhận yêu cầu: URL VNPay đã phát hành vẫn có thể được thanh toán, nên đơn tiếp tục được đối soát và
     * thanh toán thành công đến sau vẫn kích hoạt gói.
     */
    @Transactional
    public PaymentOrderResponse cancel(String code) {
        PaymentAccess.Actor actor = access.currentEmployer();
        PaymentOrder order = orderRepository.findByCodeForUpdate(code)
                .filter(found -> Objects.equals(found.getCompanyId(), actor.companyId()))
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.PAYMENT_ORDER_NOT_FOUND));
        if (order.getStatus() != PaymentOrderStatus.PENDING) throw new BadRequestException(ErrorMessage.PAYMENT_ORDER_NOT_PENDING);
        if (order.getCancelRequestedAt() == null) order.setCancelRequestedAt(clock.instant());
        return PaymentOrderResponse.forEmployer(orderRepository.saveAndFlush(order), clock.instant());
    }

    /** MOCK: kết quả đi qua đúng {@link PaymentResultProcessor} như IPN, không có đường kích hoạt gói riêng. */
    public PaymentOrderResponse completeMock(String code, boolean success) {
        PaymentOrder order = owned(code);
        if (order.getGateway() != PaymentGatewayType.MOCK) throw new BadRequestException(ErrorMessage.PAYMENT_GATEWAY_NOT_SUPPORTED);
        gateway(PaymentGatewayType.MOCK);
        GatewayPaymentResult result = new GatewayPaymentResult(order.getCode(), null,
                success ? GatewayResultType.SUCCESS : GatewayResultType.FAILED, order.getAmountVnd(),
                success ? "MOCK" + order.getId() : null, "MOCK", null, success ? "00" : "24", success ? "00" : "02",
                null, "mock");
        resultProcessor.apply(result, PaymentCompletionSource.MOCK, PaymentGatewayType.MOCK, null);
        return get(code);
    }

    PaymentGatewayClient gateway(PaymentGatewayType type) {
        PaymentGatewayClient client = gateways.get(type);
        if (client == null) throw new BadRequestException(ErrorMessage.PAYMENT_GATEWAY_NOT_SUPPORTED);
        if (!client.isAvailable()) throw new BadRequestException(ErrorMessage.PAYMENT_GATEWAY_UNAVAILABLE);
        return client;
    }

    Map<PaymentGatewayType, PaymentGatewayClient> gateways() {
        return gateways;
    }

    private PaymentOrder owned(String code) {
        PaymentAccess.Actor actor = access.currentEmployer();
        PaymentOrder order = orderRepository.findByCode(code)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.PAYMENT_ORDER_NOT_FOUND));
        if (!Objects.equals(order.getCompanyId(), actor.companyId())) {
            throw new ForbiddenException(ErrorMessage.PAYMENT_ORDER_NOT_FOUND);
        }
        return order;
    }

    /** Chỉ nhận đúng các khóa đã biết, id phải thuộc công ty — server lưu và trả lại, không tự thực hiện. */
    private Map<String, Object> validateReturnContext(Map<String, Object> context, Long companyId) {
        if (context == null || context.isEmpty()) return null;
        ReturnAction action;
        try {
            action = ReturnAction.valueOf(String.valueOf(context.get("action")));
        } catch (IllegalArgumentException exception) {
            throw new BadRequestException(ErrorMessage.PAYMENT_RETURN_CONTEXT_INVALID);
        }
        Map<String, Object> clean = new LinkedHashMap<>();
        clean.put("action", action.name());
        if (action == ReturnAction.PUBLISH_POST || action == ReturnAction.FEATURE_POST) {
            Long postId = longValue(context.get("postId"));
            Long owner = postId == null ? null : postRepository.findCompanyId(postId).orElse(null);
            if (!Objects.equals(owner, companyId)) throw new BadRequestException(ErrorMessage.PAYMENT_RETURN_CONTEXT_INVALID);
            clean.put("postId", postId);
        }
        if (action == ReturnAction.SCHEDULE_INTERVIEW) {
            Long applicationId = longValue(context.get("applicationId"));
            Long owner = applicationId == null ? null : applicationRepository.findCompanyId(applicationId).orElse(null);
            if (!Objects.equals(owner, companyId)) throw new BadRequestException(ErrorMessage.PAYMENT_RETURN_CONTEXT_INVALID);
            clean.put("applicationId", applicationId);
        }
        return clean;
    }

    private String newCode(Instant now) {
        for (int attempt = 0; attempt < 5; attempt++) {
            StringBuilder code = new StringBuilder("SH").append(CODE_TIME.format(now));
            for (int i = 0; i < 4; i++) code.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
            if (!orderRepository.existsByCode(code.toString())) return code.toString();
        }
        throw new IllegalStateException("Cannot generate unique payment order code");
    }

    private static Long longValue(Object value) {
        if (value instanceof Number number) return number.longValue();
        try {
            return value == null ? null : Long.valueOf(value.toString());
        } catch (NumberFormatException exception) {
            return null;
        }
    }
}
