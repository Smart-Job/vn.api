package org.backend.user.admin.service;

import org.backend.role.entity.Role;
import org.backend.user.entity.User;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Opaque current-state fingerprint for Admin DTOs; not a persistent or monotonic revision. */
public final class AdminUserReadToken {
    // Keep the existing version range within JavaScript's safe integer range.
    private static final long VERSION_MASK = (1L << 52) - 1;

    private AdminUserReadToken() { }

    public static long of(User user) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (Object value : new Object[] { user.getId(), user.getEmail(), user.getPassword(), user.getFullName(),
                    user.getRole(), user.isActive(), user.isEmailVerified(), user.getLastLoginAt(),
                    user.getCreatedBy(), user.getCreatedAt(), user.getLastModifiedBy(), user.getLastModifiedAt() }) {
                append(digest, value);
            }
            if (user.getRoles() != null) user.getRoles().stream().map(Role::getId)
                    .filter(java.util.Objects::nonNull).sorted().forEach(id -> append(digest, id));
            return ByteBuffer.wrap(digest.digest()).getLong() & VERSION_MASK;
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    private static void append(MessageDigest digest, Object value) {
        byte[] bytes = value == null ? new byte[0] : value.toString().getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(value == null ? -1 : bytes.length).array());
        digest.update(bytes);
    }
}
