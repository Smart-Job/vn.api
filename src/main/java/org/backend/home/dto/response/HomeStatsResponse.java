package org.backend.home.dto.response;

public record HomeStatsResponse(
        long openJobCount,
        long openPositionCount,
        long hiringCompanyCount,
        long candidateProfileCount) implements java.io.Serializable {
}
