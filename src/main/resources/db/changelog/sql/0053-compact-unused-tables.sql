-- Preserve the current language preference before removing its one-to-one table.
ALTER TABLE users ADD COLUMN language VARCHAR(10) NOT NULL DEFAULT 'VI';
ALTER TABLE users ADD COLUMN setting_id BIGINT;
UPDATE users u SET language = s.language, setting_id = s.id
FROM user_settings s WHERE s.user_id = u.id AND NOT s.is_deleted;
DROP TABLE user_settings;

-- Keep salary values and the old response identifier on the post itself.
ALTER TABLE employer_posts
  ADD COLUMN salary_min_amount INT,
  ADD COLUMN salary_max_amount INT,
  ADD COLUMN salary_amount INT,
  ADD COLUMN salary_currency VARCHAR(10),
  ADD COLUMN salary_period VARCHAR(30),
  ADD COLUMN salary_mode VARCHAR(30),
  ADD COLUMN salary_target VARCHAR(30),
  ADD COLUMN salary_is_deleted BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE employer_posts p SET
  salary_min_amount = s.min_amount,
  salary_max_amount = s.max_amount,
  salary_amount = s.amount,
  salary_currency = s.currency,
  salary_period = s.period,
  salary_mode = s.salary_mode,
  salary_target = s.salary_target,
  salary_is_deleted = s.is_deleted
FROM employer_post_salaries s WHERE p.salary_id = s.id;
-- @NotFound(IGNORE) previously treated dangling salary references as absent.
UPDATE employer_posts p SET salary_id = NULL
WHERE salary_id IS NOT NULL AND NOT EXISTS
  (SELECT 1 FROM employer_post_salaries s WHERE s.id = p.salary_id);
ALTER TABLE employer_posts DROP CONSTRAINT fk_employer_posts_salary;
DROP TABLE employer_post_salaries;

-- The section catalog now comes from ResumeSectionCode; its last child table was removed in 0052.
DROP TABLE resume_sections;
-- These two tables were read only by the historical 0031 migration. Runtime locking uses an advisory lock.
DROP TABLE IF EXISTS admin_security_guard;
DROP TABLE IF EXISTS admin_system_role_confirmation;
