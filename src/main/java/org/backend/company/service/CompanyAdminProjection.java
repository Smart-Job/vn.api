package org.backend.company.service;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.backend.company.entity.Company;
import org.backend.company.entity.CompanyVerificationRequest;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/** Admin-only projections over existing business records. No duplicate company state is stored. */
@Service
@RequiredArgsConstructor
public class CompanyAdminProjection {
    private final NamedParameterJdbcTemplate jdbc;
    private final EntityManager entityManager;

    // Include child rows because another application may edit them without updating companies.
    static final String COMPANY_CONTENT = """
            to_jsonb(b.*)::text || '|' ||
            COALESCE((SELECT to_jsonb(a.*)::text FROM addresses a WHERE a.id = b.address_id), '') || '|' ||
            COALESCE((SELECT jsonb_agg(to_jsonb(i.*) ORDER BY i.display_order)::text
                      FROM company_images i WHERE i.company_id = b.id), '[]') || '|' ||
            COALESCE((SELECT jsonb_agg(to_jsonb(f.*) ORDER BY f.display_order)::text
                      FROM company_image_files f WHERE f.company_id = b.id), '[]') || '|' ||
            COALESCE((SELECT jsonb_agg(to_jsonb(q.*) ORDER BY q.id)::text
                      FROM company_verification_requests q WHERE q.company_id = b.id), '[]') || '|' ||
            COALESCE((SELECT jsonb_agg(to_jsonb(h.*) ORDER BY h.reviewed_at, h.id)::text
                      FROM company_verification_request_histories h WHERE h.company_id = b.id), '[]')
            """;

    static final String COMPANY_SQL = """
            SELECT (hashtextextended(
            """ + COMPANY_CONTENT + """
                    , 0) & 4503599627370495)::bigint AS version,
              CASE
                WHEN b.verification_status IN ('PENDING', 'NOT_SUBMITTED') THEN NULL
                WHEN b.verification_status = 'REJECTED' AND rv.id IS NOT NULL
                     AND (h.id IS NULL OR rv.occurred_at >= h.reviewed_at)
                  THEN rv.after_state->>'note'
                ELSE COALESCE(h.rejection_reason, h.note)
              END AS verification_note
            FROM companies b
            LEFT JOIN LATERAL (
              SELECT id, rejection_reason, note, reviewed_at
              FROM company_verification_request_histories
              WHERE company_id = b.id AND NOT is_deleted
              ORDER BY reviewed_at DESC, id DESC LIMIT 1
            ) h ON TRUE
            LEFT JOIN LATERAL (
              SELECT id, occurred_at, after_state FROM admin_audit_events
              WHERE target_type = 'COMPANY' AND target_id = b.id
                AND action = 'COMPANY_VERIFICATION_REVOKE' AND outcome = 'SUCCESS'
              ORDER BY occurred_at DESC, id DESC LIMIT 1
            ) rv ON TRUE
            WHERE b.id = :id
            """;

    static final String REQUEST_SQL = """
            SELECT (hashtextextended(to_jsonb(r.*)::text || '|' ||
            """ + COMPANY_CONTENT + """
                    , 0) & 4503599627370495)::bigint AS version,
                   h.reviewer_user_id, u.full_name AS reviewer_name, h.note
            FROM company_verification_requests r JOIN companies b ON b.id = r.company_id
            LEFT JOIN LATERAL (
              SELECT reviewer_user_id, note FROM company_verification_request_histories
              WHERE verification_request_id = r.id AND NOT is_deleted
              ORDER BY reviewed_at DESC, id DESC LIMIT 1
            ) h ON TRUE
            LEFT JOIN users u ON u.id = h.reviewer_user_id
            WHERE r.id = :id
            """;

    // Compute each company's existing content once for the requests in this page.
    // The fingerprint input stays identical to REQUEST_SQL; no stored version is introduced.
    static final String REQUESTS_SQL = """
            WITH request_companies AS MATERIALIZED (
              SELECT b.id,
            """ + COMPANY_CONTENT + """
                     AS content
              FROM companies b
              WHERE b.id IN (SELECT company_id FROM company_verification_requests WHERE id IN (:ids))
            )
            SELECT r.id AS request_id,
                   (hashtextextended(to_jsonb(r.*)::text || '|' || b.content, 0) & 4503599627370495)::bigint AS version,
                   h.reviewer_user_id, u.full_name AS reviewer_name, h.note
            FROM company_verification_requests r JOIN request_companies b ON b.id = r.company_id
            LEFT JOIN LATERAL (
              SELECT reviewer_user_id, note FROM company_verification_request_histories
              WHERE verification_request_id = r.id AND NOT is_deleted
              ORDER BY reviewed_at DESC, id DESC LIMIT 1
            ) h ON TRUE
            LEFT JOIN users u ON u.id = h.reviewer_user_id
            WHERE r.id IN (:ids)
            """;

    public record CompanyMetadata(long version, String verificationNote) { }
    public record RequestMetadata(long version, Long reviewerUserId, String reviewerName, String note) { }

    @Transactional(readOnly = true)
    public CompanyMetadata company(Long id) {
        return jdbc.queryForObject(COMPANY_SQL, Map.of("id", id), (rs, row) ->
                new CompanyMetadata(rs.getLong("version"), rs.getString("verification_note")));
    }

    @Transactional(readOnly = true)
    public RequestMetadata request(Long id) {
        return jdbc.queryForObject(REQUEST_SQL, Map.of("id", id), (rs, row) ->
                new RequestMetadata(rs.getLong("version"), rs.getObject("reviewer_user_id", Long.class),
                        rs.getString("reviewer_name"), rs.getString("note")));
    }

    @Transactional(readOnly = true)
    public Map<Long, RequestMetadata> requests(Collection<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        var rows = jdbc.query(REQUESTS_SQL, Map.of("ids", ids), (rs, row) ->
                Map.entry(rs.getLong("request_id"), new RequestMetadata(
                        rs.getLong("version"), rs.getObject("reviewer_user_id", Long.class),
                        rs.getString("reviewer_name"), rs.getString("note"))));
        Map<Long, RequestMetadata> result = new LinkedHashMap<>();
        rows.forEach(entry -> result.put(entry.getKey(), entry.getValue()));
        return result;
    }

    /** The company row must already be locked. FK inserts serialize on that parent lock. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockContent(Company company) {
        Map<String, Long> params = Map.of("id", company.getId());
        // PostgreSQL's Hibernate lock can be FOR NO KEY UPDATE; explicitly block FK inserts too.
        jdbc.queryForList("SELECT id FROM companies WHERE id = :id FOR UPDATE", params);
        jdbc.queryForList("SELECT id FROM addresses WHERE id = (SELECT address_id FROM companies WHERE id = :id) FOR UPDATE", params);
        jdbc.queryForList("SELECT company_id FROM company_images WHERE company_id = :id ORDER BY display_order FOR UPDATE", params);
        jdbc.queryForList("SELECT company_id FROM company_image_files WHERE company_id = :id ORDER BY display_order FOR UPDATE", params);
        jdbc.queryForList("SELECT id FROM company_verification_requests WHERE company_id = :id ORDER BY id FOR UPDATE", params);
        jdbc.queryForList("SELECT id FROM company_verification_request_histories WHERE company_id = :id ORDER BY id FOR UPDATE", params);
        entityManager.refresh(company);
        if (company.getAddress() != null) entityManager.refresh(company.getAddress());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void refreshCompany(Company company) {
        // Also used by existing Employer writes: this only reloads the ordinary entity.
        entityManager.refresh(company);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void refreshRequest(CompanyVerificationRequest request) {
        entityManager.refresh(request);
    }
}
