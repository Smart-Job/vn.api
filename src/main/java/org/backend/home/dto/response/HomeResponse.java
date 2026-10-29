package org.backend.home.dto.response;

import java.util.List;

public record HomeResponse(
        HomeStatsResponse stats,
        List<HomeKeywordResponse> popularKeywords,
        List<HomeCategoryResponse> topCategories) implements java.io.Serializable {
}
