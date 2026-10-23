package org.backend.role.repository;

import org.backend.role.entity.Role;
import org.backend.role.enums.SystemRoleCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RoleRepository extends JpaRepository<Role, Long> {

    boolean existsByNameIgnoreCase(String name);

    Optional<Role> findByNameIgnoreCase(String name);

    Optional<Role> findBySystemCode(SystemRoleCode systemCode);

    @Query("""
            SELECT DISTINCT role
            FROM Role role
            LEFT JOIN FETCH role.permissions
            WHERE role.id = :id
            """)
    Optional<Role> findByIdWithPermissions(Long id);

    @Query("""
            SELECT DISTINCT role
            FROM Role role
            LEFT JOIN FETCH role.permissions
            WHERE role.id IN :ids
            """)
    List<Role> findAllByIdWithPermissions(Collection<Long> ids);

    @Query("""
            SELECT DISTINCT role
            FROM Role role
            LEFT JOIN FETCH role.permissions
            """)
    List<Role> findAllWithPermissions();

    @Query(value = """
            SELECT CASE WHEN COUNT(*) > 0 THEN TRUE ELSE FALSE END
            FROM users_roles
            WHERE role_id = :roleId
            """, nativeQuery = true)
    boolean existsUserByRoleId(Long roleId);

    @Query(value = """
            SELECT CASE WHEN COUNT(*) > 0 THEN TRUE ELSE FALSE END
            FROM roles_permissions
            WHERE permission_id = :permissionId
            """, nativeQuery = true)
    boolean existsRoleByPermissionId(Long permissionId);

    @Modifying
    @Query("UPDATE Role role SET role.defaultRole = false WHERE role.defaultRole = true")
    void clearDefaultRoles();
}
