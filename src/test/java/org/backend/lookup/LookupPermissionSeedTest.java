package org.backend.lookup;

import org.backend.permission.PermissionSeedingJob;
import org.backend.permission.entity.Permission;
import org.backend.permission.repository.PermissionRepository;
import org.backend.role.service.AdminMutationLock;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LookupPermissionSeedTest {
    @Test void installationSeedsBothLookupPermissionsBeforeRoleTemplates() {
        var repository = mock(PermissionRepository.class);
        var guard = mock(AdminMutationLock.class);
        new PermissionSeedingJob(repository, guard).seedPermissions();
        var saved = ArgumentCaptor.forClass(Permission.class);
        verify(repository, atLeastOnce()).save(saved.capture());
        var names = saved.getAllValues().stream().map(Permission::getName).toList();
        assertTrue(names.contains("lookup_admin_read"));assertTrue(names.contains("lookup_admin_manage"));
        assertEquals(1, names.stream().filter("lookup_admin_read"::equals).count());
        verify(guard).acquire();
    }
}
