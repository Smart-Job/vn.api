package org.backend.permission.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.exception.ErrorMessage;
import org.backend.permission.dto.response.PermissionResponse;
import org.backend.permission.entity.Permission;
import org.backend.permission.repository.PermissionRepository;
import org.backend.permission.service.PermissionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class PermissionServiceImpl implements PermissionService {

    private final PermissionRepository permissionRepository;

    @Override
    @Transactional(readOnly = true)
    public List<PermissionResponse> getAllPermissions() {
        return permissionRepository.findAll()
                .stream()
                .map(PermissionResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PermissionResponse getPermissionById(Long id) {
        Permission permission = permissionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.PERMISSION_NOT_FOUND));
        return PermissionResponse.from(permission);
    }
}



