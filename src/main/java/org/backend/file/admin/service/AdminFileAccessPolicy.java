package org.backend.file.admin.service;

import lombok.RequiredArgsConstructor;
import org.backend.application.permissions.ApplicationPermission;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.company.permissions.CompanyPermission;
import org.backend.file.admin.repository.AdminFileReferenceRepository;
import org.backend.file.entity.CommonFile;
import org.backend.file.enums.FileType;
import org.backend.permission.entity.Permission;
import org.backend.resume.permissions.ResumePermission;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdminFileAccessPolicy {

    private final AdminFileReferenceRepository references;

    @Transactional(readOnly = true)
    public void ensureAllowed(User admin, CommonFile file) {
        if (admin.getRole() != UserRole.ADMIN || !admin.isActive() || !admin.isEmailVerified()
                || file.getId() == null || file.getOwnerUserId() == null) {
            deny();
        }
        if (admin.getId().equals(file.getOwnerUserId())) {
            return;
        }

        if (file.getType() == FileType.BUSINESS_REGISTRATION
                && hasPermission(admin, CompanyPermission.COMPANY_VERIFICATION_READ.getValue())
                && references.isCompanyVerificationDocument(file.getId(), file.getOwnerUserId())) {
            return;
        }
        if (file.getType() == FileType.RESUME_AVATAR) {
            if (hasPermission(admin, ResumePermission.RESUME_ADMIN_READ.getValue())
                    && references.isResumeAvatar(file.getId(), file.getOwnerUserId())) {
                return;
            }
            if (hasPermission(admin, ApplicationPermission.APPLICATION_ADMIN_READ.getValue())
                    && references.isApplicationSnapshotAvatar(file.getId(), file.getOwnerUserId())) {
                return;
            }
        }
        deny();
    }

    private boolean hasPermission(User admin, String permission) {
        return admin.getRoles().stream()
                .flatMap(role -> role.getPermissions().stream())
                .map(Permission::getName)
                .anyMatch(permission::equals);
    }

    private void deny() {
        throw new ResourceNotFoundException(ErrorMessage.FILE_NOT_FOUND);
    }
}
