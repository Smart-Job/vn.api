-- Demo data for hungph712004@gmail.com (EMPLOYER).
-- Run with psql -v ON_ERROR_STOP=1 -f scripts/seed-employer-demo.sql.
-- The marker makes a successful run idempotent. All changes are one transaction.
BEGIN;

DO $seed$
#variable_conflict use_variable
DECLARE
    marker constant text := 'demo-seed:hungph712004:20261021';
    employer_id bigint;
    company_id bigint;
    template_revision_id bigint;
    salary_id bigint;
    post_id bigint;
    candidate_id bigint;
    resume_id bigint;
    application_id bigint;
    post_number integer := 0;
    candidate_number integer;
    slot integer;
    full_name text;
    candidate_email text;
    candidate_phone text;
    headline text;
    cv_html text;
    app_status text;
    app_time timestamptz;
    snapshot jsonb;
    job record;
    post_row record;
    surnames text[] := ARRAY['Nguyễn','Trần','Lê','Phạm','Hoàng','Huỳnh','Phan','Vũ','Đặng','Bùi'];
    middles text[] := ARRAY['Minh','Thanh','Ngọc','Gia'];
    given_names text[] := ARRAY['Anh','Bình','Châu','Dũng','Hà','Hải','Hân','Huy','Khánh','Lan','Linh','Long','Mai','Nam','Nhung','Phong','Quân','Thảo','Trang','Vy'];
BEGIN
    SELECT u.id, c.id INTO employer_id, company_id
    FROM users u JOIN companies c ON c.owner_user_id = u.id AND NOT c.is_deleted
    WHERE lower(u.email) = 'hungph712004@gmail.com'
      AND u.role = 'EMPLOYER' AND u.active AND NOT u.is_deleted;
    IF employer_id IS NULL THEN
        RAISE EXCEPTION 'Employer account or company not found';
    END IF;
    IF EXISTS (SELECT 1 FROM employer_posts WHERE created_by = marker) THEN
        RAISE NOTICE 'Demo data already exists; no rows added';
        RETURN;
    END IF;
    SELECT id INTO template_revision_id FROM resume_template_revisions ORDER BY id LIMIT 1;
    IF template_revision_id IS NULL THEN
        RAISE EXCEPTION 'No resume template revision exists';
    END IF;

    FOR job IN
        SELECT * FROM (VALUES
          (1, 'Nhân viên bán hàng thời trang', 'ONSITE', 'FULL_TIME', 8000000, 13000000, 'SALES_STAFF', '["SALES","COMMUNICATION"]', 'Tư vấn trang phục, chăm sóc khách và theo dõi hàng trưng bày.'),
          (2, 'Tư vấn viên mỹ phẩm', 'ONSITE', 'FULL_TIME', 9000000, 15000000, 'SALES_STAFF', '["SALES","COMMUNICATION"]', 'Giới thiệu sản phẩm, tư vấn nhu cầu và hỗ trợ sau bán hàng.'),
          (3, 'Nhân viên kinh doanh B2B', 'HYBRID', 'FULL_TIME', 12000000, 22000000, 'SALES_STAFF', '["SALES","COMMUNICATION"]', 'Tìm khách hàng doanh nghiệp, chuẩn bị báo giá và chăm sóc hợp đồng.'),
          (4, 'Telesales khách hàng mới', 'ONSITE', 'FULL_TIME', 8000000, 16000000, 'SALES_STAFF', '["SALES","COMMUNICATION"]', 'Tư vấn qua điện thoại và cập nhật kết quả chăm sóc khách hàng.'),
          (5, 'Chuyên viên chăm sóc khách hàng online', 'REMOTE', 'FULL_TIME', 9000000, 14000000, 'CUSTOMER_SERVICE', '["CUSTOMER_SERVICE","COMMUNICATION"]', 'Tiếp nhận yêu cầu qua chat, email và xử lý phản hồi đúng hạn.'),
          (6, 'Nhân viên hỗ trợ khách hàng ca tối', 'REMOTE', 'PART_TIME', 6000000, 10000000, 'CUSTOMER_SERVICE', '["CUSTOMER_SERVICE","COMMUNICATION"]', 'Hỗ trợ khách hàng trên kênh trực tuyến theo ca tối.'),
          (7, 'Trưởng nhóm chăm sóc khách hàng', 'ONSITE', 'FULL_TIME', 15000000, 23000000, 'CUSTOMER_SERVICE', '["CUSTOMER_SERVICE","COMMUNICATION"]', 'Phân công ca trực, theo dõi chất lượng dịch vụ và huấn luyện nhóm.'),
          (8, 'Nhân viên xử lý đơn hàng', 'ONSITE', 'FULL_TIME', 8000000, 12000000, NULL, '["COMMUNICATION"]', 'Kiểm tra đơn, phối hợp kho và cập nhật tiến độ giao hàng.'),
          (9, 'Điều phối giao nhận', 'ONSITE', 'FULL_TIME', 10000000, 15000000, NULL, '["COMMUNICATION"]', 'Điều phối tuyến giao, xử lý phát sinh và theo dõi hiệu suất.'),
          (10, 'Nhân viên kho vận', 'ONSITE', 'FULL_TIME', 8000000, 12000000, NULL, '[]', 'Kiểm đếm hàng hóa, chuẩn bị xuất nhập và đối soát tồn kho.'),
          (11, 'Nhân viên vận hành sàn thương mại điện tử', 'HYBRID', 'FULL_TIME', 10000000, 16000000, NULL, '["SALES","COMMUNICATION"]', 'Đăng sản phẩm, theo dõi chương trình bán hàng và xử lý đơn.'),
          (12, 'Chuyên viên nội dung mạng xã hội', 'HYBRID', 'FULL_TIME', 10000000, 17000000, NULL, '["COMMUNICATION"]', 'Lên kế hoạch nội dung và phối hợp thiết kế cho các kênh mạng xã hội.'),
          (13, 'Nhân viên marketing thực tập', 'HYBRID', 'INTERNSHIP', 4000000, 7000000, NULL, '["COMMUNICATION"]', 'Hỗ trợ viết nội dung, tổng hợp báo cáo và triển khai chiến dịch.'),
          (14, 'Thiết kế đồ họa', 'HYBRID', 'FULL_TIME', 11000000, 18000000, NULL, '[]', 'Thiết kế ấn phẩm truyền thông, hình ảnh sản phẩm và banner.'),
          (15, 'Nhân viên hành chính nhân sự', 'ONSITE', 'FULL_TIME', 9000000, 14000000, NULL, '["COMMUNICATION"]', 'Quản lý hồ sơ, hỗ trợ tuyển dụng và theo dõi lịch làm việc.'),
          (16, 'Nhân viên kế toán nội bộ', 'ONSITE', 'FULL_TIME', 10000000, 16000000, NULL, '[]', 'Theo dõi chứng từ, đối chiếu công nợ và lập báo cáo nội bộ.'),
          (17, 'Chuyên viên phân tích dữ liệu kinh doanh', 'HYBRID', 'FULL_TIME', 14000000, 24000000, NULL, '[]', 'Tổng hợp dữ liệu bán hàng, xây dựng báo cáo và đề xuất cải tiến.'),
          (18, 'Lập trình viên Java backend', 'HYBRID', 'FULL_TIME', 16000000, 28000000, NULL, '[]', 'Phát triển API, tối ưu truy vấn và phối hợp kiểm thử tính năng.'),
          (19, 'Kiểm thử phần mềm', 'HYBRID', 'FULL_TIME', 12000000, 20000000, NULL, '[]', 'Viết kịch bản kiểm thử, ghi nhận lỗi và xác nhận bản sửa.'),
          (20, 'Nhân viên hỗ trợ kỹ thuật', 'ONSITE', 'FULL_TIME', 10000000, 17000000, 'CUSTOMER_SERVICE', '["CUSTOMER_SERVICE","COMMUNICATION"]', 'Tiếp nhận sự cố, hướng dẫn người dùng và theo dõi xử lý.')
        ) AS jobs(n, title, work_type, job_type, min_salary, max_salary, position_code, skills, description)
    LOOP
        INSERT INTO employer_post_salaries
            (min_amount, max_amount, currency, period, salary_mode, salary_target,
             created_by, created_at, last_modified_by, last_modified_at)
        VALUES (job.min_salary, job.max_salary, 'VND', 'MONTH', 'RANGE', 'PERSON',
                marker, now(), marker, now()) RETURNING id INTO salary_id;

        INSERT INTO employer_posts
            (employer_id, company_id, title, work_type, job_type, description, salary_id,
             positions, min_experience, max_experience, experience_level_code,
             skill_codes, benefit_codes, job_position_code, status,
             created_by, created_at, last_modified_by, last_modified_at)
        VALUES (employer_id, company_id, '[DEMO] ' || job.title, job.work_type, job.job_type,
                job.description || E'\n\nYêu cầu: thái độ làm việc tích cực, phối hợp nhóm và chủ động học hỏi. Quyền lợi: đào tạo, phụ cấp và môi trường làm việc thân thiện.',
                salary_id, 2 + (job.n % 4), CASE WHEN job.n IN (13, 14) THEN 0 ELSE 1 END,
                CASE WHEN job.n IN (7, 17, 18) THEN 5 ELSE 3 END,
                CASE WHEN job.n IN (13, 14) THEN 'ENTRY' ELSE 'EXPERIENCED' END,
                job.skills, '["MEAL_ALLOWANCE","INSURANCE"]', job.position_code, 'DRAFT',
                marker, now() - interval '20 days' + job.n * interval '4 hours', marker, now())
        RETURNING id INTO post_id;
    END LOOP;

    FOR candidate_number IN 1..40 LOOP
        full_name := surnames[((candidate_number - 1) % 10) + 1] || ' ' ||
                     middles[((candidate_number - 1) % 4) + 1] || ' ' ||
                     given_names[((candidate_number - 1) % 20) + 1];
        candidate_email := 'demo.candidate.20261021.' || lpad(candidate_number::text, 3, '0') || '@example.invalid';
        candidate_phone := '000000' || lpad(candidate_number::text, 4, '0');
        headline := (ARRAY['Nhân viên kinh doanh', 'Chăm sóc khách hàng',
                           'Vận hành và logistics', 'Marketing và công nghệ'])[((candidate_number - 1) % 4) + 1];
        cv_html := '<article><h1>' || full_name || '</h1><p>' || headline || '</p>' ||
                   '<p>Email: ' || candidate_email || ' · Điện thoại: ' || candidate_phone || '</p>' ||
                   '<h2>Giới thiệu</h2><p>Ứng viên demo có kinh nghiệm phối hợp nhóm, chăm sóc khách hàng và hoàn thành công việc đúng hạn.</p>' ||
                   '<h2>Kinh nghiệm</h2><p>Nhân viên tại Công ty Mẫu (2023–2025)</p>' ||
                   '<h2>Học vấn</h2><p>Cao đẳng/Đại học Mẫu</p></article>';

        INSERT INTO users
            (email, password, full_name, role, active, email_verified,
             created_by, created_at, last_modified_by, last_modified_at)
        VALUES (candidate_email, NULL, full_name, 'JOB_SEEKER', false, false,
                marker, now() - interval '30 days', marker, now())
        RETURNING id INTO candidate_id;

        INSERT INTO resumes
            (user_id, title, is_primary, template_revision_id, html, full_name,
             headline, email, phone, location_text, summary,
             created_by, created_at, last_modified_by, last_modified_at)
        VALUES (candidate_id, 'CV demo - ' || headline, true, template_revision_id,
                cv_html, full_name, headline, candidate_email, candidate_phone,
                'TP. Hồ Chí Minh', 'Có kinh nghiệm thực tế, giao tiếp tốt và chủ động học hỏi.',
                marker, now() - interval '28 days', marker, now())
        RETURNING id INTO resume_id;

        INSERT INTO resume_experiences
            (resume_id, company_name, position, start_date, start_precision, end_date,
             end_precision, is_current, description, created_by, created_at, last_modified_by, last_modified_at)
        VALUES (resume_id, 'Công ty Mẫu', headline, DATE '2023-01-01', 'YEAR', DATE '2025-01-01',
                'YEAR', false, 'Phối hợp nhóm, xử lý yêu cầu và theo dõi kết quả công việc.',
                marker, now(), marker, now());
        INSERT INTO resume_educations
            (resume_id, school_name, major, degree_name, start_date, start_precision,
             end_date, end_precision, is_current, created_by, created_at, last_modified_by, last_modified_at)
        VALUES (resume_id, 'Trường Cao đẳng/Đại học Mẫu', 'Quản trị kinh doanh', 'Cử nhân',
                DATE '2019-01-01', 'YEAR', DATE '2023-01-01', 'YEAR', false,
                marker, now(), marker, now());
        INSERT INTO resume_skills
            (resume_id, name, created_by, created_at, last_modified_by, last_modified_at)
        VALUES (resume_id, 'Giao tiếp', marker, now(), marker, now()),
               (resume_id, 'Làm việc nhóm', marker, now(), marker, now()),
               (resume_id, 'Tin học văn phòng', marker, now(), marker, now());
    END LOOP;

    FOR post_row IN
        SELECT p.id, p.title FROM employer_posts p
        WHERE p.employer_id = employer_id AND p.company_id = company_id
          AND NOT p.is_deleted AND p.title LIKE '[DEMO] %'
        ORDER BY p.id
    LOOP
        post_number := post_number + 1;
        FOR slot IN 1..5 LOOP
            candidate_number := ((post_number * 7 + slot * 13) % 40) + 1;
            candidate_email := 'demo.candidate.20261021.' || lpad(candidate_number::text, 3, '0') || '@example.invalid';
            SELECT u.id, u.full_name, r.id, r.html, r.headline, r.phone
            INTO candidate_id, full_name, resume_id, cv_html, headline, candidate_phone
            FROM users u JOIN resumes r ON r.user_id = u.id AND r.is_primary AND NOT r.is_deleted
            WHERE u.email = candidate_email AND u.role = 'JOB_SEEKER' AND u.created_by = marker;
            app_status := CASE slot WHEN 1 THEN 'APPLIED' WHEN 2 THEN 'REVIEWING'
                                    WHEN 3 THEN 'APPLIED' WHEN 4 THEN 'REJECTED'
                                    ELSE 'REVIEWING' END;
            app_time := now() - ((post_number + slot) % 14 + 1) * interval '1 day'
                       + slot * interval '25 minutes';
            snapshot := jsonb_build_object(
                'schemaVersion', 1, 'templateRevisionId', template_revision_id, 'html', cv_html,
                'profile', jsonb_build_object('fullName', full_name, 'headline', headline,
                    'email', candidate_email, 'phone', candidate_phone,
                    'locationText', 'TP. Hồ Chí Minh',
                    'summary', 'Có kinh nghiệm thực tế, giao tiếp tốt và chủ động học hỏi.'),
                'links', '[]'::jsonb, 'projects', '[]'::jsonb, 'certificates', '[]'::jsonb,
                'languages', '[]'::jsonb, 'sectionItems', '[]'::jsonb,
                'experiences', (SELECT jsonb_agg(jsonb_build_object('id', e.id,
                    'companyName', e.company_name, 'position', e.position,
                    'startDate', '2023', 'endDate', '2025', 'current', false,
                    'description', e.description)) FROM resume_experiences e WHERE e.resume_id = resume_id),
                'educations', (SELECT jsonb_agg(jsonb_build_object('id', e.id,
                    'schoolName', e.school_name, 'major', e.major, 'degreeName', e.degree_name,
                    'startDate', '2019', 'endDate', '2023', 'current', false))
                    FROM resume_educations e WHERE e.resume_id = resume_id),
                'skills', (SELECT jsonb_agg(jsonb_build_object('id', s.id, 'name', s.name) ORDER BY s.id)
                    FROM resume_skills s WHERE s.resume_id = resume_id));

            INSERT INTO applications
                (post_id, candidate_id, resume_source, resume_id, resume_snapshot,
                 full_name, email, phone, cover_letter, status, status_changed_at,
                 employer_viewed_at, rejection_reason_code, rejection_note,
                 created_by, created_at, last_modified_by, last_modified_at)
            VALUES (post_row.id, candidate_id, 'BUILDER', resume_id, snapshot,
                    full_name, candidate_email, candidate_phone,
                    'Tôi quan tâm vị trí ' || replace(post_row.title, '[DEMO] ', '') ||
                    ' và mong được trao đổi thêm về công việc. (Hồ sơ demo)',
                    app_status,
                    CASE WHEN app_status = 'APPLIED' THEN app_time ELSE app_time + interval '1 day' END,
                    CASE WHEN app_status = 'APPLIED' THEN NULL ELSE app_time + interval '1 day' END,
                    CASE WHEN app_status = 'REJECTED' THEN 'SKILLS_NOT_MATCH' ELSE NULL END,
                    CASE WHEN app_status = 'REJECTED' THEN 'Kỹ năng hiện tại chưa phù hợp với vị trí demo.' ELSE NULL END,
                    marker, app_time, marker, now())
            RETURNING id INTO application_id;

            INSERT INTO application_status_histories
                (application_id, action, to_status, actor_type, actor_user_id,
                 created_by, created_at, last_modified_by, last_modified_at)
            VALUES (application_id, 'SUBMITTED', 'APPLIED', 'CANDIDATE', candidate_id,
                    marker, app_time, marker, app_time);
            IF app_status <> 'APPLIED' THEN
                INSERT INTO application_status_histories
                    (application_id, action, from_status, to_status, actor_type,
                     created_by, created_at, last_modified_by, last_modified_at)
                VALUES (application_id, 'STATUS_CHANGED', 'APPLIED', 'REVIEWING', 'SYSTEM',
                        marker, app_time + interval '12 hours', marker, app_time + interval '12 hours');
            END IF;
            IF app_status = 'REJECTED' THEN
                INSERT INTO application_status_histories
                    (application_id, action, from_status, to_status, actor_type, actor_user_id,
                     reason_code, note, created_by, created_at, last_modified_by, last_modified_at)
                VALUES (application_id, 'STATUS_CHANGED', 'REVIEWING', 'REJECTED', 'EMPLOYER', employer_id,
                        'SKILLS_NOT_MATCH', 'Kỹ năng hiện tại chưa phù hợp với vị trí demo.',
                        marker, app_time + interval '1 day', marker, app_time + interval '1 day');
            END IF;
        END LOOP;
    END LOOP;

    RAISE NOTICE 'Created 20 posts, 40 candidates with CVs, and % applications', post_number * 5;
END;
$seed$;

COMMIT;
