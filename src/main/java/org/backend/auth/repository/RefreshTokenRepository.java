package org.backend.auth.repository;

import org.backend.auth.entity.RefreshToken;
import org.backend.user.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    void deleteByUser(User user);

    @Modifying
    @Query("""
            UPDATE RefreshToken token
            SET token.revoked = true,
                token.revokedAt = :revokedAt
            WHERE token.user.id = :userId
                AND token.revoked = false
            """)
    int revokeActiveTokensByUserId(Long userId, Instant revokedAt);
}
