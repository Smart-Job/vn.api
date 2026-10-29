package org.backend.payment.gateway.vnpay;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.backend.payment.config.PaymentClockConfig;
import org.backend.payment.config.PaymentProperties;
import org.backend.payment.config.VnPayProperties;
import org.backend.payment.entity.PaymentOrder;
import org.backend.payment.enums.GatewayResultType;
import org.backend.payment.enums.PaymentGatewayType;
import org.backend.payment.gateway.GatewayPaymentResult;
import org.backend.payment.gateway.PaymentGatewayClient;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocketFactory;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * VNPay PAY (tạo URL), kiểm chữ ký IPN/Return và QueryDR.
 * Tài liệu: https://sandbox.vnpayment.vn/apis/docs/thanh-toan-pay/pay.html và querydr&refund.html.
 */
@Slf4j
@Component
public class VnPayClient implements PaymentGatewayClient {
    public static final DateTimeFormatter VNPAY_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
            .withZone(PaymentClockConfig.VIETNAM);

    private final VnPayProperties properties;
    private final PaymentProperties paymentProperties;
    private final Clock clock;
    private final RestClient restClient;

    public VnPayClient(VnPayProperties properties, PaymentProperties paymentProperties, Clock clock,
                       RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.paymentProperties = paymentProperties;
        this.clock = clock;
        SSLSocketFactory sslSocketFactory = VnPayTrust.socketFactory();
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory() {
            @Override
            protected void prepareConnection(HttpURLConnection connection, String httpMethod) throws IOException {
                if (sslSocketFactory != null && connection instanceof HttpsURLConnection https) {
                    https.setSSLSocketFactory(sslSocketFactory);
                }
                super.prepareConnection(connection, httpMethod);
            }
        };
        factory.setConnectTimeout((int) properties.getTimeout().toMillis());
        factory.setReadTimeout((int) properties.getTimeout().toMillis());
        this.restClient = restClientBuilder.requestFactory(factory).build();
    }

    @Override
    public PaymentGatewayType type() {
        return PaymentGatewayType.VNPAY;
    }

    @Override
    public boolean isAvailable() {
        return properties.isConfigured();
    }

    @Override
    public String createPaymentUrl(PaymentOrder order, String bankCode) {
        Instant now = clock.instant();
        String createDate = VNPAY_TIME.format(now);
        Map<String, String> params = new LinkedHashMap<>();
        params.put("vnp_Version", properties.getVersion());
        params.put("vnp_Command", "pay");
        params.put("vnp_TmnCode", properties.getTmnCode());
        params.put("vnp_Amount", String.valueOf(order.getAmountVnd() * 100));
        params.put("vnp_CurrCode", "VND");
        params.put("vnp_TxnRef", order.getCode());
        params.put("vnp_OrderInfo", orderInfo(order));
        params.put("vnp_OrderType", properties.getOrderType());
        params.put("vnp_Locale", properties.getLocale());
        params.put("vnp_ReturnUrl", properties.getReturnUrl());
        params.put("vnp_IpAddr", StringUtils.hasText(order.getClientIp()) ? order.getClientIp() : "127.0.0.1");
        params.put("vnp_CreateDate", createDate);
        params.put("vnp_ExpireDate", VNPAY_TIME.format(order.getExpiresAt()));
        if (StringUtils.hasText(bankCode)) params.put("vnp_BankCode", bankCode.trim());
        order.setGatewayCreateDate(createDate);
        String query = VnPaySigner.canonicalQuery(params);
        return properties.getPayUrl() + "?" + query + "&" + VnPaySigner.SECURE_HASH + "="
                + VnPaySigner.hmacSha512(properties.getHashSecret(), query);
    }

    /** Kiểm chữ ký rồi chuẩn hoá tham số IPN / Return. Chữ ký sai → null. */
    public GatewayPaymentResult parseCallback(Map<String, String> params) {
        if (!VnPaySigner.verify(params, properties.getHashSecret())) return null;
        String responseCode = params.get("vnp_ResponseCode");
        String transactionStatus = params.get("vnp_TransactionStatus");
        return new GatewayPaymentResult(params.get("vnp_TxnRef"), params.get("vnp_TmnCode"),
                VnPayResultInterpreter.interpret(transactionStatus, responseCode), amount(params.get("vnp_Amount")),
                params.get("vnp_TransactionNo"), params.get("vnp_BankCode"), params.get("vnp_CardType"),
                responseCode, transactionStatus, params.get("vnp_PayDate"), params.get("vnp_OrderInfo"));
    }

    @Override
    public GatewayPaymentResult query(PaymentOrder order, String serverIp) {
        if (!isAvailable() || !StringUtils.hasText(order.getGatewayCreateDate())) {
            return GatewayPaymentResult.of(order.getCode(), GatewayResultType.QUERY_ERROR, "not-configured");
        }
        String requestId = UUID.randomUUID().toString().replace("-", "");
        String createDate = VNPAY_TIME.format(clock.instant());
        String ip = StringUtils.hasText(serverIp) ? serverIp : "127.0.0.1";
        String orderInfo = "Truy van don " + order.getCode();
        Map<String, String> body = new LinkedHashMap<>();
        body.put("vnp_RequestId", requestId);
        body.put("vnp_Version", properties.getVersion());
        body.put("vnp_Command", "querydr");
        body.put("vnp_TmnCode", properties.getTmnCode());
        body.put("vnp_TxnRef", order.getCode());
        body.put("vnp_OrderInfo", orderInfo);
        body.put("vnp_TransactionDate", order.getGatewayCreateDate());
        body.put("vnp_CreateDate", createDate);
        body.put("vnp_IpAddr", ip);
        body.put("vnp_SecureHash", VnPaySigner.hmacSha512(properties.getHashSecret(), String.join("|",
                requestId, properties.getVersion(), "querydr", properties.getTmnCode(), order.getCode(),
                order.getGatewayCreateDate(), createDate, ip, orderInfo)));
        JsonNode response;
        try {
            response = restClient.post().uri(properties.getApiUrl()).contentType(MediaType.APPLICATION_JSON)
                    .body(body).retrieve().body(JsonNode.class);
        } catch (RestClientException exception) {
            log.warn("VNPay QueryDR failed for {}: {}", order.getCode(), exception.getMessage());
            return GatewayPaymentResult.of(order.getCode(), GatewayResultType.QUERY_ERROR, "network");
        }
        return parseQueryResponse(order.getCode(), response);
    }

    /** Kiểm chữ ký phản hồi QueryDR theo thứ tự trường riêng của API rồi diễn giải. */
    GatewayPaymentResult parseQueryResponse(String orderCode, JsonNode response) {
        if (response == null) return GatewayPaymentResult.of(orderCode, GatewayResultType.QUERY_ERROR, "empty");
        String data = java.util.stream.Stream.of("vnp_ResponseId", "vnp_Command", "vnp_ResponseCode", "vnp_Message",
                        "vnp_TmnCode", "vnp_TxnRef", "vnp_Amount", "vnp_BankCode", "vnp_PayDate", "vnp_TransactionNo",
                        "vnp_TransactionType", "vnp_TransactionStatus", "vnp_OrderInfo", "vnp_PromotionCode",
                        "vnp_PromotionAmount")
                .map(field -> text(response, field))
                .collect(Collectors.joining("|"));
        String received = text(response, "vnp_SecureHash");
        String queryCode = text(response, "vnp_ResponseCode");
        // Phản hồi lỗi (VD 91) có thể không ký đủ; chỉ chấp nhận kết quả thanh toán khi chữ ký đúng.
        boolean signed = !received.isEmpty()
                && VnPaySigner.hmacSha512(properties.getHashSecret(), data).equalsIgnoreCase(received);
        GatewayResultType type = VnPayResultInterpreter.interpretQuery(queryCode, text(response, "vnp_TransactionStatus"));
        // Không thấy giao dịch (91) chỉ dẫn tới EXPIRED — không đụng tiền, IPN thành công đến muộn vẫn được cộng — nên
        // chấp nhận cả khi phản hồi không ký; mọi kết quả thanh toán khác bắt buộc chữ ký đúng.
        if (!signed && type != GatewayResultType.NOT_FOUND && type != GatewayResultType.QUERY_ERROR) {
            log.warn("VNPay QueryDR response signature invalid for {}", orderCode);
            type = GatewayResultType.QUERY_ERROR;
        }
        String txnRef = text(response, "vnp_TxnRef");
        return new GatewayPaymentResult(txnRef.isEmpty() ? orderCode : txnRef, text(response, "vnp_TmnCode"), type,
                amount(text(response, "vnp_Amount")), emptyToNull(text(response, "vnp_TransactionNo")),
                emptyToNull(text(response, "vnp_BankCode")), null, queryCode,
                emptyToNull(text(response, "vnp_TransactionStatus")), emptyToNull(text(response, "vnp_PayDate")),
                text(response, "vnp_Message"));
    }

    public String expectedTmnCode() {
        return properties.getTmnCode();
    }

    public int queryAfterMinutes() {
        return paymentProperties.getQueryAfterMinutes();
    }

    /** Tiếng Việt không dấu, không ký tự đặc biệt (yêu cầu của VNPay). */
    private static String orderInfo(PaymentOrder order) {
        String plan = order.getPlanCode() == null ? "" : order.getPlanCode().replaceAll("[^A-Za-z0-9]", " ") + " ";
        return "Thanh toan goi " + plan + order.getMonths() + " thang SmartHire don " + order.getCode();
    }

    private static Long amount(String raw) {
        if (!StringUtils.hasText(raw)) return null;
        try {
            long value = Long.parseLong(raw.trim());
            return value % 100 == 0 ? value / 100 : -1L;
        } catch (NumberFormatException exception) {
            return -1L;
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? "" : value.asText();
    }

    private static String emptyToNull(String value) {
        return StringUtils.hasText(value) ? value : null;
    }
}
