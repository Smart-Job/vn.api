-- Add 50 varied public jobs to the six existing fictional showcase employers.
-- Requires scripts/seed-showcase.sql and Liquibase through 0053.
-- Explicit opt-in: psql -X -v ON_ERROR_STOP=1 -d smart_job
--   -c "SET smartjob.showcase_jobs = 'enabled'" -f scripts/seed-showcase-jobs.sql
BEGIN;

DO $jobs$
#variable_conflict use_variable
DECLARE
    marker constant text := 'showcase-jobs:v2';
    job record;
    employer_id bigint;
    company_id bigint;
    address_id bigint;
    post_id bigint;
    benefits text;
    posted_at timestamptz;
    inserted_count integer := 0;
BEGIN
    IF current_setting('smartjob.showcase_jobs', true) IS DISTINCT FROM 'enabled' THEN
        RAISE EXCEPTION 'Explicit smartjob.showcase_jobs opt-in required';
    END IF;
    IF (SELECT count(*) FROM users WHERE created_by = 'showcase-seed:v1'
          AND role = 'EMPLOYER' AND active AND NOT is_deleted) <> 6 THEN
        RAISE EXCEPTION 'The six showcase employers are required';
    END IF;
    IF EXISTS (SELECT 1 FROM employer_posts WHERE created_by = marker) THEN
        IF (SELECT count(*) FROM employer_posts WHERE created_by = marker AND NOT is_deleted) <> 50 THEN
            RAISE EXCEPTION 'Partial showcase jobs seed exists; inspect it before rerunning';
        END IF;
        RAISE NOTICE '50 extra showcase jobs already exist; no rows added';
        RETURN;
    END IF;

    FOR job IN
        SELECT * FROM (VALUES
          (1, 'maycham', 'Chuyên viên SEO Content', 'SEO_SPECIALIST', 'HYBRID', 'FULL_TIME', 12000000, 20000000, 1, 2, 'DATA_ANALYSIS', 'BUSINESS_WRITING',
           'Nghiên cứu từ khóa, xây dựng cụm bài và cải thiện nội dung đang có theo dữ liệu tìm kiếm.', 'Có kinh nghiệm SEO on-page, viết bài rõ ràng và biết dùng Search Console.'),
          (2, 'maycham', 'Chuyên viên Performance Marketing', 'PERFORMANCE_MARKETING_SPECIALIST', 'HYBRID', 'FULL_TIME', 15000000, 25000000, 2, 1, 'DATA_ANALYSIS', 'EXCEL',
           'Lập ngân sách quảng cáo, thử nghiệm nhóm nội dung và báo cáo chi phí theo mục tiêu chiến dịch.', 'Đã trực tiếp vận hành Meta hoặc Google Ads và đọc được các chỉ số chuyển đổi.'),
          (3, 'maycham', 'Copywriter thương hiệu', 'COPYWRITER', 'HYBRID', 'FULL_TIME', 11000000, 18000000, 1, 2, 'CREATIVITY', 'BUSINESS_WRITING',
           'Viết thông điệp cho landing page, email và ấn phẩm truyền thông theo giọng điệu từng thương hiệu.', 'Có portfolio bài viết và khả năng chỉnh sửa theo phản hồi khách hàng.'),
          (4, 'maycham', 'Chuyên viên Social Media', 'SOCIAL_MEDIA_EXECUTIVE', 'HYBRID', 'FULL_TIME', 11000000, 17000000, 1, 2, 'CREATIVITY', 'COMMUNICATION',
           'Lên lịch đăng bài, phối hợp sản xuất ảnh và theo dõi phản hồi cộng đồng mỗi ngày.', 'Hiểu cách vận hành Facebook, TikTok và biết tổng hợp hiệu quả nội dung.'),
          (5, 'maycham', 'Biên tập video ngắn', 'VIDEO_EDITOR', 'ONSITE', 'FULL_TIME', 12000000, 20000000, 1, 1, 'CREATIVITY', 'TIME_MANAGEMENT',
           'Dựng video ngắn cho chiến dịch, thêm phụ đề và tối ưu nhịp dựng cho từng nền tảng.', 'Dùng tốt Premiere hoặc CapCut, có sản phẩm đã xuất bản để tham khảo.'),
          (6, 'maycham', 'Chuyên viên booking KOL/KOC', 'KOL_BOOKING_EXECUTIVE', 'HYBRID', 'FULL_TIME', 12000000, 18000000, 1, 2, 'NEGOTIATION', 'PLANNING',
           'Tìm đối tác phù hợp, thương lượng hạng mục hợp tác và theo dõi tiến độ nội dung.', 'Có kinh nghiệm làm việc với creator và quản lý chi phí chiến dịch.'),
          (7, 'maycham', 'Chuyên viên chiến lược thương hiệu', 'BRAND_EXECUTIVE', 'HYBRID', 'FULL_TIME', 18000000, 28000000, 3, 1, 'PLANNING', 'DATA_ANALYSIS',
           'Phân tích khách hàng, đề xuất định vị và xây dựng kế hoạch truyền thông theo quý.', 'Đã tham gia ít nhất hai dự án thương hiệu và trình bày đề xuất mạch lạc.'),
          (8, 'maycham', 'Điều phối dự án truyền thông', 'PROJECT_COORDINATOR', 'ONSITE', 'FULL_TIME', 11000000, 17000000, 1, 2, 'PLANNING', 'COMMUNICATION',
           'Theo dõi tiến độ giữa nhóm nội dung, thiết kế và khách hàng; tổng hợp việc cần xử lý mỗi tuần.', 'Tổ chức công việc tốt, cập nhật tình trạng dự án chính xác và đúng hạn.'),
          (9, 'maycham', 'Phân tích dữ liệu chiến dịch', 'MARKET_RESEARCH_ANALYST', 'HYBRID', 'FULL_TIME', 15000000, 24000000, 2, 1, 'DATA_ANALYSIS', 'EXCEL',
           'Xây dashboard chiến dịch, phân tích nhóm khách hàng và đề xuất cách cải thiện hiệu quả.', 'Dùng tốt bảng tính, biết SQL hoặc Looker Studio là lợi thế.'),

          (10, 'songxanh', 'Fullstack Developer Node.js', 'BACKEND_DEVELOPER', 'HYBRID', 'FULL_TIME', 20000000, 34000000, 2, 2, 'NODEJS', 'TYPESCRIPT',
           'Xây API và giao diện quản trị cho sản phẩm vận hành, tham gia review mã nguồn theo sprint.', 'Có kinh nghiệm Node.js, TypeScript và thiết kế API có kiểm thử.'),
          (11, 'songxanh', 'DevOps Engineer', 'DEVOPS_ENGINEER', 'HYBRID', 'FULL_TIME', 24000000, 38000000, 3, 1, 'DOCKER', 'AWS',
           'Duy trì pipeline triển khai, theo dõi hệ thống và cải thiện khả năng phục hồi dịch vụ.', 'Hiểu Docker, Linux, CI/CD và có kinh nghiệm xử lý sự cố production.'),
          (12, 'songxanh', 'Data Engineer', 'DATA_ENGINEER', 'HYBRID', 'FULL_TIME', 22000000, 36000000, 2, 2, 'PYTHON', 'POSTGRESQL',
           'Xây pipeline dữ liệu bán hàng, chuẩn hóa nguồn và cung cấp bảng tổng hợp cho sản phẩm.', 'Viết SQL tốt, dùng Python cho xử lý dữ liệu và hiểu chất lượng dữ liệu.'),
          (13, 'songxanh', 'Mobile Developer Flutter', 'MOBILE_DEVELOPER', 'HYBRID', 'FULL_TIME', 18000000, 30000000, 2, 2, 'FLUTTER', 'DART',
           'Phát triển ứng dụng theo dõi công việc trên iOS và Android, tối ưu trải nghiệm ngoại tuyến.', 'Có sản phẩm Flutter đã phát hành và quen tích hợp REST API.'),
          (14, 'songxanh', 'Thiết kế UI/UX sản phẩm SaaS', 'UI_UX_DESIGNER', 'HYBRID', 'FULL_TIME', 16000000, 27000000, 2, 1, 'CREATIVITY', 'PROBLEM_SOLVING',
           'Thiết kế luồng sử dụng, prototype và hệ thống thành phần cho màn hình quản trị.', 'Có portfolio Figma và biết kiểm chứng thiết kế với người dùng.'),
          (15, 'songxanh', 'Business Analyst sản phẩm', 'BUSINESS_ANALYST', 'HYBRID', 'FULL_TIME', 17000000, 28000000, 2, 2, 'ANALYTICAL_THINKING', 'SQL',
           'Làm rõ yêu cầu, viết user story và đối chiếu kết quả bàn giao với nhóm khách hàng.', 'Biết mô hình hóa quy trình và giao tiếp tốt với cả kỹ thuật lẫn nghiệp vụ.'),
          (16, 'songxanh', 'Product Owner', 'PRODUCT_OWNER', 'HYBRID', 'FULL_TIME', 28000000, 45000000, 4, 1, 'PLANNING', 'LEADERSHIP',
           'Ưu tiên backlog, xác định mục tiêu sprint và đo tác động của tính năng sau phát hành.', 'Có kinh nghiệm quản lý sản phẩm B2B và đưa ra quyết định dựa trên dữ liệu.'),
          (17, 'songxanh', 'Security Engineer', 'SECURITY_ENGINEER', 'HYBRID', 'FULL_TIME', 25000000, 40000000, 3, 1, 'LINUX', 'PROBLEM_SOLVING',
           'Rà soát cấu hình, hỗ trợ kiểm thử bảo mật và xây quy trình xử lý lỗ hổng.', 'Hiểu bảo mật ứng dụng web, quản lý secret và phân tích log hệ thống.'),
          (18, 'songxanh', 'Kỹ sư hỗ trợ kỹ thuật', 'IT_SUPPORT', 'ONSITE', 'FULL_TIME', 11000000, 18000000, 1, 2, 'COMMUNICATION', 'LINUX',
           'Tiếp nhận sự cố từ khách hàng doanh nghiệp, tái hiện lỗi và theo dõi đến khi khắc phục.', 'Biết đọc log, dùng SQL cơ bản và giải thích vấn đề kỹ thuật dễ hiểu.'),

          (19, 'nepretail', 'Giám sát cửa hàng gia dụng', 'STORE_MANAGER', 'ONSITE', 'FULL_TIME', 12000000, 19000000, 2, 2, 'LEADERSHIP', 'SALES',
           'Phân ca, theo dõi doanh số và hỗ trợ đội tư vấn xử lý tình huống tại cửa hàng.', 'Có kinh nghiệm bán lẻ và biết đào tạo nhân viên mới.'),
          (20, 'nepretail', 'Chuyên viên quảng cáo sàn', 'DIGITAL_MARKETING_SPECIALIST', 'HYBRID', 'FULL_TIME', 13000000, 21000000, 1, 2, 'DATA_ANALYSIS', 'EXCEL',
           'Tối ưu quảng cáo sản phẩm trên sàn, theo dõi ngân sách và tỷ lệ chuyển đổi.', 'Đã vận hành quảng cáo Shopee hoặc TikTok Shop và đọc báo cáo bán hàng.'),
          (21, 'nepretail', 'Nhân viên trưng bày sản phẩm', 'SALES_STAFF', 'ONSITE', 'FULL_TIME', 8000000, 13000000, 0, 3, 'CREATIVITY', 'TEAMWORK',
           'Sắp xếp khu trưng bày, kiểm tra nhãn giá và chuẩn bị hình ảnh cho chương trình khuyến mại.', 'Cẩn thận, có gu thẩm mỹ và phối hợp tốt với nhân viên cửa hàng.'),
          (22, 'nepretail', 'Chuyên viên kế hoạch tồn kho', 'LOGISTICS_EXECUTIVE', 'ONSITE', 'FULL_TIME', 11000000, 17000000, 1, 2, 'EXCEL', 'PLANNING',
           'Dự báo nhu cầu theo mùa, đề xuất bổ sung hàng và theo dõi tỷ lệ hết hàng.', 'Dùng Excel tốt và hiểu quy trình kho bán lẻ là lợi thế.'),
          (23, 'nepretail', 'Nhân viên quay chụp sản phẩm', 'VIDEOGRAPHER', 'ONSITE', 'FULL_TIME', 12000000, 19000000, 1, 1, 'CREATIVITY', 'ATTENTION_TO_DETAIL',
           'Chụp ảnh và quay video ngắn cho danh mục hàng gia dụng, quản lý thư viện hình ảnh.', 'Có portfolio sản phẩm và biết xử lý ánh sáng trong không gian nhỏ.'),
          (24, 'nepretail', 'Host livestream gia dụng', 'LIVESTREAM_HOST', 'ONSITE', 'PART_TIME', 6000000, 11000000, 0, 2, 'PRESENTATION', 'SALES',
           'Giới thiệu sản phẩm trong buổi phát trực tiếp, trả lời câu hỏi và phối hợp chốt đơn.', 'Nói rõ ràng trước máy quay, làm được ca tối và hiểu sản phẩm gia dụng.'),
          (25, 'nepretail', 'Chăm sóc khách hàng đa kênh', 'CUSTOMER_SERVICE', 'REMOTE', 'FULL_TIME', 9000000, 15000000, 0, 3, 'COMMUNICATION', 'PROBLEM_SOLVING',
           'Tiếp nhận yêu cầu từ chat, email và điện thoại; cập nhật tiến độ xử lý đơn.', 'Viết phản hồi rõ ràng, giữ thái độ điềm tĩnh khi xử lý khiếu nại.'),
          (26, 'nepretail', 'Chuyên viên mua hàng gia dụng', 'LOGISTICS_EXECUTIVE', 'HYBRID', 'FULL_TIME', 12000000, 20000000, 2, 1, 'NEGOTIATION', 'EXCEL',
           'Làm việc với nhà cung cấp, theo dõi giá nhập và lập kế hoạch giao hàng theo mùa.', 'Có kinh nghiệm mua hàng, đối chiếu báo giá và theo dõi hợp đồng.'),

          (27, 'bacnam', 'Nhân viên vận hành kho', 'WAREHOUSE_STAFF', 'ONSITE', 'FULL_TIME', 8000000, 13000000, 0, 4, 'ATTENTION_TO_DETAIL', 'TEAMWORK',
           'Nhận hàng, kiểm đếm, quét mã và chuẩn bị đơn xuất theo quy trình kho.', 'Có thể làm theo ca, cẩn thận với số liệu và tuân thủ an toàn lao động.'),
          (28, 'bacnam', 'Điều phối giao hàng chặng cuối', 'LOGISTICS_EXECUTIVE', 'ONSITE', 'FULL_TIME', 11000000, 18000000, 1, 2, 'PLANNING', 'COMMUNICATION',
           'Phân tuyến giao trong ngày, cập nhật đơn chậm và phối hợp đội giao nhận xử lý phát sinh.', 'Biết ưu tiên tuyến và giao tiếp tốt với tài xế, kho và khách hàng.'),
          (29, 'bacnam', 'Chuyên viên phân tích tuyến giao', 'DATA_ANALYST', 'HYBRID', 'FULL_TIME', 15000000, 24000000, 2, 1, 'DATA_ANALYSIS', 'EXCEL',
           'Phân tích thời gian giao, chi phí tuyến và đề xuất cải thiện năng suất.', 'Dùng bảng tính nâng cao, biết SQL và có tư duy tối ưu vận hành.'),
          (30, 'bacnam', 'Kiểm soát chất lượng kho', 'WAREHOUSE_STAFF', 'ONSITE', 'FULL_TIME', 11000000, 17000000, 1, 2, 'ATTENTION_TO_DETAIL', 'EXCEL',
           'Kiểm tra độ chính xác đơn, ghi nhận lỗi đóng gói và theo dõi hành động khắc phục.', 'Quen kiểm kê, viết báo cáo ngắn và làm việc theo checklist.'),
          (31, 'bacnam', 'Điều phối đội xe', 'LOGISTICS_EXECUTIVE', 'ONSITE', 'FULL_TIME', 12000000, 19000000, 2, 2, 'PLANNING', 'PROBLEM_SOLVING',
           'Lập lịch xe, theo dõi tải trọng và xử lý thay đổi lịch giao giữa các kho.', 'Có kinh nghiệm điều phối vận tải và sử dụng phần mềm theo dõi tuyến.'),
          (32, 'bacnam', 'Nhân viên chứng từ xuất nhập khẩu', 'IMPORT_EXPORT_DOCUMENTATION', 'ONSITE', 'FULL_TIME', 10000000, 16000000, 1, 2, 'EXCEL', 'ATTENTION_TO_DETAIL',
           'Chuẩn bị chứng từ, đối chiếu thông tin lô hàng và lưu hồ sơ theo từng chuyến.', 'Hiểu bộ chứng từ xuất nhập khẩu cơ bản và kiểm tra dữ liệu cẩn thận.'),
          (33, 'bacnam', 'Kinh doanh dịch vụ fulfillment', 'FREIGHT_FORWARDING_SALES', 'HYBRID', 'FULL_TIME', 13000000, 23000000, 2, 2, 'NEGOTIATION', 'COMMUNICATION',
           'Tìm khách hàng bán lẻ trực tuyến, khảo sát nhu cầu kho vận và chuẩn bị báo giá.', 'Có kinh nghiệm B2B logistics, theo dõi pipeline và làm việc theo chỉ tiêu.'),
          (34, 'bacnam', 'Hỗ trợ đối tác vận chuyển', 'CUSTOMER_SERVICE', 'ONSITE', 'FULL_TIME', 9000000, 15000000, 1, 2, 'COMMUNICATION', 'PROBLEM_SOLVING',
           'Tiếp nhận phản ánh từ đối tác giao hàng, xác minh trạng thái đơn và chuyển xử lý đúng nhóm.', 'Giao tiếp mạch lạc, nhập liệu nhanh và chịu được áp lực giờ cao điểm.'),

          (35, 'anphuc', 'Giảng viên kỹ năng số', 'CORPORATE_TRAINER', 'HYBRID', 'PART_TIME', 8000000, 16000000, 2, 2, 'PRESENTATION', 'COACHING',
           'Dạy lớp kỹ năng số theo giáo án, hướng dẫn bài thực hành và góp ý cho học viên.', 'Có kinh nghiệm giảng dạy người lớn và sử dụng công cụ làm việc trực tuyến.'),
          (36, 'anphuc', 'Thiết kế khóa học online', 'INSTRUCTIONAL_DESIGNER', 'HYBRID', 'FULL_TIME', 14000000, 22000000, 2, 2, 'CREATIVITY', 'PLANNING',
           'Chuyển mục tiêu đào tạo thành bài học, bài tập và tiêu chí đánh giá rõ ràng.', 'Đã thiết kế khóa học trực tuyến và biết thu thập phản hồi người học.'),
          (37, 'anphuc', 'Quản trị hệ thống LMS', 'IT_SUPPORT', 'ONSITE', 'FULL_TIME', 12000000, 20000000, 1, 1, 'PROBLEM_SOLVING', 'SQL',
           'Quản lý tài khoản học viên, hỗ trợ giảng viên và kiểm tra dữ liệu khóa học trên LMS.', 'Hiểu hệ thống học trực tuyến, biết truy vấn SQL cơ bản và xử lý sự cố.'),
          (38, 'anphuc', 'Chuyên viên đồng hành học viên', 'CUSTOMER_SUCCESS_SPECIALIST', 'ONSITE', 'FULL_TIME', 9000000, 15000000, 0, 3, 'COMMUNICATION', 'EMOTIONAL_INTELLIGENCE',
           'Theo dõi tiến độ học, giải đáp thắc mắc và kết nối học viên với giảng viên khi cần.', 'Biết lắng nghe, ghi nhận vấn đề chính xác và phản hồi đúng hẹn.'),
          (39, 'anphuc', 'Tư vấn chương trình đào tạo doanh nghiệp', 'B2B_SALES_EXECUTIVE', 'HYBRID', 'FULL_TIME', 13000000, 22000000, 2, 2, 'PRESENTATION', 'NEGOTIATION',
           'Khảo sát nhu cầu đào tạo của doanh nghiệp, chuẩn bị đề xuất và theo dõi triển khai.', 'Có kinh nghiệm tư vấn B2B và trình bày giải pháp trước nhóm khách hàng.'),
          (40, 'anphuc', 'Biên tập video bài giảng', 'VIDEO_EDITOR', 'HYBRID', 'FULL_TIME', 11000000, 18000000, 1, 2, 'CREATIVITY', 'ATTENTION_TO_DETAIL',
           'Dựng bài giảng, thêm đồ họa minh họa và kiểm tra âm thanh trước khi xuất bản.', 'Dùng tốt phần mềm dựng video và giữ tính nhất quán của học liệu.'),
          (41, 'anphuc', 'Kiểm định chất lượng học liệu', 'INSTRUCTIONAL_DESIGNER', 'HYBRID', 'FULL_TIME', 12000000, 19000000, 2, 1, 'ATTENTION_TO_DETAIL', 'CRITICAL_THINKING',
           'Rà nội dung, thử bài tập và tổng hợp lỗi trước khi khóa học mở cho học viên.', 'Có kinh nghiệm biên tập học liệu và tư duy kiểm tra theo tiêu chí.'),
          (42, 'anphuc', 'Chuyên viên hợp tác đào tạo', 'PROJECT_COORDINATOR', 'HYBRID', 'FULL_TIME', 14000000, 23000000, 2, 1, 'NEGOTIATION', 'PLANNING',
           'Làm việc với đối tác chuyên môn, thống nhất lịch sản xuất và theo dõi chất lượng khóa học.', 'Có kinh nghiệm điều phối dự án và làm việc với nhiều bên liên quan.'),

          (43, 'huongsac', 'Tư vấn viên chăm sóc da', 'BEAUTY_CONSULTANT', 'ONSITE', 'FULL_TIME', 8000000, 14000000, 0, 3, 'SALES', 'CUSTOMER_SERVICE',
           'Tìm hiểu nhu cầu, giới thiệu cách dùng sản phẩm và theo dõi phản hồi sau bán.', 'Yêu thích ngành chăm sóc cá nhân, tư vấn trung thực và làm việc theo ca.'),
          (44, 'huongsac', 'Nhân viên trưng bày cửa hàng', 'SALES_STAFF', 'ONSITE', 'FULL_TIME', 8000000, 12000000, 0, 2, 'ATTENTION_TO_DETAIL', 'TEAMWORK',
           'Sắp xếp quầy kệ, kiểm tra hạn sử dụng và chuẩn bị khu vực thử sản phẩm.', 'Cẩn thận, giữ không gian bán hàng sạch và phối hợp tốt với đội tư vấn.'),
          (45, 'huongsac', 'Chuyên viên vận hành kênh bán online', 'MARKETING_EXECUTIVE', 'HYBRID', 'FULL_TIME', 10000000, 17000000, 1, 2, 'SALES', 'EXCEL',
           'Cập nhật sản phẩm, theo dõi đơn và phối hợp chương trình bán hàng trên kênh trực tuyến.', 'Có kinh nghiệm vận hành gian hàng và đọc báo cáo doanh số.'),
          (46, 'huongsac', 'Social Media ngành làm đẹp', 'SOCIAL_MEDIA_EXECUTIVE', 'HYBRID', 'FULL_TIME', 11000000, 18000000, 1, 1, 'CREATIVITY', 'BUSINESS_WRITING',
           'Xây lịch nội dung, viết bài hướng dẫn sản phẩm và phối hợp quay video ngắn.', 'Viết tiếng Việt tốt, hiểu cách truyền đạt thông tin sản phẩm có trách nhiệm.'),
          (47, 'huongsac', 'Kế toán kho bán lẻ', 'INVENTORY_ACCOUNTANT', 'ONSITE', 'FULL_TIME', 10000000, 16000000, 1, 1, 'EXCEL', 'ATTENTION_TO_DETAIL',
           'Đối chiếu nhập xuất tồn, kiểm tra chứng từ và hỗ trợ kiểm kê định kỳ.', 'Nắm nghiệp vụ kế toán kho, dùng Excel tốt và cẩn thận với số liệu.'),
          (48, 'huongsac', 'Chuyên viên đào tạo sản phẩm', 'TRAINING_SPECIALIST', 'ONSITE', 'FULL_TIME', 13000000, 21000000, 2, 1, 'COACHING', 'PRESENTATION',
           'Soạn tài liệu sản phẩm, hướng dẫn đội cửa hàng và kiểm tra kiến thức sau đào tạo.', 'Có kinh nghiệm đào tạo bán lẻ và trình bày dễ hiểu trước nhóm nhỏ.'),
          (49, 'huongsac', 'Tổng đài chăm sóc khách hàng', 'CUSTOMER_SERVICE', 'REMOTE', 'PART_TIME', 6000000, 10000000, 0, 3, 'COMMUNICATION', 'EMOTIONAL_INTELLIGENCE',
           'Tiếp nhận cuộc gọi, giải đáp tình trạng đơn và ghi nhận vấn đề cần xử lý tiếp.', 'Giọng nói rõ, giữ bình tĩnh khi hỗ trợ khách và làm được ca tối.'),
          (50, 'huongsac', 'Giám sát khu vực bán lẻ', 'AREA_SALES_MANAGER', 'ONSITE', 'FULL_TIME', 18000000, 28000000, 3, 1, 'LEADERSHIP', 'DATA_ANALYSIS',
           'Theo dõi kết quả nhiều cửa hàng, huấn luyện quản lý ca và đề xuất cải tiến vận hành.', 'Có kinh nghiệm giám sát chuỗi bán lẻ và ra quyết định từ dữ liệu doanh số.')
        ) AS j(n, slug, title, position_code, work_type, job_type, min_salary,
               max_salary, min_experience, positions, skill_a, skill_b, duties, requirements)
        ORDER BY j.n
    LOOP
        SELECT u.id, c.id, c.address_id, c.employee_benefits
          INTO employer_id, company_id, address_id, benefits
        FROM users u JOIN companies c ON c.owner_user_id = u.id AND NOT c.is_deleted
        WHERE u.email = 'employer.' || job.slug || '@demo.smartjob.invalid'
          AND u.created_by = 'showcase-seed:v1' AND u.role = 'EMPLOYER'
          AND u.active AND NOT u.is_deleted AND c.verification_status = 'VERIFIED';
        IF employer_id IS NULL OR address_id IS NULL THEN
            RAISE EXCEPTION 'Showcase employer/company unavailable: %', job.slug;
        END IF;
        IF EXISTS (SELECT 1 FROM employer_posts p
                   WHERE p.company_id = company_id AND p.title = job.title AND NOT p.is_deleted) THEN
            RAISE EXCEPTION 'Duplicate job title for %: %', job.slug, job.title;
        END IF;
        IF NOT EXISTS (SELECT 1 FROM lookup_values
                       WHERE lookup_type = 'POST_JOB_POSITION' AND code = job.position_code
                         AND active AND NOT is_deleted)
           OR (SELECT count(DISTINCT code) FROM lookup_values
               WHERE lookup_type = 'POST_SKILL' AND code IN (job.skill_a, job.skill_b)
                 AND active AND NOT is_deleted) <> 2 THEN
            RAISE EXCEPTION 'Invalid position or skill lookup for job %', job.n;
        END IF;

        posted_at := now() - ((job.n * 7) % 10) * interval '1 day'
                          - (job.n % 8) * interval '1 hour';
        INSERT INTO employer_posts
            (employer_id, company_id, location_id, title, work_type, job_type,
             description, positions, min_experience, max_experience,
             experience_level_code, skill_codes, benefit_codes, job_position_code,
             salary_min_amount, salary_max_amount, salary_currency, salary_period,
             salary_mode, salary_target, active_date, expire_date, paid_until,
             listing_priority, plan_code, recruitment_round, status,
             receive_notify_new_application,
             created_by, created_at, last_modified_by, last_modified_at)
        VALUES (employer_id, company_id, address_id, job.title, job.work_type,
                job.job_type, 'Công việc: ' || job.duties || E'\n\nYêu cầu: ' ||
                job.requirements || E'\n\nQuyền lợi: ' || benefits,
                job.positions, job.min_experience, job.min_experience + 3,
                CASE WHEN job.min_experience = 0 THEN 'ENTRY' ELSE 'EXPERIENCED' END,
                jsonb_build_array(job.skill_a, job.skill_b)::text,
                '["INSURANCE","MEAL_ALLOWANCE"]', job.position_code,
                job.min_salary, job.max_salary, 'VND', 'MONTH', 'RANGE', 'PERSON',
                posted_at, posted_at + interval '15 days', posted_at + interval '15 days',
                0, 'FREE', 1, 'ACTIVE', true,
                marker, posted_at, marker, now())
        RETURNING id INTO post_id;
        UPDATE employer_posts SET salary_id = post_id WHERE id = post_id;
        INSERT INTO post_recruitment_rounds
            (post_id, round_number, opened_at, positions, legacy)
        VALUES (post_id, 1, posted_at, job.positions, false);
        INSERT INTO post_publications
            (post_id, company_id, plan_code, visible_days, starts_at, ends_at,
             created_by_user_id, created_at)
        VALUES (post_id, company_id, 'FREE', 15, posted_at, posted_at + interval '15 days',
                employer_id, posted_at);
        inserted_count := inserted_count + 1;
    END LOOP;
    IF inserted_count <> 50 THEN
        RAISE EXCEPTION 'Expected 50 jobs, got %', inserted_count;
    END IF;
    RAISE NOTICE 'Created 50 extra public showcase jobs';
END;
$jobs$;

COMMIT;
