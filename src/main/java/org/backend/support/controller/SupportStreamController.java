package org.backend.support.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.backend.support.exception.SupportException;
import org.backend.support.model.SupportTypes.Mode;
import org.backend.support.realtime.SupportRealtimeEnabled;
import org.backend.support.realtime.SupportStreamBroker;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;

@RestController
@SupportRealtimeEnabled
@Tag(name="Support - Realtime", description="Authenticated SSE invalidations only; send/history remain REST. Explicit origin allowlist. No token in URL.")
public class SupportStreamController {
    private final SupportStreamBroker broker;
    public SupportStreamController(SupportStreamBroker broker) { this.broker = broker; }

    @GetMapping(value="/api/v1/support/stream", produces=MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("isAuthenticated()")
    @Operation(summary="Receive my support changes", description="Employer/Jobseeker owner only. Use fetch streaming with Authorization Bearer header, not EventSource with a URL token. support.ready always requires REST resync; Last-Event-ID is not a history cursor.")
    public ResponseEntity<SseEmitter> requester(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @RequestHeader(value=HttpHeaders.ORIGIN,required=false) String origin, HttpServletRequest request, HttpServletResponse response) {
        return stream(Mode.REQUESTER, authorization, origin, request, response);
    }

    @GetMapping(value="/api/v1/admin/support/stream", produces=MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasAuthority('support_read')")
    @Operation(summary="Receive support inbox changes", description="Actual ADMIN and current support_read required before each frame. Shared queue and assignment changes reach all Admin streams; messages in an assigned request reach only its assignee. Read-state hints are restricted to the caller own tabs. Content/profile information is never sent in an event.")
    public ResponseEntity<SseEmitter> admin(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @RequestHeader(value=HttpHeaders.ORIGIN,required=false) String origin, HttpServletRequest request, HttpServletResponse response) {
        return stream(Mode.ADMIN, authorization, origin, request, response);
    }

    private ResponseEntity<SseEmitter> stream(Mode mode, String authorization, String origin, HttpServletRequest request, HttpServletResponse response) {
        if (request.getQueryString() != null) throw SupportException.badInput("Stream không nhận query string; gửi access token bằng Authorization header");
        // Set these before an asynchronous emitter can trigger its first response flush.
        response.setHeader(HttpHeaders.CACHE_CONTROL,"no-store, no-transform");
        response.setHeader("X-Accel-Buffering","no");
        SseEmitter emitter = broker.open(mode, authorization, origin);
        // Request-local only: preserve authentication for Servlet async/error completion, never an HTTP session.
        // Each outgoing frame independently checks the live JWT/account/permissions, including after revocation.
        new RequestAttributeSecurityContextRepository().saveContext(SecurityContextHolder.getContext(), request, response);
        return ResponseEntity.ok().contentType(MediaType.TEXT_EVENT_STREAM)
                .header(HttpHeaders.CACHE_CONTROL,"no-store, no-transform")
                .header("X-Accel-Buffering","no")
                .body(emitter);
    }
}
