package org.backend.common.security;

import org.backend.user.enums.UserRole;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import java.util.function.Supplier;

/** Actor boundary for Admin HTTP routes; each controller still enforces its own permission. */
public final class AdminRequestAuthorizationManager implements AuthorizationManager<RequestAuthorizationContext> {

    @Override
    public AuthorizationDecision check(Supplier<Authentication> authentication, RequestAuthorizationContext context) {
        Authentication current = authentication.get();
        // Custom role names also become ROLE_* authorities. They must never define the account's actor type.
        boolean granted = current != null && current.isAuthenticated()
                && current.getPrincipal() instanceof CurrentUserPrincipal principal
                && principal.active() && principal.role() == UserRole.ADMIN;
        return new AuthorizationDecision(granted);
    }
}
