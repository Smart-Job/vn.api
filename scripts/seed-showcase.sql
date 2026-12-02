-- Fictional, login-ready showcase data for an isolated Smart Job database.
-- Requires all Liquibase migrations through 0053 and an explicit session opt-in.
-- Run with: psql -v ON_ERROR_STOP=1 -c "SET smartjob.showcase_seed = 'enabled'" -f scripts/seed-showcase.sql
-- The opt-in must be set in the SAME psql invocation/connection.
BEGIN;

DO $seed$
#variable_conflict use_variable
DECLARE
    marker constant text := 'showcase-seed:v1';
    old_marker constant text := 'demo-seed:hungph712004:20261021';
    demo_password_hash constant text := '$2a$10$Qn5.rxxlcXP6rUqUnXwdMe8rcTaxZwJYyiaYHR8xP0/qbLckNL5qS';
    employer record;
    job record;
    candidate_number integer;
    slot integer;
    employer_id bigint;
    company_id bigint;
    address_id bigint;
    post_id bigint;
    candidate_id bigint;
    resume_id bigint;
    application_id bigint;
    template_revision_id bigint;
    post_number integer := 0;
    full_name text;
    candidate_email text;
    candidate_phone text;
    headline text;
    summary_text text;
    school_name text;
    major_name text;
    experience_company text;
    experience_description text;
    skill_names text[];
    location_text text;
    cv_html text;
    cv_content jsonb;
    snapshot jsonb;
    app_status text;
    posted_at timestamptz;
    app_time timestamptz;
    names text[] := ARRAY[
      'Nguyễn Minh Anh','Trần Gia Bảo','Lê Hoàng Duy','Phạm Ngọc Hà',
      'Võ Thanh Hương','Đặng Quốc Khánh','Bùi Thảo Linh','Hoàng Đức Long',
      'Phan Nhật Minh','Nguyễn Khánh Ngân','Trần Anh Phúc','Lê Thu Quỳnh',
      'Huỳnh Minh Sơn','Phạm Bảo Trang','Đỗ Hải Vân','Vũ Thành Đạt',
      'Nguyễn Hồng Nhung','Trịnh Gia Huy','Lâm Phương Thảo','Mai Tuấn Kiệt',
      'Đinh Thanh Tâm','Trần Ngọc Vy','Lê Quang Huy','Phạm Minh Châu'];
BEGIN
    IF current_setting('smartjob.showcase_seed', true) IS DISTINCT FROM 'enabled' THEN
        RAISE EXCEPTION 'Showcase seed needs an explicit session opt-in; see scripts/seed-showcase.sql';
    END IF;
    IF to_regclass('public.post_recruitment_rounds') IS NULL
       OR to_regclass('public.resume_child_item_id_seq') IS NULL
       OR NOT EXISTS (SELECT 1 FROM information_schema.columns
                      WHERE table_schema = 'public' AND table_name = 'employer_posts'
                        AND column_name = 'salary_min_amount') THEN
        RAISE EXCEPTION 'Run Liquibase through migration 0053 before seeding';
    END IF;

    -- Keep real applicants' history on old posts, but remove those posts from public search.
    -- Stop only if an old synthetic candidate applied to a different, non-demo post.
    IF EXISTS (
        SELECT 1 FROM applications a
        WHERE a.created_by IS DISTINCT FROM old_marker
          AND a.candidate_id IN (SELECT id FROM users WHERE created_by = old_marker)
          AND a.post_id NOT IN (SELECT id FROM employer_posts WHERE created_by = old_marker)
    ) THEN
        RAISE EXCEPTION 'An old synthetic candidate applied to another post; inspect before cleanup';
    END IF;
    UPDATE applications SET is_deleted = true, last_modified_by = marker, last_modified_at = now()
      WHERE created_by = old_marker AND NOT is_deleted;
    UPDATE employer_posts SET status = 'CLOSED',
        last_modified_by = marker, last_modified_at = now()
      WHERE created_by = old_marker AND NOT is_deleted AND status <> 'CLOSED';
    UPDATE employer_posts p SET is_deleted = true,
        last_modified_by = marker, last_modified_at = now()
      WHERE p.created_by = old_marker AND NOT p.is_deleted
        AND NOT EXISTS (SELECT 1 FROM applications a
                        WHERE a.post_id = p.id AND NOT a.is_deleted
                          AND a.created_by IS DISTINCT FROM old_marker);
    UPDATE resumes SET is_deleted = true, last_modified_by = marker, last_modified_at = now()
      WHERE created_by = old_marker AND NOT is_deleted;
    UPDATE users SET is_deleted = true, active = false,
        last_modified_by = marker, last_modified_at = now()
      WHERE created_by = old_marker AND NOT is_deleted;

    -- Retire public QA/payment fixtures while preserving applications and employer accounts.
    UPDATE employer_posts p SET status = 'CLOSED',
        last_modified_by = marker, last_modified_at = now()
      WHERE p.status = 'ACTIVE' AND NOT p.is_deleted
        AND (p.created_by = 'mock.employer@smartjob.local'
             OR EXISTS (SELECT 1 FROM companies c WHERE c.id = p.company_id
                        AND c.created_by = 'System'
                        AND c.name = 'Công ty TNHH SmartJob Demo - DỮ LIỆU THỬ NGHIỆM'));
    UPDATE post_recruitment_rounds r SET closed_at = now(), close_reason = 'MANUAL'
      FROM employer_posts p
      WHERE r.post_id = p.id AND r.closed_at IS NULL AND p.status = 'CLOSED'
        AND (p.created_by = old_marker OR p.created_by = 'mock.employer@smartjob.local'
             OR EXISTS (SELECT 1 FROM companies c WHERE c.id = p.company_id
                        AND c.created_by = 'System'
                        AND c.name = 'Công ty TNHH SmartJob Demo - DỮ LIỆU THỬ NGHIỆM'));
    UPDATE companies SET verification_status = 'NOT_SUBMITTED',
        last_modified_by = marker, last_modified_at = now()
      WHERE created_by = 'System' AND verification_status = 'VERIFIED'
        AND name = 'Công ty TNHH SmartJob Demo - DỮ LIỆU THỬ NGHIỆM';

    IF EXISTS (SELECT 1 FROM users WHERE created_by = marker) THEN
        RAISE NOTICE 'Showcase data already exists; no new rows added';
        RETURN;
    END IF;
    IF EXISTS (SELECT 1 FROM users WHERE email LIKE '%@demo.smartjob.invalid') THEN
        RAISE EXCEPTION 'Showcase email namespace is occupied by other data';
    END IF;

    SELECT r.id INTO template_revision_id
    FROM resume_templates t JOIN resume_template_revisions r ON r.id = t.current_revision_id
    WHERE t.active AND NOT t.is_deleted ORDER BY t.id LIMIT 1;
    IF template_revision_id IS NULL THEN
        RAISE EXCEPTION 'Seed at least one active resume template first';
    END IF;

    FOR employer IN
        SELECT * FROM (VALUES
          (1, 'maycham', 'Nguyễn Phương Lan', 'Mây Chạm Digital', 'MARKETING_ADVERTISING', 79, 'TP. Hồ Chí Minh',
           '18 Nguyễn Đình Chiểu, Quận 1', 'Nhóm sáng tạo nội dung và thương hiệu cho doanh nghiệp bán lẻ. Các dự án được làm theo nhóm nhỏ, trao đổi trực tiếp với khách hàng.',
           'Giờ làm linh hoạt, ngân sách học tập hằng quý và bảo hiểm theo quy định.'),
          (2, 'songxanh', 'Trần Minh Khoa', 'Sông Xanh Tech', 'IT_SOFTWARE', 1, 'Hà Nội',
           '62 Duy Tân, Cầu Giấy', 'Đội ngũ phát triển sản phẩm quản lý vận hành cho doanh nghiệp vừa và nhỏ. Ưu tiên mã dễ bảo trì và chia sẻ kiến thức trong nhóm.',
           'Hybrid 2 ngày mỗi tuần, thiết bị làm việc và đánh giá năng lực định kỳ.'),
          (3, 'nepretail', 'Lê Thảo My', 'Nếp Retail', 'ECOMMERCE', 79, 'TP. Hồ Chí Minh',
           '120 Nguyễn Trãi, Quận 5', 'Thương hiệu hàng gia dụng bán qua cửa hàng và kênh trực tuyến. Tập trung trải nghiệm mua sắm rõ ràng, giao hàng đúng hẹn.',
           'Thưởng theo kết quả, giảm giá sản phẩm cho nhân viên và đào tạo nội bộ.'),
          (4, 'bacnam', 'Phạm Quốc Hưng', 'Bắc Nam Fulfillment', 'LOGISTICS', 31, 'Hải Phòng',
           '27 Lê Hồng Phong, Ngô Quyền', 'Đơn vị vận hành kho và giao nhận cho các cửa hàng trực tuyến. Quy trình được số hóa để đội kho, điều phối và chăm sóc khách hàng phối hợp nhanh.',
           'Phụ cấp ca làm, bữa ăn giữa ca và bảo hiểm theo quy định.'),
          (5, 'anphuc', 'Hoàng Thu Giang', 'An Phúc Learning', 'EDUCATION_TRAINING', 48, 'Đà Nẵng',
           '85 Nguyễn Văn Linh, Hải Châu', 'Trung tâm xây dựng khóa học kỹ năng số cho người đi làm. Nội dung được thử nghiệm với học viên và cập nhật sau mỗi khóa.',
           'Ngân sách học tập, lịch làm việc rõ ràng và tham gia miễn phí các khóa học.'),
          (6, 'huongsac', 'Vũ Ngọc Hạnh', 'Hương Sắc Care', 'RETAIL', 92, 'Cần Thơ',
           '44 Mậu Thân, Ninh Kiều', 'Chuỗi cửa hàng chăm sóc cá nhân chú trọng tư vấn đúng nhu cầu và dịch vụ sau bán. Đội cửa hàng được đào tạo về sản phẩm mỗi tháng.',
           'Thưởng doanh số minh bạch, phụ cấp bữa ăn và lộ trình lên quản lý cửa hàng.')
        ) AS x(n, slug, owner_name, company_name, sector, province_code, city_name,
               street_address, company_description, benefits)
    LOOP
        INSERT INTO users (email, password, full_name, role, active, email_verified,
                           created_by, created_at, last_modified_by, last_modified_at)
        VALUES ('employer.' || employer.slug || '@demo.smartjob.invalid', demo_password_hash,
                employer.owner_name, 'EMPLOYER', true, true,
                marker, now() - interval '60 days', marker, now())
        RETURNING id INTO employer_id;

        INSERT INTO addresses (province_code, detail_address,
                               created_by, created_at, last_modified_by, last_modified_at)
        VALUES (employer.province_code, employer.street_address,
                marker, now() - interval '60 days', marker, now())
        RETURNING id INTO address_id;

        INSERT INTO companies (owner_user_id, company_type, name, trade_name,
                               trade_name_same_as_registered_name, no_website,
                               activity_field_codes, main_activity_code, market, target_customers,
                               address_id, logo_url, no_logo, description, employee_benefits,
                               verification_status, image_urls,
                               created_by, created_at, last_modified_by, last_modified_at)
        VALUES (employer_id, 'LIMITED_LIABILITY_COMPANY', employer.company_name, employer.company_name,
                true, true, jsonb_build_array(employer.sector)::text, employer.sector,
                'Việt Nam', 'Khách hàng cá nhân và doanh nghiệp', address_id,
                '/showcase/logos/' || employer.slug || '.svg', false,
                employer.company_description, employer.benefits, 'VERIFIED',
                jsonb_build_array('/showcase/covers/' || employer.slug || '.svg'),
                marker, now() - interval '60 days', marker, now())
        RETURNING id INTO company_id;

        FOR job IN
            SELECT * FROM (VALUES
              (1, 1, 'Chuyên viên nội dung thương hiệu', 'HYBRID', 'FULL_TIME', 12000000, 19000000, 1, '[]',
               'Lên kế hoạch nội dung tháng, viết bài cho mạng xã hội và làm việc với thiết kế để hoàn thiện ấn phẩm.',
               'Viết tiếng Việt tốt, biết đọc số liệu tương tác và có ít nhất một năm kinh nghiệm nội dung.'),
              (2, 1, 'Thiết kế đồ họa social', 'HYBRID', 'FULL_TIME', 13000000, 21000000, 1, '[]',
               'Thiết kế bộ hình cho chiến dịch, chỉnh sửa theo phản hồi và quản lý thư viện tài nguyên thương hiệu.',
               'Sử dụng thành thạo Figma hoặc Adobe, có portfolio và chủ động trình bày ý tưởng.'),
              (3, 1, 'Account Executive', 'ONSITE', 'FULL_TIME', 11000000, 18000000, 1, '["COMMUNICATION"]',
               'Tiếp nhận yêu cầu khách hàng, lập lịch triển khai và theo dõi chất lượng bàn giao từng hạng mục.',
               'Giao tiếp rõ ràng, có kinh nghiệm quản lý tiến độ và xử lý thay đổi yêu cầu.'),
              (4, 2, 'Lập trình viên Java Backend', 'HYBRID', 'FULL_TIME', 18000000, 32000000, 2, '[]',
               'Xây dựng API Spring Boot, tối ưu truy vấn PostgreSQL và tham gia review mã nguồn hàng tuần.',
               'Có kinh nghiệm Java, SQL và thiết kế API; hiểu kiểm thử tự động là lợi thế.'),
              (5, 2, 'Frontend Developer React', 'HYBRID', 'FULL_TIME', 16000000, 28000000, 2, '[]',
               'Phát triển giao diện quản trị, kết nối API và cải thiện tốc độ tải trên thiết bị di động.',
               'Có kinh nghiệm React, TypeScript và chú ý đến khả năng sử dụng của giao diện.'),
              (6, 2, 'QA Engineer', 'HYBRID', 'FULL_TIME', 14000000, 23000000, 1, '[]',
               'Thiết kế kịch bản kiểm thử, xác nhận lỗi và phối hợp với nhóm sản phẩm trước mỗi đợt phát hành.',
               'Nắm quy trình kiểm thử web, biết viết truy vấn SQL và mô tả lỗi mạch lạc.'),
              (7, 3, 'Chuyên viên vận hành sàn thương mại điện tử', 'ONSITE', 'FULL_TIME', 10000000, 16000000, 1, '["SALES"]',
               'Quản lý danh mục sản phẩm, theo dõi đơn và phối hợp triển khai chương trình trên các sàn.',
               'Có kinh nghiệm vận hành gian hàng, sử dụng bảng tính tốt và đọc được báo cáo bán hàng.'),
              (8, 3, 'Nhân viên bán hàng cửa hàng', 'ONSITE', 'FULL_TIME', 8000000, 13000000, 0, '["SALES","COMMUNICATION"]',
               'Tư vấn sản phẩm, sắp xếp trưng bày và ghi nhận phản hồi của khách sau khi mua.',
               'Làm việc theo ca, thái độ phục vụ tốt và sẵn sàng học thông tin sản phẩm mới.'),
              (9, 3, 'Chuyên viên CRM', 'HYBRID', 'FULL_TIME', 12000000, 20000000, 1, '["CUSTOMER_SERVICE"]',
               'Phân nhóm khách hàng, chuẩn bị chiến dịch chăm sóc và đo hiệu quả quay lại mua hàng.',
               'Biết dùng công cụ CRM, có tư duy dữ liệu và viết thông điệp ngắn gọn.'),
              (10, 4, 'Điều phối vận tải', 'ONSITE', 'FULL_TIME', 11000000, 18000000, 1, '["COMMUNICATION"]',
               'Sắp xếp tuyến giao, cập nhật tiến độ cho khách hàng và xử lý phát sinh trong ngày.',
               'Có khả năng ưu tiên công việc, sử dụng bảng tính và phối hợp tốt với đội giao nhận.'),
              (11, 4, 'Giám sát kho', 'ONSITE', 'FULL_TIME', 14000000, 22000000, 2, '[]',
               'Phân ca, kiểm soát nhập xuất tồn và cải tiến quy trình kiểm đếm tại kho.',
               'Có kinh nghiệm quản lý nhóm kho, hiểu quy trình an toàn và đối soát số liệu.'),
              (12, 4, 'Nhân viên chăm sóc khách hàng logistics', 'ONSITE', 'FULL_TIME', 9000000, 15000000, 0, '["CUSTOMER_SERVICE","COMMUNICATION"]',
               'Theo dõi đơn vận chuyển, cập nhật trạng thái và hỗ trợ khách xử lý đơn chậm.',
               'Giao tiếp điềm tĩnh, nhập liệu chính xác và có thể làm việc theo ca.'),
              (13, 5, 'Chuyên viên thiết kế học liệu', 'HYBRID', 'FULL_TIME', 13000000, 21000000, 1, '[]',
               'Chuyển mục tiêu học tập thành bài học, bài thực hành và tài liệu hỗ trợ giảng viên.',
               'Có kinh nghiệm xây dựng nội dung đào tạo và biết thu thập phản hồi học viên.'),
              (14, 5, 'Điều phối lớp học', 'ONSITE', 'FULL_TIME', 9000000, 14000000, 0, '["COMMUNICATION"]',
               'Sắp lịch học, hỗ trợ giảng viên và theo dõi trải nghiệm học viên trong suốt khóa.',
               'Tổ chức công việc tốt, giao tiếp rõ ràng và sử dụng bảng tính thành thạo.'),
              (15, 5, 'Tư vấn khóa học', 'ONSITE', 'FULL_TIME', 9000000, 17000000, 0, '["SALES","COMMUNICATION"]',
               'Tìm hiểu mục tiêu học tập, gợi ý khóa phù hợp và đồng hành với học viên trước khai giảng.',
               'Biết lắng nghe, tư vấn có trách nhiệm và theo dõi thông tin khách hàng đầy đủ.'),
              (16, 6, 'Tư vấn viên chăm sóc cá nhân', 'ONSITE', 'FULL_TIME', 8000000, 14000000, 0, '["SALES","CUSTOMER_SERVICE"]',
               'Tư vấn cách dùng sản phẩm, giữ khu trưng bày gọn gàng và hỗ trợ khách sau bán.',
               'Yêu thích sản phẩm chăm sóc cá nhân, giao tiếp tốt và làm việc theo ca.'),
              (17, 6, 'Quản lý cửa hàng', 'ONSITE', 'FULL_TIME', 14000000, 22000000, 2, '["SALES","COMMUNICATION"]',
               'Quản lý ca làm, theo dõi doanh số và huấn luyện nhân viên tư vấn tại cửa hàng.',
               'Có kinh nghiệm quản lý bán lẻ, xử lý tình huống và đọc báo cáo vận hành.'),
              (18, 6, 'Nhân viên hỗ trợ khách hàng online', 'REMOTE', 'PART_TIME', 6000000, 10000000, 0, '["CUSTOMER_SERVICE","COMMUNICATION"]',
               'Trả lời tin nhắn, kiểm tra tình trạng đơn và ghi nhận các vấn đề cần chuyển bộ phận liên quan.',
               'Viết rõ ràng, phản hồi đúng giờ và có thể làm việc buổi tối.')
            ) AS j(n, company_no, title, work_type, job_type, min_salary, max_salary,
                   min_experience, skill_codes, duties, requirements)
            WHERE j.company_no = employer.n
        LOOP
            posted_at := now() - (((job.n * 3) % 9) + 2) * interval '1 day';
            INSERT INTO employer_posts
                (employer_id, company_id, location_id, title, work_type, job_type, description,
                 positions, min_experience, max_experience, experience_level_code,
                 skill_codes, benefit_codes, salary_min_amount, salary_max_amount,
                 salary_currency, salary_period, salary_mode, salary_target,
                 active_date, expire_date, paid_until, listing_priority, plan_code,
                 recruitment_round, status, created_by, created_at, last_modified_by, last_modified_at)
            VALUES (employer_id, company_id, address_id, job.title, job.work_type, job.job_type,
                    'Công việc: ' || job.duties || E'\n\nYêu cầu: ' || job.requirements ||
                    E'\n\nQuyền lợi: ' || employer.benefits,
                    2 + (job.n % 2), job.min_experience, job.min_experience + 3,
                    CASE WHEN job.min_experience = 0 THEN 'ENTRY' ELSE 'EXPERIENCED' END,
                    job.skill_codes, '["INSURANCE","MEAL_ALLOWANCE"]',
                    job.min_salary, job.max_salary, 'VND', 'MONTH', 'RANGE', 'PERSON',
                    posted_at, posted_at + interval '15 days', posted_at + interval '15 days',
                    0, 'FREE', 1, 'ACTIVE', marker, posted_at, marker, now())
            RETURNING id INTO post_id;
            UPDATE employer_posts SET salary_id = post_id WHERE id = post_id;
            INSERT INTO post_recruitment_rounds
                (post_id, round_number, opened_at, positions, legacy)
            VALUES (post_id, 1, posted_at, 2 + (job.n % 2), false);
            INSERT INTO post_publications
                (post_id, company_id, plan_code, visible_days, starts_at, ends_at,
                 created_by_user_id, created_at)
            VALUES (post_id, company_id, 'FREE', 15, posted_at, posted_at + interval '15 days',
                    employer_id, posted_at);
        END LOOP;
    END LOOP;

    FOR candidate_number IN 1..24 LOOP
        full_name := names[candidate_number];
        candidate_email := 'candidate.' || lpad(candidate_number::text, 2, '0') || '@demo.smartjob.invalid';
        candidate_phone := '000000' || lpad(candidate_number::text, 4, '0');
        CASE ((candidate_number - 1) / 4)
          WHEN 0 THEN
            headline := (ARRAY['Content Marketing Specialist','Graphic Designer','Account Executive','Social Media Executive'])[((candidate_number - 1) % 4) + 1];
            summary_text := 'Có kinh nghiệm triển khai nội dung và phối hợp thiết kế cho các chiến dịch truyền thông. Quan tâm đến cách đo hiệu quả sau khi xuất bản.';
            school_name := 'Đại học Hoa Sen'; major_name := 'Marketing';
            experience_company := 'Studio Lá Nhỏ';
            experience_description := 'Lập lịch nội dung, làm việc với thiết kế và tổng hợp báo cáo chiến dịch.';
            skill_names := ARRAY['Viết nội dung','Lập kế hoạch','Giao tiếp khách hàng'];
          WHEN 1 THEN
            headline := (ARRAY['Java Backend Developer','React Developer','QA Engineer','Product Analyst'])[((candidate_number - 1) % 4) + 1];
            summary_text := 'Từng tham gia phát triển sản phẩm web theo nhóm nhỏ, chú trọng chất lượng bàn giao và khả năng bảo trì.';
            school_name := 'Đại học Công nghệ, ĐHQG Hà Nội'; major_name := 'Công nghệ thông tin';
            experience_company := 'Nền tảng Cánh Diều';
            experience_description := 'Xây dựng tính năng web, kiểm thử và xử lý lỗi theo phản hồi người dùng.';
            skill_names := ARRAY['SQL','Làm việc nhóm','Giải quyết vấn đề'];
          WHEN 2 THEN
            headline := (ARRAY['E-commerce Operations','Retail Sales Associate','CRM Executive','Customer Success Specialist'])[((candidate_number - 1) % 4) + 1];
            summary_text := 'Hiểu vận hành bán lẻ và chăm sóc khách hàng đa kênh, quen theo dõi đơn hàng và chỉ số bán hàng.';
            school_name := 'Đại học Kinh tế TP. Hồ Chí Minh'; major_name := 'Quản trị kinh doanh';
            experience_company := 'Cửa hàng Gốm Mộc';
            experience_description := 'Quản lý đơn hàng, cập nhật sản phẩm và hỗ trợ khách hàng sau bán.';
            skill_names := ARRAY['Bảng tính','CRM','Chăm sóc khách hàng'];
          WHEN 3 THEN
            headline := (ARRAY['Logistics Coordinator','Warehouse Supervisor','Customer Support','Inventory Specialist'])[((candidate_number - 1) % 4) + 1];
            summary_text := 'Có kinh nghiệm phối hợp kho và vận chuyển, xử lý phát sinh theo ca và đối soát dữ liệu đơn hàng.';
            school_name := 'Đại học Hàng hải Việt Nam'; major_name := 'Logistics và quản lý chuỗi cung ứng';
            experience_company := 'Kho vận Thịnh Lộc';
            experience_description := 'Theo dõi nhập xuất tồn và cập nhật tiến độ giao hàng cho bộ phận liên quan.';
            skill_names := ARRAY['Điều phối','Kiểm soát tồn kho','Bảng tính'];
          WHEN 4 THEN
            headline := (ARRAY['Learning Designer','Training Coordinator','Education Consultant','Course Operations'])[((candidate_number - 1) % 4) + 1];
            summary_text := 'Quan tâm đến trải nghiệm học tập thực tế, đã hỗ trợ tổ chức lớp và biên soạn tài liệu đào tạo.';
            school_name := 'Đại học Sư phạm Đà Nẵng'; major_name := 'Quản lý giáo dục';
            experience_company := 'Học viện Mở Lối';
            experience_description := 'Điều phối lịch học, tổng hợp phản hồi và cập nhật tài liệu cho giảng viên.';
            skill_names := ARRAY['Thiết kế học liệu','Tổ chức lớp','Giao tiếp'];
          ELSE
            headline := (ARRAY['Beauty Advisor','Store Supervisor','Online Customer Support','Retail Team Lead'])[((candidate_number - 1) % 4) + 1];
            summary_text := 'Có kinh nghiệm tư vấn sản phẩm chăm sóc cá nhân, hỗ trợ khách sau bán và làm việc theo mục tiêu cửa hàng.';
            school_name := 'Đại học Cần Thơ'; major_name := 'Quản trị kinh doanh';
            experience_company := 'Cửa hàng Hoa Nắng';
            experience_description := 'Tư vấn sản phẩm, sắp xếp quầy kệ và giải quyết phản hồi khách hàng.';
            skill_names := ARRAY['Tư vấn bán hàng','Chăm sóc khách hàng','Làm việc theo ca'];
        END CASE;
        location_text := (ARRAY['TP. Hồ Chí Minh','Hà Nội','TP. Hồ Chí Minh',
                                'Hải Phòng','Đà Nẵng','Cần Thơ'])[((candidate_number - 1) / 4) + 1];
        cv_html := '<div class="cv-page" data-cv-format="1"><h1>' || full_name ||
                   '</h1><p>' || headline || '</p><h2>Giới thiệu</h2><p>' || summary_text ||
                   '</p><h2>Kinh nghiệm</h2><p>' || experience_company || ': ' || experience_description ||
                   '</p><h2>Học vấn</h2><p>' || school_name || ' - ' || major_name || '</p></div>';
        cv_content := jsonb_build_object(
            'links', '[]'::jsonb,
            'experiences', jsonb_build_array(jsonb_build_object(
                'id', nextval('resume_child_item_id_seq'), 'companyName', experience_company,
                'position', headline, 'startDate', '2023-06', 'endDate', '2025-10',
                'current', false, 'description', experience_description)),
            'educations', jsonb_build_array(jsonb_build_object(
                'id', nextval('resume_child_item_id_seq'), 'schoolName', school_name,
                'major', major_name, 'degreeName', 'Cử nhân', 'startDate', '2019',
                'endDate', '2023', 'current', false)),
            'skills', (SELECT jsonb_agg(jsonb_build_object(
                'id', nextval('resume_child_item_id_seq'), 'name', skill_name))
                FROM unnest(skill_names) AS skill_name),
            'projects', '[]'::jsonb, 'certificates', '[]'::jsonb,
            'languages', '[]'::jsonb, 'sectionItems', '[]'::jsonb);

        INSERT INTO users (email, password, full_name, phone, role, active, email_verified,
                           created_by, created_at, last_modified_by, last_modified_at)
        VALUES (candidate_email, demo_password_hash, full_name, candidate_phone,
                'JOB_SEEKER', true, true, marker, now() - interval '40 days', marker, now())
        RETURNING id INTO candidate_id;
        INSERT INTO resumes
            (user_id, title, is_primary, template_revision_id, html, full_name, headline,
             email, phone, location_text, summary, content_json,
             created_by, created_at, last_modified_by, last_modified_at)
        VALUES (candidate_id, 'CV ' || headline, true, template_revision_id, cv_html,
                full_name, headline, candidate_email, candidate_phone, location_text,
                summary_text, cv_content, marker, now() - interval '35 days', marker, now())
        RETURNING id INTO resume_id;
    END LOOP;

    FOR job IN
        SELECT p.id, p.title, p.active_date, p.employer_id, p.company_id, c.address_id,
               row_number() OVER (ORDER BY c.id, p.id)::integer AS n
        FROM employer_posts p JOIN companies c ON c.id = p.company_id
        WHERE p.created_by = marker ORDER BY c.id, p.id
    LOOP
        post_number := post_number + 1;
        FOR slot IN 1..4 LOOP
            candidate_number := ((post_number - 1) / 3) * 4 + slot;
            candidate_email := 'candidate.' || lpad(candidate_number::text, 2, '0') || '@demo.smartjob.invalid';
            SELECT u.id, u.full_name, u.phone, r.id, r.headline, r.summary, r.html,
                   r.location_text, r.content_json
              INTO candidate_id, full_name, candidate_phone, resume_id, headline,
                   summary_text, cv_html, location_text, cv_content
            FROM users u JOIN resumes r ON r.user_id = u.id AND r.is_primary AND NOT r.is_deleted
            WHERE u.email = candidate_email AND u.role = 'JOB_SEEKER' AND u.created_by = marker;
            app_status := CASE slot WHEN 1 THEN 'APPLIED' WHEN 2 THEN 'REVIEWING'
                                    WHEN 3 THEN 'REJECTED' ELSE 'REVIEWING' END;
            app_time := LEAST(now() - interval '2 hours',
                              job.active_date + (slot + 1) * interval '1 day');
            snapshot := jsonb_build_object(
                'schemaVersion', 2, 'templateRevisionId', template_revision_id,
                'html', cv_html, 'resumeSource', 'BUILDER', 'sourceFileId', NULL,
                'profile', jsonb_build_object('fullName', full_name, 'headline', headline,
                    'avatarFileId', NULL, 'email', candidate_email, 'phone', candidate_phone,
                    'dateOfBirth', NULL, 'genderText', NULL, 'locationText', location_text,
                    'addressDetail', NULL, 'summary', summary_text),
                'links', cv_content->'links', 'experiences', cv_content->'experiences',
                'educations', cv_content->'educations', 'skills', cv_content->'skills',
                'projects', cv_content->'projects', 'certificates', cv_content->'certificates',
                'languages', cv_content->'languages', 'sectionItems', cv_content->'sectionItems');

            INSERT INTO applications
                (post_id, recruitment_round, candidate_id, resume_source, resume_id,
                 resume_snapshot, full_name, email, phone, cover_letter,
                 status, status_changed_at, employer_viewed_at,
                 rejection_reason_code, rejection_note,
                 created_by, created_at, last_modified_by, last_modified_at)
            VALUES (job.id, 1, candidate_id, 'BUILDER', resume_id, snapshot,
                    full_name, candidate_email, candidate_phone,
                    'Tôi quan tâm vị trí ' || job.title ||
                    ' vì kinh nghiệm của tôi phù hợp với công việc. Mong được trao đổi thêm về kế hoạch của nhóm.',
                    app_status, CASE WHEN app_status = 'APPLIED' THEN app_time
                                     ELSE LEAST(now(), app_time + interval '12 hours') END,
                    CASE WHEN app_status = 'APPLIED' THEN NULL
                         ELSE LEAST(now(), app_time + interval '6 hours') END,
                    CASE WHEN app_status = 'REJECTED' THEN 'SKILLS_NOT_MATCH' ELSE NULL END,
                    CASE WHEN app_status = 'REJECTED'
                         THEN 'Kinh nghiệm hiện tại chưa sát với yêu cầu của vị trí.' ELSE NULL END,
                    marker, app_time, marker, now())
            RETURNING id INTO application_id;
            INSERT INTO application_status_histories
                (application_id, action, to_status, actor_type, actor_user_id,
                 created_by, created_at, last_modified_by, last_modified_at)
            VALUES (application_id, 'SUBMITTED', 'APPLIED', 'CANDIDATE', candidate_id,
                    marker, app_time, marker, app_time);
            IF app_status <> 'APPLIED' THEN
                INSERT INTO application_status_histories
                    (application_id, action, from_status, to_status, actor_type, actor_user_id,
                     created_by, created_at, last_modified_by, last_modified_at)
                VALUES (application_id, 'STATUS_CHANGED', 'APPLIED', 'REVIEWING', 'EMPLOYER', job.employer_id,
                        marker, LEAST(now(), app_time + interval '6 hours'),
                        marker, LEAST(now(), app_time + interval '6 hours'));
            END IF;
            IF app_status = 'REJECTED' THEN
                INSERT INTO application_status_histories
                    (application_id, action, from_status, to_status, actor_type, actor_user_id,
                     reason_code, note, created_by, created_at, last_modified_by, last_modified_at)
                VALUES (application_id, 'STATUS_CHANGED', 'REVIEWING', 'REJECTED', 'EMPLOYER', job.employer_id,
                        'SKILLS_NOT_MATCH', 'Kinh nghiệm hiện tại chưa sát với yêu cầu của vị trí.',
                        marker, LEAST(now(), app_time + interval '12 hours'),
                        marker, LEAST(now(), app_time + interval '12 hours'));
            END IF;
        END LOOP;
    END LOOP;
    RAISE NOTICE 'Created 6 employers, 24 candidates, 18 active jobs and 72 applications';
END;
$seed$;

COMMIT;
