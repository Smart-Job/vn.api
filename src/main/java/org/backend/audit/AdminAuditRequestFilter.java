package org.backend.audit;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.UUID;

/** Server-generated correlation ID. No body, token, query string or caller request ID is logged. */
public class AdminAuditRequestFilter extends OncePerRequestFilter {
    public static final String REQUEST_ID = "admin.audit.requestId";
    public static final String REASON = "admin.audit.reason";
    private static final org.slf4j.Logger SECURITY_LOG = org.slf4j.LoggerFactory.getLogger("AdminAccessDenied");

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return !path.equals("/api/v1/admin") && !path.startsWith("/api/v1/admin/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String requestId = UUID.randomUUID().toString();
        request.setAttribute(REQUEST_ID, requestId);
        response.setHeader("X-Request-ID", requestId);
        String reason = request.getHeader("X-Admin-Reason");
        if (reason != null && (reason.length() > 500 || reason.chars().anyMatch(Character::isISOControl))) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            response.setContentType("application/json");
            response.getWriter().write("{\"success\":false,\"statusCode\":400,\"message\":\"Invalid X-Admin-Reason\"}");
            return;
        }
        request.setAttribute(REASON, reason == null ? null : reason.trim());
        chain.doFilter(request, response);
        if (response.getStatus() == HttpServletResponse.SC_FORBIDDEN) {
            var authentication = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
            Long actorId = authentication != null && authentication.getPrincipal() instanceof org.backend.common.security.CurrentUserPrincipal principal
                    ? principal.id() : null;
            SECURITY_LOG.warn("outcome=DENIED requestId={} actorId={} method={} status=403",
                    requestId, actorId, request.getMethod());
        }
    }
}
