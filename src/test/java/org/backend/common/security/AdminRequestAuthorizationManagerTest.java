package org.backend.common.security;

import org.backend.user.enums.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AdminRequestAuthorizationManagerTest {
    private final AdminRequestAuthorizationManager manager = new AdminRequestAuthorizationManager();
    private final RequestAuthorizationContext request = new RequestAuthorizationContext(new MockHttpServletRequest());

    @Test
    void requiresAuthenticatedTypedPrincipal() {
        assertFalse(allowed(null));
        assertFalse(allowed(UsernamePasswordAuthenticationToken.unauthenticated(principal(UserRole.ADMIN, true), null)));
        assertFalse(allowed(new AnonymousAuthenticationToken("key", "anonymousUser",
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))));
        assertFalse(allowed(UsernamePasswordAuthenticationToken.authenticated("admin@example.com", null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))));
    }

    @Test
    void authoritiesCannotOverrideTheActorOrInactiveStatus() {
        for (UserRole actor : List.of(UserRole.EMPLOYER, UserRole.JOB_SEEKER)) {
            assertFalse(allowed(UsernamePasswordAuthenticationToken.authenticated(principal(actor, true), null,
                    List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))));
        }
        assertFalse(allowed(UsernamePasswordAuthenticationToken.authenticated(principal(UserRole.ADMIN, false), null, List.of())));
    }

    @Test
    void adminActorPassesBoundaryWhileControllersStillRequirePermissions() {
        assertTrue(allowed(UsernamePasswordAuthenticationToken.authenticated(principal(UserRole.ADMIN, true), null, List.of())));
    }

    private boolean allowed(Authentication authentication) {
        return manager.check(() -> authentication, request).isGranted();
    }

    private CurrentUserPrincipal principal(UserRole actor, boolean active) {
        return new CurrentUserPrincipal(7L, "boundary@example.com", "Boundary test", actor, active);
    }
}
