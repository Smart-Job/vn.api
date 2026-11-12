-- Keep the current CV API shape, row IDs and array order while moving the child data into one document.
ALTER TABLE resumes ADD COLUMN content_json jsonb NOT NULL DEFAULT
  '{"links":[],"experiences":[],"educations":[],"skills":[],"projects":[],"certificates":[],"languages":[],"sectionItems":[]}'::jsonb;

UPDATE resumes r SET content_json = jsonb_build_object(
  'links', (SELECT COALESCE(jsonb_agg(jsonb_build_object(
      'id', c.id, 'label', c.label, 'url', c.url) ORDER BY c.id), '[]'::jsonb)
    FROM resume_links c WHERE c.resume_id = r.id),
  'experiences', (SELECT COALESCE(jsonb_agg(jsonb_build_object(
      'id', c.id, 'companyName', c.company_name, 'position', c.position,
      'startDate', to_char(c.start_date, CASE c.start_precision WHEN 'YEAR' THEN 'YYYY' WHEN 'MONTH' THEN 'YYYY-MM' ELSE 'YYYY-MM-DD' END),
      'endDate', to_char(c.end_date, CASE c.end_precision WHEN 'YEAR' THEN 'YYYY' WHEN 'MONTH' THEN 'YYYY-MM' ELSE 'YYYY-MM-DD' END),
      'current', c.is_current, 'description', c.description) ORDER BY c.id), '[]'::jsonb)
    FROM resume_experiences c WHERE c.resume_id = r.id),
  'educations', (SELECT COALESCE(jsonb_agg(jsonb_build_object(
      'id', c.id, 'schoolName', c.school_name, 'major', c.major, 'degreeName', c.degree_name,
      'gpa', c.gpa, 'gpaScale', c.gpa_scale,
      'startDate', to_char(c.start_date, CASE c.start_precision WHEN 'YEAR' THEN 'YYYY' WHEN 'MONTH' THEN 'YYYY-MM' ELSE 'YYYY-MM-DD' END),
      'endDate', to_char(c.end_date, CASE c.end_precision WHEN 'YEAR' THEN 'YYYY' WHEN 'MONTH' THEN 'YYYY-MM' ELSE 'YYYY-MM-DD' END),
      'current', c.is_current, 'description', c.description) ORDER BY c.id), '[]'::jsonb)
    FROM resume_educations c WHERE c.resume_id = r.id),
  'skills', (SELECT COALESCE(jsonb_agg(jsonb_build_object(
      'id', c.id, 'name', c.name) ORDER BY c.id), '[]'::jsonb)
    FROM resume_skills c WHERE c.resume_id = r.id),
  'projects', (SELECT COALESCE(jsonb_agg(jsonb_build_object(
      'id', c.id, 'name', c.name, 'role', c.role, 'url', c.url,
      'startDate', to_char(c.start_date, CASE c.start_precision WHEN 'YEAR' THEN 'YYYY' WHEN 'MONTH' THEN 'YYYY-MM' ELSE 'YYYY-MM-DD' END),
      'endDate', to_char(c.end_date, CASE c.end_precision WHEN 'YEAR' THEN 'YYYY' WHEN 'MONTH' THEN 'YYYY-MM' ELSE 'YYYY-MM-DD' END),
      'current', c.is_current, 'description', c.description) ORDER BY c.id), '[]'::jsonb)
    FROM resume_projects c WHERE c.resume_id = r.id),
  'certificates', (SELECT COALESCE(jsonb_agg(jsonb_build_object(
      'id', c.id, 'name', c.name, 'issuer', c.issuer,
      'issuedDate', to_char(c.issued_date, CASE c.issued_precision WHEN 'YEAR' THEN 'YYYY' WHEN 'MONTH' THEN 'YYYY-MM' ELSE 'YYYY-MM-DD' END),
      'expiredDate', to_char(c.expired_date, CASE c.expired_precision WHEN 'YEAR' THEN 'YYYY' WHEN 'MONTH' THEN 'YYYY-MM' ELSE 'YYYY-MM-DD' END),
      'url', c.url) ORDER BY c.id), '[]'::jsonb)
    FROM resume_certificates c WHERE c.resume_id = r.id),
  'languages', (SELECT COALESCE(jsonb_agg(jsonb_build_object(
      'id', c.id, 'languageName', c.language_name, 'proficiencyText', c.proficiency_text,
      'certificateName', c.certificate_name, 'score', c.score) ORDER BY c.id), '[]'::jsonb)
    FROM resume_languages c WHERE c.resume_id = r.id),
  'sectionItems', (SELECT COALESCE(jsonb_agg(jsonb_build_object(
      'sectionCode', g.section_code, 'items', g.items) ORDER BY g.first_id), '[]'::jsonb)
    FROM (SELECT c.section_code, MIN(c.id) AS first_id, jsonb_agg(jsonb_build_object(
        'id', c.id, 'title', c.title, 'subtitle', c.subtitle,
        'startDate', to_char(c.start_date, CASE c.start_precision WHEN 'YEAR' THEN 'YYYY' WHEN 'MONTH' THEN 'YYYY-MM' ELSE 'YYYY-MM-DD' END),
        'endDate', to_char(c.end_date, CASE c.end_precision WHEN 'YEAR' THEN 'YYYY' WHEN 'MONTH' THEN 'YYYY-MM' ELSE 'YYYY-MM-DD' END),
        'url', c.url, 'description', c.description) ORDER BY c.id) AS items
      FROM resume_section_items c WHERE c.resume_id = r.id GROUP BY c.section_code) g));

ALTER TABLE resumes ADD CONSTRAINT ck_resumes_content_json_object
  CHECK (jsonb_typeof(content_json) = 'object');

CREATE SEQUENCE resume_child_item_id_seq;
SELECT setval('resume_child_item_id_seq', GREATEST(1, COALESCE((
  SELECT MAX(id) FROM (
    SELECT id FROM resume_links UNION ALL SELECT id FROM resume_experiences
    UNION ALL SELECT id FROM resume_educations UNION ALL SELECT id FROM resume_skills
    UNION ALL SELECT id FROM resume_projects UNION ALL SELECT id FROM resume_certificates
    UNION ALL SELECT id FROM resume_languages UNION ALL SELECT id FROM resume_section_items
  ) existing_ids), 0)));

DROP TABLE resume_section_items;
DROP TABLE resume_languages;
DROP TABLE resume_certificates;
DROP TABLE resume_projects;
DROP TABLE resume_skills;
DROP TABLE resume_educations;
DROP TABLE resume_experiences;
DROP TABLE resume_links;

ALTER TABLE companies ADD COLUMN image_urls jsonb NOT NULL DEFAULT '[]'::jsonb;
UPDATE companies c SET image_urls = (SELECT COALESCE(jsonb_agg(i.image_url ORDER BY i.display_order), '[]'::jsonb)
  FROM company_images i WHERE i.company_id = c.id);
ALTER TABLE companies ADD CONSTRAINT ck_companies_image_urls_array
  CHECK (jsonb_typeof(image_urls) = 'array');
DROP TABLE company_images;
