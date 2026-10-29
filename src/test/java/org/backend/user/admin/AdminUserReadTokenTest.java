package org.backend.user.admin;

import org.backend.role.entity.Role;
import org.backend.user.admin.service.AdminUserReadToken;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class AdminUserReadTokenTest {
    @Test void tokenUsesCurrentBusinessStateAndSortedMembershipWithoutStoredRevision() {
        Role first = Role.builder().id(2L).build();
        Role second = Role.builder().id(7L).build();
        User user = User.builder().id(9L).role(UserRole.ADMIN).fullName("Original")
                .roles(new LinkedHashSet<>(List.of(first, second))).build();
        user.setLastModifiedAt(Instant.parse("2026-10-24T02:00:00Z"));
        long original = AdminUserReadToken.of(user);
        assertTrue(original >= 0 && original < (1L << 52));
        user.setRoles(new LinkedHashSet<>(List.of(second, first)));
        assertEquals(original, AdminUserReadToken.of(user));
        user.setFullName("Business writer edit");
        assertNotEquals(original, AdminUserReadToken.of(user));
        user.setFullName("Original");
        assertEquals(original, AdminUserReadToken.of(user)); // A fingerprint deliberately allows ABA.
        user.setLastModifiedAt(user.getLastModifiedAt().plusSeconds(1));
        assertNotEquals(original, AdminUserReadToken.of(user));
        long modified = AdminUserReadToken.of(user);
        user.getRoles().remove(first);
        assertNotEquals(modified, AdminUserReadToken.of(user));
    }
}
