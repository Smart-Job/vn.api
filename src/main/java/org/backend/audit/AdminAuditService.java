package org.backend.audit;

import lombok.RequiredArgsConstructor;
import org.backend.role.entity.Role;
import org.backend.user.entity.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import java.util.*;

@Service
@RequiredArgsConstructor
public class AdminAuditService {
    private final AdminAuditRepository repository;

    public Map<String, Object> roleState(Role role) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("name", role.getName()); state.put("systemCode", role.getSystemCode());
        state.put("defaultRole", role.isDefaultRole());
        state.put("permissionIds", role.getPermissions().stream().map(p -> p.getId()).sorted().toList());
        return state;
    }

    public Map<String, Object> userState(User user) {
        return Map.of("version", user.getVersion(), "accountType", user.getRole(), "active", user.isActive(), "emailVerified", user.isEmailVerified(),
                "roleIds", user.getRoles().stream().map(r -> r.getId()).sorted().toList());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(User actor, String action, String type, Long id, Map<String, Object> before, Map<String, Object> after) {
        String requestId = UUID.randomUUID().toString();
        String reason = null;
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            var request = attributes.getRequest();
            Object supplied = request.getAttribute(AdminAuditRequestFilter.REQUEST_ID);
            if (supplied != null) requestId = supplied.toString();
            reason = (String) request.getAttribute(AdminAuditRequestFilter.REASON);
        }
        // Flush inside the business transaction: failure rolls back both mutation and audit.
        repository.saveAndFlush(new AdminAuditEvent(actor.getId(), action, type, id, "SUCCESS", requestId, reason, before, after));
    }
}
