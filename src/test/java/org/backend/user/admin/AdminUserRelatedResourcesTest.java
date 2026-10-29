package org.backend.user.admin;

import org.backend.user.admin.service.AdminUserRelatedResources;
import org.junit.jupiter.api.Test;
import java.util.Set;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class AdminUserRelatedResourcesTest {
    @Test void ordinaryAccountReadDoesNotGrantCvApplicationOrAuditLinks(){
        assertTrue(AdminUserRelatedResources.forUser(42L,7L,Set.of("internal_user_read")).isEmpty());
    }
    @Test void retiredResumeAndApplicationPermissionsDoNotCreateLinks(){
        var links=AdminUserRelatedResources.forUser(42L,7L,Set.of("resume_admin_read","application_admin_read"));
        assertTrue(links.isEmpty());
    }
    @Test void accountAndCompanyScopesAreKeptSeparate(){
        var links=AdminUserRelatedResources.forUser(42L,7L,Set.of("application_admin_read","post_admin_read","company_verification_read","admin_audit_read"));
        assertFalse(links.containsKey("submittedApplications"));
        assertFalse(links.containsKey("receivedApplications"));
        assertEquals(Map.of("employerId",42L),links.get("posts").body());
        assertEquals("/api/v1/admin/companies/7",links.get("company").path());
        assertEquals("/api/v1/admin/audit-logs?targetType=USER&targetId=42",links.get("audit").path());
        assertTrue(links.values().stream().allMatch(r->r.method().equals("GET")||r.path().endsWith("/search")));
        assertFalse(AdminUserRelatedResources.forUser(42L,null,Set.of("company_verification_read")).containsKey("company"));
    }
}
