package org.backend.interview.videosdk;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class VideoSdkSignatureVerifierTest {
    private static final String BODY = "{\"webhookType\":\"participant-joined\",\"data\":{\"meetingId\":\"r1\",\"participantId\":\"7\"}}";

    @Test
    void acceptsSignatureOnRawBodyAndRejectsTamperedBody() throws Exception {
        KeyPair keys = keyPair();
        VideoSdkSignatureVerifier verifier = verifier(keys);

        assertTrue(verifier.verify(BODY.getBytes(StandardCharsets.UTF_8), sign(keys, BODY)));
        assertFalse(verifier.verify(BODY.replace("\"7\"", "\"8\"").getBytes(StandardCharsets.UTF_8), sign(keys, BODY)));
        assertFalse(verifier.verify(BODY.getBytes(StandardCharsets.UTF_8), null));
        assertFalse(verifier.verify(BODY.getBytes(StandardCharsets.UTF_8), "not-base64!"));
    }

    @Test
    void acceptsSignatureOnCompactJsonWhenRawBodyIsPretty() throws Exception {
        KeyPair keys = keyPair();
        String pretty = BODY.replace(",", ",\n  ").replace(":", ": ");

        assertTrue(verifier(keys).verify(pretty.getBytes(StandardCharsets.UTF_8), sign(keys, BODY)));
    }

    private static VideoSdkSignatureVerifier verifier(KeyPair keys) {
        VideoSdkClient client = mock(VideoSdkClient.class);
        String pem = "-----BEGIN PUBLIC KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(keys.getPublic().getEncoded())
                + "\n-----END PUBLIC KEY-----";
        when(client.fetchPublicKey()).thenReturn(pem);
        return new VideoSdkSignatureVerifier(client, new ObjectMapper());
    }

    private static KeyPair keyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    private static String sign(KeyPair keys, String body) throws Exception {
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(keys.getPrivate());
        signature.update(body.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(signature.sign());
    }
}
