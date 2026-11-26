package org.backend.audit;

import org.backend.role.entity.Role;
import org.backend.user.entity.User;
import org.backend.role.service.AdminRoleIdentity;
import org.backend.user.admin.service.AdminUserReadToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import java.util.*;

@Service
public class AdminAuditService {
    private final AdminAuditRepository repository;
    private final AdminRoleIdentity roleIdentity;

    public AdminAuditService(
            AdminAuditRepository repository,
            AdminRoleIdentity roleIdentity) {
        this.repository = repository;
        this.roleIdentity = roleIdentity;
    }

    public Map<String, Object> roleState(Role role) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("name", role.getName());
        state.put("systemCode", roleIdentity.systemCode(role));
        state.put("description", role.getDescription());
        state.put("defaultRole", role.isDefaultRole());
        state.put("permissionIds", role.getPermissions().stream().map(permission -> permission.getId()).sorted().toList());
        return state;
    }

    public Map<String, Object> userState(User user) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("version", AdminUserReadToken.of(user));
        state.put("fullName", user.getFullName());
        state.put("accountType", user.getRole());
        state.put("active", user.isActive());
        state.put("emailVerified", user.isEmailVerified());
        state.put("roleIds", user.getRoles().stream().map(role -> role.getId()).sorted().toList());
        return state;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(User actor, String action, String type, Long id, Map<String, Object> before, Map<String, Object> after) {
        String requestId = UUID.randomUUID().toString();
        String reason = null;
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            var request = attributes.getRequest();
            Object suppliedRequestId = request.getAttribute(AdminAuditRequestFilter.REQUEST_ID);
            if (suppliedRequestId != null) {
                requestId = suppliedRequestId.toString();
            }
            reason = (String) request.getAttribute(AdminAuditRequestFilter.REASON);
        }
        // Flush inside the business transaction: failure rolls back both mutation and audit.
        repository.saveAndFlush(new AdminAuditEvent(actor.getId(), action, type, id, "SUCCESS", requestId, reason, before, after));
    }
}
