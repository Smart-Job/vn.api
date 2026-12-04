package org.backend.user.repository;

import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {
    @Modifying
    @Query("UPDATE User user SET user.tokenVersion = user.tokenVersion + 1 WHERE user.id = :userId")
    int incrementTokenVersion(Long userId);

    @Query("SELECT DISTINCT u FROM User u LEFT JOIN FETCH u.roles WHERE u.id IN :ids")
    List<User> findAdminPageUsersWithRoles(@org.springframework.data.repository.query.Param("ids") java.util.Collection<Long> ids);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id = :id")
    Optional<User> findByIdForUpdate(Long id);

    List<User> findAllByEmailIgnoreCase(String email);

    Optional<User> findByEmailIgnoreCaseAndRole(String email, UserRole role);

    boolean existsByEmailIgnoreCaseAndRole(String email, UserRole role);

    boolean existsByRole(UserRole role);

    @Query("""
            SELECT COUNT(DISTINCT u.id) FROM User u JOIN u.roles r
            WHERE u.role = org.backend.user.enums.UserRole.ADMIN
              AND u.active = true AND u.emailVerified = true
              AND r.id = :roleId AND u.id <> :excludedUserId
            """)
    long countAvailableAdminsByRoleId(Long roleId, Long excludedUserId);

    @Query("SELECT COUNT(DISTINCT u.id) FROM User u JOIN u.roles r WHERE r.id = :roleId AND u.role <> org.backend.user.enums.UserRole.ADMIN")
    long countNonAdminHoldersByRoleId(Long roleId);

    @EntityGraph(attributePaths = {"roles"})
    Optional<User> findWithRolesById(Long id);

    @Query("""
            SELECT DISTINCT user
            FROM User user
            LEFT JOIN FETCH user.roles role
            LEFT JOIN FETCH role.permissions
            WHERE user.id = :id
            """)
    Optional<User> findByIdWithRolesAndPermissions(Long id);

    @Query("""
            SELECT DISTINCT user
            FROM User user
            LEFT JOIN FETCH user.roles role
            LEFT JOIN FETCH role.permissions
            WHERE LOWER(user.email) = LOWER(:email)
              AND user.role = :userRole
            """)
    Optional<User> findByEmailIgnoreCaseWithRolesAndPermissions(String email, UserRole userRole);
}
