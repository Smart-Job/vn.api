package org.backend.audit;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Equality token for Admin read/edit forms; no schema or shared entity version column. */
public final class AdminSnapshotToken {
    // Keep the existing version range within JavaScript's safe integer range.
    private static final long VERSION_MASK = (1L << 52) - 1;

    private AdminSnapshotToken() { }
    public static long of(Object... fields) {
        try {
            var hash = MessageDigest.getInstance("SHA-256");
            for (Object field : fields) {
                byte[] bytes = field == null ? new byte[0] : field.toString().getBytes(StandardCharsets.UTF_8);
                hash.update(ByteBuffer.allocate(4).putInt(field == null ? -1 : bytes.length).array());
                hash.update(bytes);
            }
            return ByteBuffer.wrap(hash.digest()).getLong() & VERSION_MASK;
        } catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
}
