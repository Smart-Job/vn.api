package org.backend.role.service;

import org.backend.audit.AdminSnapshotToken;
import org.backend.role.entity.Role;
import java.util.ArrayList;
import java.util.Comparator;

public final class AdminRoleReadToken {
    private AdminRoleReadToken() { }
    public static long of(Role role) {
        var fields = new ArrayList<Object>();
        fields.add(role.getId()); fields.add(role.getName()); fields.add(role.getDescription());
        fields.add(role.isDefaultRole()); fields.add(role.getCreatedAt()); fields.add(role.getLastModifiedAt());
        role.getPermissions().stream().sorted(Comparator.comparing(p -> p.getId())).forEach(p -> {
            fields.add(p.getId()); fields.add(p.getName());
        });
        return AdminSnapshotToken.of(fields.toArray());
    }
}
