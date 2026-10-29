package org.backend.payment.gateway.vnpay;

import org.backend.payment.enums.GatewayResultType;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VnPaySignerTest {
    private static final String SECRET = "SECRETKEY123";
    /** Tính độc lập bằng {@code openssl dgst -sha512 -hmac SECRETKEY123} trên chuỗi canonical bên dưới. */
    private static final String EXPECTED = "99db57b99637b46c80b8c46607924853b26b99e770bf6646d913108e26e0bb3b"
            + "f4bede2089a839b80c15f262f04d6b216f8b999c1fd0e20d227ceba84dde8ced";

    private static Map<String, String> params() {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("vnp_TxnRef", "SH1");
        params.put("vnp_OrderInfo", "Nap tien don SH1");
        params.put("vnp_Command", "pay");
        params.put("vnp_Amount", "1000000");
        params.put("vnp_BankCode", "");
        return params;
    }

    @Test
    void canonicalQuerySortsEncodesAndSkipsEmptyValues() {
        assertEquals("vnp_Amount=1000000&vnp_Command=pay&vnp_OrderInfo=Nap+tien+don+SH1&vnp_TxnRef=SH1",
                VnPaySigner.canonicalQuery(params()));
    }

    @Test
    void signMatchesIndependentVector() {
        assertEquals(EXPECTED, VnPaySigner.sign(params(), SECRET));
    }

    @Test
    void verifyAcceptsValidSignatureInAnyCaseAndRejectsTampering() {
        Map<String, String> signed = new HashMap<>(params());
        signed.put(VnPaySigner.SECURE_HASH, EXPECTED.toUpperCase());
        signed.put(VnPaySigner.SECURE_HASH_TYPE, "HmacSHA512");
        assertTrue(VnPaySigner.verify(signed, SECRET));

        signed.put("vnp_Amount", "2000000");
        assertFalse(VnPaySigner.verify(signed, SECRET));
    }

    @Test
    void verifyRejectsMissingHashOrSecret() {
        assertFalse(VnPaySigner.verify(params(), SECRET));
        Map<String, String> signed = new HashMap<>(params());
        signed.put(VnPaySigner.SECURE_HASH, EXPECTED);
        assertFalse(VnPaySigner.verify(signed, ""));
    }

    @Test
    void interpreterFollowsTable21aTopDown() {
        assertEquals(GatewayResultType.SUCCESS, VnPayResultInterpreter.interpret("00", "00"));
        assertEquals(GatewayResultType.REVIEW_REQUIRED, VnPayResultInterpreter.interpret("00", "07"));
        assertEquals(GatewayResultType.REVIEW_REQUIRED, VnPayResultInterpreter.interpret("02", "07"));
        assertEquals(GatewayResultType.FAILED, VnPayResultInterpreter.interpret("02", "24"));
        assertEquals(GatewayResultType.FAILED, VnPayResultInterpreter.interpret("02", "51"));
        assertEquals(GatewayResultType.PENDING, VnPayResultInterpreter.interpret("01", "99"));
        assertEquals(GatewayResultType.REVIEW_REQUIRED, VnPayResultInterpreter.interpret("04", "00"));
        assertEquals(GatewayResultType.REVIEW_REQUIRED, VnPayResultInterpreter.interpret(null, null));
    }

    @Test
    void queryInterpreterSeparatesQueryCodeFromPaymentStatus() {
        assertEquals(GatewayResultType.SUCCESS, VnPayResultInterpreter.interpretQuery("00", "00"));
        assertEquals(GatewayResultType.PENDING, VnPayResultInterpreter.interpretQuery("00", "01"));
        assertEquals(GatewayResultType.FAILED, VnPayResultInterpreter.interpretQuery("00", "02"));
        assertEquals(GatewayResultType.REVIEW_REQUIRED, VnPayResultInterpreter.interpretQuery("00", "07"));
        assertEquals(GatewayResultType.NOT_FOUND, VnPayResultInterpreter.interpretQuery("91", null));
        assertEquals(GatewayResultType.QUERY_ERROR, VnPayResultInterpreter.interpretQuery("94", null));
        assertEquals(GatewayResultType.QUERY_ERROR, VnPayResultInterpreter.interpretQuery("97", "00"));
    }
}
