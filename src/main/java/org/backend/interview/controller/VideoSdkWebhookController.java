package org.backend.interview.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Hidden;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.exception.UnauthorizedException;
import org.backend.common.response.ApiResponse;
import org.backend.interview.config.VideoSdkProperties;
import org.backend.interview.videosdk.VideoSdkConstant;
import org.backend.interview.videosdk.VideoSdkSignatureVerifier;
import org.backend.interview.videosdk.VideoSdkWebhookHandler;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Webhook VideoSDK: xác thực bằng secret trên path và chữ ký {@code videosdk-signature} trên raw body.
 * Payload hợp lệ luôn trả 200 để VideoSDK không gửi lại mãi.
 */
@Slf4j
@Hidden
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/webhooks/videosdk")
public class VideoSdkWebhookController {
    private final VideoSdkProperties properties;
    private final VideoSdkSignatureVerifier signatureVerifier;
    private final VideoSdkWebhookHandler handler;
    private final ObjectMapper objectMapper;

    @PostMapping("/{secret}")
    public ResponseEntity<ApiResponse<Void>> receive(@PathVariable String secret,
            @RequestHeader(value = VideoSdkConstant.SIGNATURE_HEADER, required = false) String signature,
            @RequestBody byte[] body) {
        if (!StringUtils.hasText(properties.getWebhookSecret()) || !MessageDigest.isEqual(
                properties.getWebhookSecret().getBytes(StandardCharsets.UTF_8), secret.getBytes(StandardCharsets.UTF_8))) {
            throw new ResourceNotFoundException(ErrorMessage.COMMON_RESOURCE_NOT_FOUND);
        }
        if (properties.isVerifySignature() && !signatureVerifier.verify(body, signature)) {
            log.warn("Reject VideoSDK webhook with invalid signature");
            throw new UnauthorizedException(ErrorMessage.COMMON_UNAUTHORIZED);
        }
        JsonNode payload;
        try {
            payload = objectMapper.readTree(body);
        } catch (IOException exception) {
            throw new BadRequestException(ErrorMessage.COMMON_INVALID_REQUEST_BODY);
        }
        handler.handle(payload);
        return ResponseEntity.ok(ApiResponse.successVoid("COMMON_SUCCESS"));
    }
}
