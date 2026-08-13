package org.backend.user.repository;

import org.backend.user.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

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
            """)
    Optional<User> findByEmailIgnoreCaseWithRolesAndPermissions(String email);
}
