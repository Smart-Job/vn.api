package org.backend.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.role.entity.Role;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import org.springframework.web.context.request.*;
import org.mockito.ArgumentCaptor;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminAuditServiceTest {
    private final AdminAuditRepository repository = mock(AdminAuditRepository.class);
    private final AdminAuditService service = new AdminAuditService(repository, mock(org.backend.role.service.AdminRoleIdentity.class));

    @Test
    void userSnapshotRetainsEditedNameButExcludesCredentialsAndUnchangedContactData() throws Exception {
        User user = User.builder().id(1L).email("private@example.com").password("secret-password").fullName("Private name")
                .role(UserRole.ADMIN).active(true).emailVerified(true).roles(Set.of(Role.builder().id(2L).build())).build();
        var state = service.userState(user);
        assertEquals(Set.of("version", "fullName", "accountType", "active", "emailVerified", "roleIds"), state.keySet());
        user.setFullName("Changed name");
        assertEquals("Private name", state.get("fullName"));
        assertEquals("Changed name", service.userState(user).get("fullName"));
        String json = new ObjectMapper().writeValueAsString(state);
        for (String sensitive : List.of("private@example.com", "secret-password")) assertFalse(json.contains(sensitive));
    }

    @Test
    void eventUsesServerCorrelationAndOptionalReason() {
        var request = new MockHttpServletRequest();
        request.setAttribute(AdminAuditRequestFilter.REQUEST_ID, "server-id");
        request.setAttribute(AdminAuditRequestFilter.REASON, "Reviewed access");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try {
            service.record(User.builder().id(7L).build(), "ROLE_UPDATE", "ROLE", 9L, Map.of("defaultRole", false), Map.of("defaultRole", true));
            var capture = ArgumentCaptor.forClass(AdminAuditEvent.class);
            verify(repository).saveAndFlush(capture.capture());
            assertEquals("server-id", capture.getValue().getRequestId());
            assertEquals("Reviewed access", capture.getValue().getReason());
            assertEquals("SUCCESS", capture.getValue().getOutcome());
            assertEquals(7L, capture.getValue().getActorId());
        } finally { RequestContextHolder.resetRequestAttributes(); }
    }

    @Test
    void auditWriteFailurePropagatesToBusinessTransaction() {
        when(repository.saveAndFlush(any())).thenThrow(new IllegalStateException("storage unavailable"));
        assertThrows(IllegalStateException.class, () -> service.record(User.builder().id(1L).build(), "USER_UPDATE", "USER", 2L, Map.of(), Map.of()));
    }

    @Test
    void invalidReasonIsRejectedBeforeBusinessLogic() throws Exception {
        var request = new MockHttpServletRequest("POST", "/api/v1/admin/roles");
        request.addHeader("X-Admin-Reason", "x".repeat(501));
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();
        new AdminAuditRequestFilter().doFilter(request, response, chain);
        assertEquals(400, response.getStatus());
        assertNull(chain.getRequest());
    }

    @Test
    void clientCannotChooseTheAuditCorrelationId() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/admin/roles");
        request.addHeader("X-Request-ID", "untrusted");
        var response = new MockHttpServletResponse();
        new AdminAuditRequestFilter().doFilter(request, response, new MockFilterChain());
        assertNotEquals("untrusted", response.getHeader("X-Request-ID"));
        assertDoesNotThrow(() -> UUID.fromString(response.getHeader("X-Request-ID")));
    }
}
