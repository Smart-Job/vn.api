package org.backend.notification.inapp.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.backend.common.response.ApiResponse;
import org.backend.common.response.PageResponse;
import org.backend.notification.inapp.dto.request.NotificationFilterRequest;
import org.backend.notification.inapp.dto.response.NotificationResponse;
import org.backend.notification.inapp.service.NotificationService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/notifications")
@Tag(name = "[User] [Notification] APIs", description = "In-app notifications and their realtime stream")
public class NotificationController {

    private final NotificationService notificationService;

    @Operation(summary = "Open the realtime stream (Server-Sent Events)",
            description = "Requires a token: Authorization header, or ?access_token= because the browser EventSource "
                    + "cannot send headers (only this endpoint accepts it). Events: connected {unreadCount}, "
                    + "notification {notification, unreadCount}, unread-count {unreadCount}. A comment ping is sent "
                    + "every 25s; the server closes the stream after 30 minutes and the client reconnects.")
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-cache");
        response.setHeader("X-Accel-Buffering", "no");
        return notificationService.stream();
    }

    @Operation(summary = "List the caller's notifications",
            description = "Newest first. unreadOnly=true keeps unread ones; targetType filters by "
                    + "APPLICATION / INTERVIEW / SUBSCRIPTION / POST.")
    @PostMapping("/search")
    public ResponseEntity<ApiResponse<PageResponse<NotificationResponse>>> search(
            @Valid @RequestBody(required = false) NotificationFilterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(notificationService.search(request),
                "NOTIFICATION_LIST_SUCCESS"));
    }

    @Operation(summary = "Count the caller's unread notifications")
    @GetMapping("/unread-count")
    public ResponseEntity<ApiResponse<Map<String, Long>>> unreadCount() {
        return ResponseEntity.ok(ApiResponse.success(Map.of("unreadCount", notificationService.unreadCount())));
    }

    @Operation(summary = "Mark one notification as read", description = "404 if it is not the caller's.")
    @PutMapping("/{id}/read")
    public ResponseEntity<ApiResponse<Void>> markRead(@PathVariable Long id) {
        notificationService.markRead(id);
        return ResponseEntity.ok(ApiResponse.successVoid("NOTIFICATION_READ_SUCCESS"));
    }

    @Operation(summary = "Mark all of the caller's notifications as read")
    @PutMapping("/read-all")
    public ResponseEntity<ApiResponse<Void>> markAllRead() {
        notificationService.markAllRead();
        return ResponseEntity.ok(ApiResponse.successVoid("NOTIFICATION_READ_SUCCESS"));
    }

    @Operation(summary = "Delete one notification", description = "404 if it is not the caller's.")
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Long id) {
        notificationService.delete(id);
        return ResponseEntity.ok(ApiResponse.successVoid("NOTIFICATION_DELETE_SUCCESS"));
    }
}
