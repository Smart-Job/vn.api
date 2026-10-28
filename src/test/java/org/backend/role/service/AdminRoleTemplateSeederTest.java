package org.backend.role.service;

import org.backend.common.exception.ForbiddenException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminRoleTemplateSeederTest {
    @Test void validatesConfiguredDeploymentWithoutCreatingTemplatesOrRegrantingAccess() {
        AdminRoleIdentity identity = mock(AdminRoleIdentity.class);
        new AdminRoleTemplateSeeder(identity).seedRoles();
        verify(identity).requireValidDeployment();
        verifyNoMoreInteractions(identity);
    }

    @Test void missingConfigurationDoesNotStopUnrelatedApplicationStartup() {
        AdminRoleIdentity identity = mock(AdminRoleIdentity.class);
        when(identity.requireValidDeployment()).thenThrow(new ForbiddenException("review required"));
        assertDoesNotThrow(() -> new AdminRoleTemplateSeeder(identity).seedRoles());
    }
}
