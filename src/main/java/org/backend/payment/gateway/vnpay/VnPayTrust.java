package org.backend.payment.gateway.vnpay;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import java.io.InputStream;
import java.security.KeyStore;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

/**
 * Tin kho chứng chỉ mặc định của JDK <b>cộng thêm</b> CA đóng gói trong {@code payment/vnpay-extra-ca.pem}.
 * Chứng chỉ của sandbox.vnpayment.vn nối về root Sectigo R46 mà nhiều bản JDK chưa có (lỗi PKIX khi gọi QueryDR).
 * Chỉ dùng cho kết nối tới VNPay, không đổi SSL của phần còn lại.
 */
@Slf4j
final class VnPayTrust {
    private static final String EXTRA_CA = "payment/vnpay-extra-ca.pem";

    private VnPayTrust() {
    }

    static SSLSocketFactory socketFactory() {
        try {
            X509TrustManager jdk = trustManager(null);
            KeyStore extraStore = KeyStore.getInstance(KeyStore.getDefaultType());
            extraStore.load(null, null);
            int index = 0;
            try (InputStream input = new ClassPathResource(EXTRA_CA).getInputStream()) {
                for (var certificate : CertificateFactory.getInstance("X.509").generateCertificates(input)) {
                    extraStore.setCertificateEntry("vnpay-extra-" + index++, certificate);
                }
            }
            X509TrustManager extra = trustManager(extraStore);
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, new TrustManager[]{new Composite(jdk, extra)}, null);
            return context.getSocketFactory();
        } catch (Exception exception) {
            log.warn("Cannot load extra VNPay CA, falling back to JDK trust store: {}", exception.getMessage());
            return null;
        }
    }

    private static X509TrustManager trustManager(KeyStore store) throws Exception {
        TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        factory.init(store);
        return Arrays.stream(factory.getTrustManagers())
                .filter(X509TrustManager.class::isInstance).map(X509TrustManager.class::cast)
                .findFirst().orElseThrow();
    }

    /** Chấp nhận chuỗi chứng chỉ nếu JDK tin hoặc CA đóng gói tin. */
    private record Composite(X509TrustManager jdk, X509TrustManager extra) implements X509TrustManager {
        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            jdk.checkClientTrusted(chain, authType);
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            try {
                jdk.checkServerTrusted(chain, authType);
            } catch (CertificateException jdkFailure) {
                extra.checkServerTrusted(chain, authType);
            }
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            List<X509Certificate> issuers = new ArrayList<>();
            Stream.of(jdk.getAcceptedIssuers(), extra.getAcceptedIssuers()).forEach(array -> issuers.addAll(List.of(array)));
            return issuers.toArray(X509Certificate[]::new);
        }
    }
}
