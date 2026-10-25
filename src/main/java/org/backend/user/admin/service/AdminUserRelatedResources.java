package org.backend.user.admin.service;

import org.backend.audit.AuditPermission;
import org.backend.application.permissions.ApplicationPermission;
import org.backend.company.permissions.CompanyPermission;
import org.backend.permission.permissions.AppPermission;
import org.backend.permission.permissions.UserPermission;
import org.backend.post.permissions.PostPermission;
import org.backend.resume.permissions.ResumePermission;
import org.backend.user.admin.dto.response.AdminUserRelatedResource;
import java.util.*;

public final class AdminUserRelatedResources {
    private AdminUserRelatedResources() { }
    public static Map<String,AdminUserRelatedResource> forUser(Long userId,Long companyId,Set<String> permissions) {
        var links=new LinkedHashMap<String,AdminUserRelatedResource>();
        if(companyId!=null)add(links,permissions,"company",CompanyPermission.COMPANY_VERIFICATION_READ,"GET","/admin/companies/"+companyId,Map.of());
        add(links,permissions,"resumes",ResumePermission.RESUME_ADMIN_READ,"GET","/admin/users/"+userId+"/resumes",Map.of());
        add(links,permissions,"submittedApplications",ApplicationPermission.APPLICATION_ADMIN_READ,"POST","/admin/applications/search",Map.of("candidateId",userId));
        add(links,permissions,"receivedApplications",ApplicationPermission.APPLICATION_ADMIN_READ,"POST","/admin/applications/search",Map.of("employerId",userId));
        add(links,permissions,"posts",PostPermission.POST_ADMIN_READ,"POST","/admin/posts/search",Map.of("employerId",userId));
        add(links,permissions,"statusHistory",UserPermission.INTERNAL_USER_STATUS_HISTORY_READ,"GET","/admin/users/"+userId+"/status-histories",Map.of());
        add(links,permissions,"audit",AuditPermission.AUDIT_READ,"GET","/admin/audit-logs?targetType=USER&targetId="+userId,Map.of());
        return Collections.unmodifiableMap(links);
    }
    private static void add(Map<String,AdminUserRelatedResource> links,Set<String> held,String name,
            AppPermission permission,String method,String path,Map<String,Object> body) {
        if(held.contains(permission.getValue()))links.put(name,new AdminUserRelatedResource(method,"/api/v1"+path,body,permission.getValue()));
    }
}
