-- One-time cleanup for the inspected Smart Job demo database (company IDs 1, 3, 4, 7, 15).
-- Keeps applications and their histories; posts with no live applications are soft-deleted.
-- Requires an explicit opt-in in the same psql connection.
BEGIN;

DO $retire$
DECLARE
    marker constant text := 'showcase-cleanup:v1';
BEGIN
    IF current_setting('smartjob.retire_mock', true) IS DISTINCT FROM 'enabled' THEN
        RAISE EXCEPTION 'Explicit smartjob.retire_mock opt-in required';
    END IF;
    IF (SELECT count(*) FROM companies WHERE id IN (1, 3) AND coalesce(btrim(name), '') = '') <> 2
       OR EXISTS (SELECT 1 FROM employer_posts WHERE company_id IN (1, 3) AND NOT is_deleted)
       OR NOT EXISTS (SELECT 1 FROM companies WHERE id = 4 AND coalesce(btrim(name), '') = '')
       OR EXISTS (SELECT 1 FROM employer_posts WHERE company_id = 4 AND title !~ '^\[DEMO\] ')
       OR NOT EXISTS (SELECT 1 FROM companies c JOIN users u ON u.id = c.owner_user_id
                      WHERE c.id = 7 AND u.email = 'mock.employer@smartjob.local'
                        AND u.role = 'EMPLOYER')
       OR NOT EXISTS (SELECT 1 FROM companies
                      WHERE id = 15 AND name = 'Công ty TNHH SmartJob Demo - DỮ LIỆU THỬ NGHIỆM') THEN
        RAISE EXCEPTION 'Inspected mock records changed; abort cleanup';
    END IF;

    UPDATE employer_posts SET status = 'CLOSED', last_modified_by = marker,
        last_modified_at = now()
      WHERE company_id IN (4, 7, 15) AND status = 'ACTIVE' AND NOT is_deleted;
    UPDATE post_recruitment_rounds r SET closed_at = now(), close_reason = 'MANUAL'
      FROM employer_posts p
      WHERE r.post_id = p.id AND p.company_id IN (4, 7, 15)
        AND p.status = 'CLOSED' AND r.closed_at IS NULL;
    UPDATE employer_posts p SET is_deleted = true, last_modified_by = marker,
        last_modified_at = now()
      WHERE p.company_id IN (4, 7, 15) AND p.status IN ('CLOSED', 'DRAFT') AND NOT p.is_deleted
        AND NOT EXISTS (SELECT 1 FROM applications a
                        WHERE a.post_id = p.id AND NOT a.is_deleted);
    UPDATE companies SET verification_status = 'NOT_SUBMITTED',
        last_modified_by = marker, last_modified_at = now()
      WHERE id IN (1, 3, 4, 7, 15) AND verification_status = 'VERIFIED';
    UPDATE users SET active = false, last_modified_by = marker,
        last_modified_at = now()
      WHERE email = 'mock.employer@smartjob.local' AND role = 'EMPLOYER' AND active;
END;
$retire$;

COMMIT;
