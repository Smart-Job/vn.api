package org.backend.lookup.service;

import org.backend.lookup.entity.LookupValue;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Admin-only opaque edit token; uses the existing row and requires no schema metadata. */
public final class AdminLookupVersion {
    private static final long JAVASCRIPT_SAFE_MASK = (1L << 52) - 1;

    private AdminLookupVersion() {}

    /** A fingerprint, not a monotonic revision. Re-read after every successful mutation. */
    public static long from(LookupValue value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            add(digest, value.getId());
            add(digest, value.getType());
            add(digest, value.getCode());
            add(digest, value.getName());
            add(digest, value.getNameEn());
            add(digest, value.getDescription());
            add(digest, value.getDescriptionEn());
            add(digest, value.isActive());
            add(digest, value.getDisplayOrder());
            add(digest, value.getLastModifiedAt());
            add(digest, value.getLastModifiedBy());
            return ByteBuffer.wrap(digest.digest()).getLong() & JAVASCRIPT_SAFE_MASK;
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    private static void add(MessageDigest digest, Object value) {
        if (value == null) {
            digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(-1).array());
            return;
        }
        byte[] bytes = value.toString().getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
        digest.update(bytes);
    }
}
