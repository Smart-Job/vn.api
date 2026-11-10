package org.backend.company.repository;

import lombok.RequiredArgsConstructor;
import org.backend.company.dto.response.PublicCompanyCardResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;

/** Public company ranking. Open posts follow the same publication rules as HomeQueryRepository. */
@Repository
@RequiredArgsConstructor
public class PublicCompanyQueryRepository {
    private static final String MATCHED_COMPANIES_BASE = """
            WITH matched_companies AS (
              SELECT c.id, c.name, c.trade_name, c.logo_url, c.address_id
              FROM companies c
              WHERE NOT c.is_deleted AND c.verification_status = 'VERIFIED'
            """;

    private static final String RANKED_COMPANIES = """
            , open_post_counts AS (
              SELECT p.company_id, count(*) AS open_post_count
              FROM employer_posts p
              JOIN matched_companies c ON c.id = p.company_id
              LEFT JOIN LATERAL (
                SELECT new_status FROM post_moderation_reviews
                WHERE post_id = p.id ORDER BY id DESC LIMIT 1
              ) review ON TRUE
              WHERE NOT p.is_deleted AND p.status = 'ACTIVE'
                AND (p.active_date IS NULL OR p.active_date <= :now)
                AND (p.expire_date IS NULL OR p.expire_date > :now)
                AND COALESCE(review.new_status NOT IN ('HIDDEN', 'REJECTED'), TRUE)
              GROUP BY p.company_id
            )
            SELECT c.id, c.name, c.trade_name, c.logo_url,
                   province.code AS province_code, province.name AS province_name,
                   COALESCE(subscription.plan_code, free_plan.code, 'FREE') AS plan_code,
                   COALESCE(subscription.plan_name, free_plan.name, 'FREE') AS plan_name,
                   COALESCE(subscription.badge_label, free_plan.badge_label) AS badge_label,
                   COALESCE(subscription.listing_priority, free_plan.listing_priority, 0) AS listing_priority,
                   COALESCE(post_counts.open_post_count, 0) AS open_post_count
            FROM matched_companies c
            LEFT JOIN addresses address ON address.id = c.address_id AND NOT address.is_deleted
            LEFT JOIN address_provinces province ON province.code = address.province_code
            LEFT JOIN company_subscriptions subscription ON subscription.company_id = c.id
                AND subscription.status = 'ACTIVE'
                AND subscription.starts_at <= :now AND subscription.ends_at > :now
            LEFT JOIN subscription_plans free_plan ON free_plan.is_free AND NOT free_plan.is_deleted
            LEFT JOIN open_post_counts post_counts ON post_counts.company_id = c.id
            """;

    private static final String RANKING = """
            ORDER BY listing_priority DESC, open_post_count DESC, lower(c.name) ASC NULLS LAST, c.id ASC
            LIMIT :limit OFFSET :offset
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public List<PublicCompanyCardResponse> featured(int limit, Instant now) {
        var params = parameters(null, null, null, now).addValue("limit", limit).addValue("offset", 0);
        return jdbc.query(matchedCompanies(false, false, false) + RANKED_COMPANIES
                        + "WHERE post_counts.open_post_count > 0\n" + RANKING,
                params, (rs, row) -> map(rs));
    }

    public Page<PublicCompanyCardResponse> search(String keyword, Instant createdFrom, Instant createdTo, Pageable pageable, Instant now) {
        var params = parameters(keyword, createdFrom, createdTo, now)
                .addValue("limit", pageable.getPageSize()).addValue("offset", pageable.getOffset());
        String matched = matchedCompanies(params.getValue("keyword") != null, createdFrom != null, createdTo != null);
        long total = jdbc.queryForObject(matched + "SELECT count(*) FROM matched_companies",
                params, Long.class);
        if (total == 0 || pageable.getOffset() >= total) {
            return new PageImpl<>(List.of(), pageable, total);
        }
        var content = jdbc.query(matched + RANKED_COMPANIES + RANKING, params, (rs, row) -> map(rs));
        return new PageImpl<>(content, pageable, total);
    }

    public Page<PublicCompanyCardResponse> search(String keyword, Pageable pageable, Instant now) {
        return search(keyword, null, null, pageable, now);
    }

    private static String matchedCompanies(boolean keyword, boolean createdFrom, boolean createdTo) {
        StringBuilder sql = new StringBuilder(MATCHED_COMPANIES_BASE);
        if (createdFrom) sql.append(" AND c.created_at >= :createdFrom\n");
        if (createdTo) sql.append(" AND c.created_at < :createdTo\n");
        if (keyword) sql.append(" AND (c.name ILIKE :keyword ESCAPE '\\'\n"
                + " OR c.trade_name ILIKE :keyword ESCAPE '\\')\n");
        return sql.append(")\n").toString();
    }

    private static MapSqlParameterSource parameters(String keyword, Instant createdFrom, Instant createdTo, Instant now) {
        String trimmed = keyword == null ? null : keyword.strip();
        String pattern = trimmed == null || trimmed.isEmpty() ? null : "%" + trimmed.toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return new MapSqlParameterSource().addValue("keyword", pattern, Types.VARCHAR)
                .addValue("createdFrom", createdFrom == null ? null : OffsetDateTime.ofInstant(createdFrom, ZoneOffset.UTC), Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("createdTo", createdTo == null ? null : OffsetDateTime.ofInstant(createdTo, ZoneOffset.UTC), Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("now", Timestamp.from(now));
    }

    private static PublicCompanyCardResponse map(java.sql.ResultSet rs) throws java.sql.SQLException {
        Long provinceCode = rs.getObject("province_code", Long.class);
        return new PublicCompanyCardResponse(rs.getLong("id"), rs.getString("name"),
                rs.getString("trade_name"), rs.getString("logo_url"), provinceCode,
                rs.getString("province_name"), rs.getString("plan_code"), rs.getString("plan_name"),
                rs.getString("badge_label"), rs.getInt("listing_priority"), rs.getLong("open_post_count"));
    }
}
