package org.backend.role.enums;

/** Trusted identity assigned only by migrations/bootstrap, never by an Admin request. */
public enum SystemRoleCode {
    SUPER_ADMIN,
    OPERATIONS,
    READ_ONLY
}
