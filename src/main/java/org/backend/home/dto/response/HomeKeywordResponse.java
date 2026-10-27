package org.backend.home.dto.response;

/** A hero-search chip; {@code type} tells the client which search filter {@code code} belongs to. */
public record HomeKeywordResponse(
        HomeKeywordType type,
        String code,
        String name,
        long jobCount) implements java.io.Serializable {

    public enum HomeKeywordType { SKILL, JOB_POSITION }
}
