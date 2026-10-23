-- Publish visible [DEMO] posts for hungph712004@gmail.com only after company verification.
BEGIN;

DO $activate$
DECLARE
    demo_employer_id bigint;
    demo_company_id bigint;
    activated_count integer;
BEGIN
    SELECT u.id, c.id INTO demo_employer_id, demo_company_id
    FROM users u
    JOIN companies c ON c.owner_user_id = u.id AND NOT c.is_deleted
    WHERE lower(u.email) = 'hungph712004@gmail.com'
      AND u.role = 'EMPLOYER' AND u.active AND NOT u.is_deleted
      AND c.verification_status = 'VERIFIED';
    IF demo_employer_id IS NULL THEN
        RAISE EXCEPTION 'Employer company is not verified';
    END IF;

    IF EXISTS (
        SELECT 1 FROM employer_posts p
        LEFT JOIN employer_post_salaries s ON s.id = p.salary_id AND NOT s.is_deleted
        WHERE p.employer_id = demo_employer_id AND p.company_id = demo_company_id
          AND p.title LIKE '[DEMO] %' AND NOT p.is_deleted AND p.status = 'DRAFT'
          AND (nullif(trim(p.description), '') IS NULL OR p.positions IS NULL OR p.positions <= 0
               OR s.id IS NULL OR (s.salary_mode = 'RANGE' AND
                   (s.min_amount IS NULL OR s.max_amount IS NULL OR s.min_amount <= 0
                    OR s.max_amount < s.min_amount)))
    ) THEN
        RAISE EXCEPTION 'A demo post is missing required activation information';
    END IF;

    UPDATE employer_posts
    SET status = 'ACTIVE', active_date = now(), expire_date = now() + interval '30 days',
        last_modified_by = 'demo-activation:hungph712004:20261021', last_modified_at = now()
    WHERE employer_id = demo_employer_id AND company_id = demo_company_id
      AND title LIKE '[DEMO] %' AND NOT is_deleted AND status = 'DRAFT';
    GET DIAGNOSTICS activated_count = ROW_COUNT;
    RAISE NOTICE 'Activated % visible demo posts', activated_count;
END;
$activate$;

COMMIT;
