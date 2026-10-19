package org.backend.interview.videosdk;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Kiểm chữ ký RSA-SHA256 (base64) ở header {@code videosdk-signature} bằng khóa công khai của VideoSDK.
 * Khóa được cache, tải lại một lần khi kiểm thất bại phòng trường hợp VideoSDK đổi khóa.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VideoSdkSignatureVerifier {
    private static final byte[] RSA_ALGORITHM_IDENTIFIER = {
            0x30, 0x0d, 0x06, 0x09, 0x2a, (byte) 0x86, 0x48, (byte) 0x86, (byte) 0xf7, 0x0d, 0x01, 0x01, 0x01, 0x05, 0x00};

    private final VideoSdkClient videoSdkClient;
    private final ObjectMapper objectMapper;
    private volatile PublicKey publicKey;

    public boolean verify(byte[] body, String signature) {
        if (!StringUtils.hasText(signature)) return false;
        byte[] signatureBytes;
        try {
            signatureBytes = Base64.getDecoder().decode(signature.trim());
        } catch (IllegalArgumentException exception) {
            return false;
        }
        // Ví dụ của VideoSDK ký trên JSON.stringify(body) nên thử cả bản JSON gọn chuẩn hóa lại.
        byte[] normalized = normalize(body);
        PublicKey key = publicKey(false);
        if (matches(key, signatureBytes, body, normalized)) return true;
        PublicKey reloaded = publicKey(true);
        return reloaded != key && matches(reloaded, signatureBytes, body, normalized);
    }

    private boolean matches(PublicKey key, byte[] signature, byte[] body, byte[] normalized) {
        return key != null && (check(key, signature, body) || normalized != null && check(key, signature, normalized));
    }

    private boolean check(PublicKey key, byte[] signature, byte[] content) {
        try {
            Signature verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(key);
            verifier.update(content);
            return verifier.verify(signature);
        } catch (GeneralSecurityException exception) {
            return false;
        }
    }

    private byte[] normalize(byte[] body) {
        try {
            return objectMapper.writeValueAsBytes(objectMapper.readTree(body));
        } catch (Exception exception) {
            return null;
        }
    }

    private synchronized PublicKey publicKey(boolean reload) {
        if (publicKey != null && !reload) return publicKey;
        try {
            publicKey = parse(videoSdkClient.fetchPublicKey());
        } catch (RuntimeException | GeneralSecurityException exception) {
            log.warn("Cannot load VideoSDK webhook public key", exception);
        }
        return publicKey;
    }

    static PublicKey parse(String pem) throws GeneralSecurityException {
        boolean pkcs1 = pem.contains("BEGIN RSA PUBLIC KEY");
        String base64 = pem.replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
        byte[] der = Base64.getDecoder().decode(base64.getBytes(StandardCharsets.US_ASCII));
        return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(pkcs1 ? wrapPkcs1(der) : der));
    }

    /** Bọc khóa PKCS#1 ("BEGIN RSA PUBLIC KEY") thành SubjectPublicKeyInfo để Java đọc được. */
    private static byte[] wrapPkcs1(byte[] pkcs1) {
        ByteArrayOutputStream bitString = new ByteArrayOutputStream();
        bitString.write(0x03);
        writeLength(bitString, pkcs1.length + 1);
        bitString.write(0x00);
        bitString.writeBytes(pkcs1);
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        result.write(0x30);
        writeLength(result, RSA_ALGORITHM_IDENTIFIER.length + bitString.size());
        result.writeBytes(RSA_ALGORITHM_IDENTIFIER);
        result.writeBytes(bitString.toByteArray());
        return result.toByteArray();
    }

    private static void writeLength(ByteArrayOutputStream out, int length) {
        if (length < 0x80) {
            out.write(length);
        } else if (length < 0x100) {
            out.write(0x81);
            out.write(length);
        } else {
            out.write(0x82);
            out.write(length >> 8);
            out.write(length & 0xff);
        }
    }
}
