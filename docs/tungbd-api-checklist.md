# Checklist API do Tung code

Phạm vi: các endpoint còn tồn tại trong `src/main/java` mà dòng `@...Mapping` hiện được `git blame` gán cho `tungbd@flexin.tech` (144 endpoint, tại thời điểm lập checklist). Cách lọc này xác định người viết dòng khai báo route, không khẳng định mọi DTO, service hay thay đổi sau đó đều do cùng một người viết. Các route do thành viên khác khai báo không nằm trong danh sách.

**Cách đọc mỗi mục:** mở controller → xem request DTO, response DTO → lần xuống service/repository → kiểm tra quyền, trạng thái, lỗi và side effect. `{id}`, `{code}` là path variable. Các path bên dưới là path đầy đủ.

## 1. Xác thực và tài khoản (16)

Nguồn: [AuthController](../src/main/java/org/backend/auth/controller/AuthController.java), [UserProfileController](../src/main/java/org/backend/user/controller/UserProfileController.java), [UserSettingController](../src/main/java/org/backend/user/controller/UserSettingController.java), [hồ sơ người dùng](user-profile-api.md).

- [ ] `POST /api/v1/auth/register` ([code](../src/main/java/org/backend/auth/controller/AuthController.java#L42)) — Đăng ký tài khoản ứng viên bằng email/mật khẩu.
- [ ] `POST /api/v1/auth/employer/register` ([code](../src/main/java/org/backend/auth/controller/AuthController.java#L54)) — Đăng ký tài khoản nhà tuyển dụng và tạo hồ sơ công ty ban đầu.
- [ ] `POST /api/v1/auth/login` ([code](../src/main/java/org/backend/auth/controller/AuthController.java#L66)) — Đăng nhập bằng email/mật khẩu.
- [ ] `POST /api/v1/auth/employer/login` ([code](../src/main/java/org/backend/auth/controller/AuthController.java#L78)) — Đăng nhập vào cổng nhà tuyển dụng.
- [ ] `POST /api/v1/auth/admin/login` ([code](../src/main/java/org/backend/auth/controller/AuthController.java#L84)) — Đăng nhập tài khoản admin.
- [ ] `POST /api/v1/auth/google` ([code](../src/main/java/org/backend/auth/controller/AuthController.java#L96)) — Xác thực/đăng nhập bằng Google.
- [ ] `POST /api/v1/auth/refresh-token` ([code](../src/main/java/org/backend/auth/controller/AuthController.java#L108)) — Dùng refresh token để cấp lại thông tin xác thực.
- [ ] `GET /api/v1/auth/verify-email` ([code](../src/main/java/org/backend/auth/controller/AuthController.java#L118)) — Xác minh email qua token trên query string.
- [ ] `POST /api/v1/auth/logout` ([code](../src/main/java/org/backend/auth/controller/AuthController.java#L129)) — Đăng xuất phiên hiện tại.
- [ ] `GET /api/v1/auth/me` ([code](../src/main/java/org/backend/auth/controller/AuthController.java#L141)) — Lấy thông tin người dùng đang đăng nhập.
- [ ] `GET /api/v1/auth/employer/me` ([code](../src/main/java/org/backend/auth/controller/AuthController.java#L152)) — Lấy thông tin tài khoản nhà tuyển dụng hiện tại.
- [ ] `POST /api/v1/auth/change-password` ([code](../src/main/java/org/backend/auth/controller/AuthController.java#L163)) — Đổi mật khẩu bằng mật khẩu cũ và mới.
- [ ] `GET /api/v1/users/me` ([code](../src/main/java/org/backend/user/controller/UserProfileController.java#L32)) — Đọc hồ sơ cá nhân hiện tại.
- [ ] `PATCH /api/v1/users/me` ([code](../src/main/java/org/backend/user/controller/UserProfileController.java#L43)) — Cập nhật một phần hồ sơ cá nhân.
- [ ] `GET /api/v1/users/me/settings` ([code](../src/main/java/org/backend/user/controller/UserSettingController.java#L32)) — Đọc cài đặt tài khoản hiện tại.
- [ ] `PATCH /api/v1/users/me/settings` ([code](../src/main/java/org/backend/user/controller/UserSettingController.java#L45)) — Cập nhật cài đặt tài khoản.

## 2. Danh mục, địa chỉ và file (10)

Nguồn: [LookupController](../src/main/java/org/backend/lookup/controller/LookupController.java), [AddressLookupController](../src/main/java/org/backend/address/controller/AddressLookupController.java), [FileUploadController](../src/main/java/org/backend/file/controller/FileUploadController.java).

- [ ] `GET /api/v1/lookups/{type}` ([code](../src/main/java/org/backend/lookup/controller/LookupController.java#L39)) — Lấy các giá trị đang hoạt động của một loại danh mục.
- [ ] `GET /api/v1/addresses/provinces` ([code](../src/main/java/org/backend/address/controller/AddressLookupController.java#L31)) — Lấy danh sách tỉnh/thành.
- [ ] `GET /api/v1/addresses/provinces/{provinceCode}/wards` ([code](../src/main/java/org/backend/address/controller/AddressLookupController.java#L42)) — Lấy danh sách phường/xã thuộc tỉnh/thành.
- [ ] `POST /api/v1/files/upload` ([code](../src/main/java/org/backend/file/controller/FileUploadController.java#L48)) — Upload một file multipart, kèm `type`; trả metadata và ID file.
- [ ] `POST /api/v1/files/upload/multiple` ([code](../src/main/java/org/backend/file/controller/FileUploadController.java#L67)) — Upload nhiều file multipart cùng `type`.
- [ ] `GET /api/v1/files/{id}` ([code](../src/main/java/org/backend/file/controller/FileUploadController.java#L80)) — Lấy metadata file theo ID, có kiểm tra quyền truy cập.
- [ ] `GET /api/v1/files/{id}/download` ([code](../src/main/java/org/backend/file/controller/FileUploadController.java#L90)) — Trả nội dung file; `download=true` để tải xuống thay vì hiển thị inline.
- [ ] `GET /api/v1/files/images/{imageName}` ([code](../src/main/java/org/backend/file/controller/FileUploadController.java#L108)) — Tra đường dẫn ảnh theo tên file gốc.
- [ ] `GET /api/v1/files/presigned` ([code](../src/main/java/org/backend/file/controller/FileUploadController.java#L118)) — Tạo URL truy cập file từ `key` và các tuỳ chọn tải xuống; hiện dùng URL API nội bộ.
- [ ] `GET /api/v1/files/limits` ([code](../src/main/java/org/backend/file/controller/FileUploadController.java#L132)) — Lấy giới hạn upload và các phần mở rộng được cho phép.

## 3. Công ty và xác minh doanh nghiệp (11)

Nguồn: [CompanyController](../src/main/java/org/backend/company/controller/CompanyController.java), [PublicCompanyController](../src/main/java/org/backend/company/controller/PublicCompanyController.java), [AdminCompanyVerificationController](../src/main/java/org/backend/company/controller/AdminCompanyVerificationController.java), [AdminCompanyController](../src/main/java/org/backend/company/controller/AdminCompanyController.java), [trang công ty](company-page-api.md).

- [ ] `GET /api/v1/employer/company` ([code](../src/main/java/org/backend/company/controller/CompanyController.java#L37)) — Nhà tuyển dụng lấy hồ sơ công ty gắn với tài khoản của mình.
- [ ] `PUT /api/v1/employer/company` ([code](../src/main/java/org/backend/company/controller/CompanyController.java#L52)) — Cập nhật hồ sơ công ty của nhà tuyển dụng.
- [ ] `POST /api/v1/employer/company/business-registration` ([code](../src/main/java/org/backend/company/controller/CompanyController.java#L69)) — Nộp giấy đăng ký kinh doanh để yêu cầu xác minh công ty.
- [ ] `GET /api/v1/companies/featured` ([code](../src/main/java/org/backend/company/controller/PublicCompanyController.java#L30)) — Lấy các công ty đã xác minh có việc đang mở để hiển thị nổi bật.
- [ ] `GET /api/v1/companies/search` ([code](../src/main/java/org/backend/company/controller/PublicCompanyController.java#L37)) — Tìm kiếm và phân trang công ty công khai theo tên, ngày tạo.
- [ ] `GET /api/v1/companies/{id}` ([code](../src/main/java/org/backend/company/controller/PublicCompanyController.java#L49)) — Xem trang công ty công khai và số tin đang mở.
- [ ] `GET /api/v1/companies/{id}/posts` ([code](../src/main/java/org/backend/company/controller/PublicCompanyController.java#L55)) — Xem các tin đang mở của công ty đã xác minh.
- [ ] `POST /api/v1/admin/company-verification-requests/{requestId}/approve` ([code](../src/main/java/org/backend/company/controller/AdminCompanyVerificationController.java#L74)) — Admin duyệt yêu cầu xác minh công ty.
- [ ] `POST /api/v1/admin/company-verification-requests/{requestId}/reject` ([code](../src/main/java/org/backend/company/controller/AdminCompanyVerificationController.java#L93)) — Admin từ chối yêu cầu xác minh, kèm lý do.
- [ ] `GET /api/v1/admin/company-verification-requests/{requestId}/histories` ([code](../src/main/java/org/backend/company/controller/AdminCompanyVerificationController.java#L110)) — Xem lịch sử xử lý một yêu cầu xác minh.
- [ ] `GET /api/v1/admin/companies/{companyId}/verification-histories` ([code](../src/main/java/org/backend/company/controller/AdminCompanyController.java#L110)) — Xem lịch sử xác minh theo công ty.

## 4. Tin tuyển dụng và trang chủ (14)

Nguồn: [EmployerPostController](../src/main/java/org/backend/post/controller/EmployerPostController.java), [PublicPostController](../src/main/java/org/backend/post/controller/PublicPostController.java), [HomeController](../src/main/java/org/backend/home/controller/HomeController.java), [home API](home-api.md).

- [ ] `POST /api/v1/employer/posts/search` ([code](../src/main/java/org/backend/post/controller/EmployerPostController.java#L40)) — Nhà tuyển dụng lọc và phân trang các tin của công ty mình.
- [ ] `POST /api/v1/employer/posts` ([code](../src/main/java/org/backend/post/controller/EmployerPostController.java#L51)) — Tạo tin tuyển dụng mới.
- [ ] `GET /api/v1/employer/posts/{id}` ([code](../src/main/java/org/backend/post/controller/EmployerPostController.java#L61)) — Xem chi tiết tin của nhà tuyển dụng.
- [ ] `GET /api/v1/employer/posts/{id}/recruitment-rounds` ([code](../src/main/java/org/backend/post/controller/EmployerPostController.java#L70)) — Xem các vòng tuyển dụng được cấu hình cho tin.
- [ ] `PUT /api/v1/employer/posts/{id}` ([code](../src/main/java/org/backend/post/controller/EmployerPostController.java#L78)) — Sửa nội dung tin tuyển dụng.
- [ ] `PATCH /api/v1/employer/posts/{id}/status` ([code](../src/main/java/org/backend/post/controller/EmployerPostController.java#L89)) — Chuyển trạng thái tin theo luật xuất bản/đóng tin.
- [ ] `DELETE /api/v1/employer/posts/{id}` ([code](../src/main/java/org/backend/post/controller/EmployerPostController.java#L100)) — Xoá tin của nhà tuyển dụng theo quy tắc nghiệp vụ.
- [ ] `POST /api/v1/posts/search` ([code](../src/main/java/org/backend/post/controller/PublicPostController.java#L35)) — Tìm và phân trang tin công khai đang nhận ứng tuyển.
- [ ] `POST /api/v1/posts/featured/search` ([code](../src/main/java/org/backend/post/controller/PublicPostController.java#L45)) — Tìm tin nổi bật theo bộ lọc, có giới hạn số lượng.
- [ ] `GET /api/v1/posts/{id}` ([code](../src/main/java/org/backend/post/controller/PublicPostController.java#L57)) — Xem tin công khai; đồng thời ghi nhận lượt xem.
- [ ] `GET /api/v1/posts/{id}/similar` ([code](../src/main/java/org/backend/post/controller/PublicPostController.java#L65)) — Gợi ý các tin đang mở tương tự tin hiện tại.
- [ ] `GET /api/v1/home` ([code](../src/main/java/org/backend/home/controller/HomeController.java#L28)) — Lấy dữ liệu tổng hợp cho trang chủ.
- [ ] `GET /api/v1/home/categories` ([code](../src/main/java/org/backend/home/controller/HomeController.java#L34)) — Lấy toàn bộ ngành nghề hiển thị ở trang chủ.
- [ ] `GET /api/v1/home/featured-jobs` ([code](../src/main/java/org/backend/home/controller/HomeController.java#L45)) — Lấy tin nổi bật hoặc gợi ý theo CV qua `resumeId`/`ai`.

## 5. CV, template và danh mục trình biên tập (17)

Nguồn: [ResumeController](../src/main/java/org/backend/resume/controller/ResumeController.java), [ResumeTemplateController](../src/main/java/org/backend/resume/controller/ResumeTemplateController.java), [ResumeSectionController](../src/main/java/org/backend/resume/controller/ResumeSectionController.java), [AdminResumeTemplateController](../src/main/java/org/backend/resume/controller/AdminResumeTemplateController.java), [resume API](resume-api.md).

- [ ] `POST /api/v1/resumes/search` ([code](../src/main/java/org/backend/resume/controller/ResumeController.java#L26)) — Ứng viên tìm và phân trang CV của mình.
- [ ] `POST /api/v1/resumes/import` ([code](../src/main/java/org/backend/resume/controller/ResumeController.java#L33)) — Import CV từ file multipart; lưu file gốc và trích xuất dữ liệu phục vụ tìm kiếm/ghép việc.
- [ ] `POST /api/v1/resumes` ([code](../src/main/java/org/backend/resume/controller/ResumeController.java#L38)) — Tạo CV mới từ dữ liệu nhập.
- [ ] `GET /api/v1/resumes/{id}` ([code](../src/main/java/org/backend/resume/controller/ResumeController.java#L43)) — Xem chi tiết CV thuộc ứng viên.
- [ ] `PATCH /api/v1/resumes/{id}/title` ([code](../src/main/java/org/backend/resume/controller/ResumeController.java#L48)) — Đổi tên CV.
- [ ] `PATCH /api/v1/resumes/{id}/primary` ([code](../src/main/java/org/backend/resume/controller/ResumeController.java#L54)) — Đặt CV làm CV chính.
- [ ] `POST /api/v1/resumes/{id}/duplicate` ([code](../src/main/java/org/backend/resume/controller/ResumeController.java#L59)) — Nhân bản CV.
- [ ] `DELETE /api/v1/resumes/{id}` ([code](../src/main/java/org/backend/resume/controller/ResumeController.java#L65)) — Xoá CV.
- [ ] `PUT /api/v1/resumes/{id}` ([code](../src/main/java/org/backend/resume/controller/ResumeController.java#L71)) — Lưu toàn bộ nội dung CV đã chỉnh sửa.
- [ ] `POST /api/v1/resume-sections/search` ([code](../src/main/java/org/backend/resume/controller/ResumeSectionController.java#L19)) — Lấy danh mục các section dùng trong trình biên tập CV.
- [ ] `POST /api/v1/resume-templates/search` ([code](../src/main/java/org/backend/resume/controller/ResumeTemplateController.java#L20)) — Tìm và phân trang template CV có thể dùng.
- [ ] `GET /api/v1/resume-templates/{id}` ([code](../src/main/java/org/backend/resume/controller/ResumeTemplateController.java#L26)) — Xem chi tiết một template CV.
- [ ] `POST /api/v1/admin/resume-templates/search` ([code](../src/main/java/org/backend/resume/controller/AdminResumeTemplateController.java#L28)) — Admin tìm và phân trang template, gồm thông tin quản trị.
- [ ] `GET /api/v1/admin/resume-templates/{id}` ([code](../src/main/java/org/backend/resume/controller/AdminResumeTemplateController.java#L35)) — Admin xem chi tiết template.
- [ ] `POST /api/v1/admin/resume-templates` ([code](../src/main/java/org/backend/resume/controller/AdminResumeTemplateController.java#L41)) — Admin tạo template CV.
- [ ] `PUT /api/v1/admin/resume-templates/{id}` ([code](../src/main/java/org/backend/resume/controller/AdminResumeTemplateController.java#L47)) — Admin sửa template CV.
- [ ] `PATCH /api/v1/admin/resume-templates/{id}/active` ([code](../src/main/java/org/backend/resume/controller/AdminResumeTemplateController.java#L54)) — Admin bật/tắt trạng thái hoạt động của template.

## 6. Ứng tuyển và offer (22)

Nguồn: [ApplicationController](../src/main/java/org/backend/application/controller/ApplicationController.java), [EmployerApplicationController](../src/main/java/org/backend/application/controller/EmployerApplicationController.java), [application API](application-api.md), [offer FE](offer-fe-integration.md).

- [ ] `GET /api/v1/posts/{postId}/apply-eligibility` ([code](../src/main/java/org/backend/application/controller/ApplicationController.java#L35)) — Ứng viên kiểm tra có đủ điều kiện ứng tuyển tin hay không và lý do nếu không.
- [ ] `POST /api/v1/posts/{postId}/applications` ([code](../src/main/java/org/backend/application/controller/ApplicationController.java#L40)) — Ứng viên nộp đơn cho tin, gắn CV theo request.
- [ ] `POST /api/v1/applications/search` ([code](../src/main/java/org/backend/application/controller/ApplicationController.java#L46)) — Ứng viên lọc và phân trang đơn của mình.
- [ ] `GET /api/v1/applications/{id}` ([code](../src/main/java/org/backend/application/controller/ApplicationController.java#L52)) — Ứng viên xem chi tiết đơn của mình.
- [ ] `GET /api/v1/applications/{id}/resume` ([code](../src/main/java/org/backend/application/controller/ApplicationController.java#L57)) — Xem bản CV gắn với đơn ứng tuyển.
- [ ] `PATCH /api/v1/applications/{id}/resume` ([code](../src/main/java/org/backend/application/controller/ApplicationController.java#L62)) — Đổi CV gắn với đơn khi nghiệp vụ cho phép.
- [ ] `POST /api/v1/applications/{id}/withdraw` ([code](../src/main/java/org/backend/application/controller/ApplicationController.java#L68)) — Rút đơn ứng tuyển.
- [ ] `POST /api/v1/applications/{id}/offer/accept` ([code](../src/main/java/org/backend/application/controller/ApplicationController.java#L74)) — Ứng viên chấp nhận đề nghị làm việc.
- [ ] `POST /api/v1/applications/{id}/offer/decline` ([code](../src/main/java/org/backend/application/controller/ApplicationController.java#L80)) — Ứng viên từ chối đề nghị làm việc.
- [ ] `POST /api/v1/employer/applications/search` ([code](../src/main/java/org/backend/application/controller/EmployerApplicationController.java#L49)) — Nhà tuyển dụng lọc và phân trang hồ sơ ứng tuyển.
- [ ] `GET /api/v1/employer/applications/posts/{postId}` ([code](../src/main/java/org/backend/application/controller/EmployerApplicationController.java#L55)) — Lấy hồ sơ của một tin, có lọc vòng tuyển dụng/trạng thái/từ khoá/thời gian.
- [ ] `GET /api/v1/employer/applications/overview` ([code](../src/main/java/org/backend/application/controller/EmployerApplicationController.java#L77)) — Lấy tổng quan số lượng hồ sơ theo điều kiện lọc.
- [ ] `GET /api/v1/employer/applications/{id}` ([code](../src/main/java/org/backend/application/controller/EmployerApplicationController.java#L89)) — Xem chi tiết hồ sơ ứng tuyển.
- [ ] `GET /api/v1/employer/applications/{id}/resume` ([code](../src/main/java/org/backend/application/controller/EmployerApplicationController.java#L94)) — Xem dữ liệu CV đính kèm đơn.
- [ ] `GET /api/v1/employer/applications/{id}/resume/source-file` ([code](../src/main/java/org/backend/application/controller/EmployerApplicationController.java#L99)) — Xem/tải file CV gốc đã import, nếu đơn có file nguồn.
- [ ] `PATCH /api/v1/employer/applications/{id}/status` ([code](../src/main/java/org/backend/application/controller/EmployerApplicationController.java#L117)) — Nhà tuyển dụng chuyển trạng thái đơn theo luật tuyển dụng.
- [ ] `PUT /api/v1/employer/applications/{id}/offer` ([code](../src/main/java/org/backend/application/controller/EmployerApplicationController.java#L123)) — Gửi hoặc cập nhật offer cho ứng viên.
- [ ] `GET /api/v1/employer/applications/{id}/histories` ([code](../src/main/java/org/backend/application/controller/EmployerApplicationController.java#L129)) — Xem lịch sử thay đổi của đơn.
- [ ] `GET /api/v1/employer/applications/{id}/notes` ([code](../src/main/java/org/backend/application/controller/EmployerApplicationController.java#L134)) — Xem ghi chú nội bộ về ứng viên.
- [ ] `POST /api/v1/employer/applications/{id}/notes` ([code](../src/main/java/org/backend/application/controller/EmployerApplicationController.java#L139)) — Tạo ghi chú nội bộ.
- [ ] `PUT /api/v1/employer/applications/{id}/notes/{noteId}` ([code](../src/main/java/org/backend/application/controller/EmployerApplicationController.java#L145)) — Sửa ghi chú nội bộ.
- [ ] `DELETE /api/v1/employer/applications/{id}/notes/{noteId}` ([code](../src/main/java/org/backend/application/controller/EmployerApplicationController.java#L151)) — Xoá ghi chú nội bộ.

## 7. Phỏng vấn và VideoSDK (19)

Nguồn: [EmployerInterviewController](../src/main/java/org/backend/interview/controller/EmployerInterviewController.java), [InterviewController](../src/main/java/org/backend/interview/controller/InterviewController.java), [VideoSdkWebhookController](../src/main/java/org/backend/interview/controller/VideoSdkWebhookController.java), [interview API](interview-api.md).

- [ ] `POST /api/v1/employer/applications/{applicationId}/interviews` ([code](../src/main/java/org/backend/interview/controller/EmployerInterviewController.java#L36)) — Nhà tuyển dụng tạo lịch phỏng vấn cho một đơn.
- [ ] `POST /api/v1/employer/interviews/search` ([code](../src/main/java/org/backend/interview/controller/EmployerInterviewController.java#L42)) — Nhà tuyển dụng lọc và phân trang lịch phỏng vấn.
- [ ] `GET /api/v1/employer/interviews/{id}` ([code](../src/main/java/org/backend/interview/controller/EmployerInterviewController.java#L48)) — Nhà tuyển dụng xem chi tiết buổi phỏng vấn.
- [ ] `PUT /api/v1/employer/interviews/{id}` ([code](../src/main/java/org/backend/interview/controller/EmployerInterviewController.java#L53)) — Sửa hoặc dời lịch phỏng vấn.
- [ ] `POST /api/v1/employer/interviews/{id}/cancel` ([code](../src/main/java/org/backend/interview/controller/EmployerInterviewController.java#L59)) — Nhà tuyển dụng huỷ lịch phỏng vấn.
- [ ] `POST /api/v1/employer/interviews/{id}/reschedule-request/accept` ([code](../src/main/java/org/backend/interview/controller/EmployerInterviewController.java#L65)) — Chấp nhận giờ mới do ứng viên đề xuất.
- [ ] `POST /api/v1/employer/interviews/{id}/reschedule-request/reject` ([code](../src/main/java/org/backend/interview/controller/EmployerInterviewController.java#L72)) — Từ chối đề xuất dời lịch và giữ giờ cũ.
- [ ] `POST /api/v1/employer/interviews/{id}/complete` ([code](../src/main/java/org/backend/interview/controller/EmployerInterviewController.java#L79)) — Đánh dấu phỏng vấn hoàn thành.
- [ ] `POST /api/v1/employer/interviews/{id}/no-show` ([code](../src/main/java/org/backend/interview/controller/EmployerInterviewController.java#L84)) — Đánh dấu ứng viên vắng mặt.
- [ ] `PUT /api/v1/employer/interviews/{id}/feedback` ([code](../src/main/java/org/backend/interview/controller/EmployerInterviewController.java#L89)) — Lưu đánh giá sau phỏng vấn.
- [ ] `POST /api/v1/employer/interviews/{id}/join` ([code](../src/main/java/org/backend/interview/controller/EmployerInterviewController.java#L95)) — Nhà tuyển dụng lấy thông tin/token để vào phòng phỏng vấn online.
- [ ] `POST /api/v1/interviews/search` ([code](../src/main/java/org/backend/interview/controller/InterviewController.java#L31)) — Ứng viên lọc và phân trang lịch phỏng vấn của mình.
- [ ] `GET /api/v1/interviews/{id}` ([code](../src/main/java/org/backend/interview/controller/InterviewController.java#L37)) — Ứng viên xem chi tiết lịch phỏng vấn.
- [ ] `POST /api/v1/interviews/{id}/confirm` ([code](../src/main/java/org/backend/interview/controller/InterviewController.java#L42)) — Ứng viên xác nhận tham gia.
- [ ] `POST /api/v1/interviews/{id}/decline` ([code](../src/main/java/org/backend/interview/controller/InterviewController.java#L47)) — Ứng viên từ chối tham gia.
- [ ] `POST /api/v1/interviews/{id}/reschedule-request` ([code](../src/main/java/org/backend/interview/controller/InterviewController.java#L53)) — Ứng viên đề xuất giờ phỏng vấn khác.
- [ ] `POST /api/v1/interviews/{id}/reschedule-request/withdraw` ([code](../src/main/java/org/backend/interview/controller/InterviewController.java#L60)) — Ứng viên rút đề xuất dời lịch.
- [ ] `POST /api/v1/interviews/{id}/join` ([code](../src/main/java/org/backend/interview/controller/InterviewController.java#L66)) — Ứng viên lấy thông tin/token để vào phòng phỏng vấn online.
- [ ] `POST /api/v1/webhooks/videosdk/{secret}` ([code](../src/main/java/org/backend/interview/controller/VideoSdkWebhookController.java#L45)) — VideoSDK gửi sự kiện phòng gọi về backend; cần xem xác thực và xử lý webhook, không phải API cho FE.

## 8. Thông báo trong ứng dụng (6)

Nguồn: [NotificationController](../src/main/java/org/backend/notification/inapp/controller/NotificationController.java), [hướng dẫn FE](notification-fe-integration.md).

- [ ] `GET /api/v1/notifications/stream` ([code](../src/main/java/org/backend/notification/inapp/controller/NotificationController.java#L40)) — Mở luồng SSE nhận thông báo realtime.
- [ ] `POST /api/v1/notifications/search` ([code](../src/main/java/org/backend/notification/inapp/controller/NotificationController.java#L50)) — Lọc và phân trang hộp thư thông báo.
- [ ] `GET /api/v1/notifications/unread-count` ([code](../src/main/java/org/backend/notification/inapp/controller/NotificationController.java#L58)) — Lấy số thông báo chưa đọc.
- [ ] `PUT /api/v1/notifications/{id}/read` ([code](../src/main/java/org/backend/notification/inapp/controller/NotificationController.java#L64)) — Đánh dấu một thông báo đã đọc.
- [ ] `PUT /api/v1/notifications/read-all` ([code](../src/main/java/org/backend/notification/inapp/controller/NotificationController.java#L71)) — Đánh dấu toàn bộ thông báo đã đọc.
- [ ] `DELETE /api/v1/notifications/{id}` ([code](../src/main/java/org/backend/notification/inapp/controller/NotificationController.java#L78)) — Xoá một thông báo khỏi hộp thư.

## 9. Thanh toán, gói VIP và quản trị (29)

Nguồn: [EmployerSubscriptionController](../src/main/java/org/backend/payment/controller/EmployerSubscriptionController.java), [EmployerPaymentController](../src/main/java/org/backend/payment/controller/EmployerPaymentController.java), [AdminSubscriptionController](../src/main/java/org/backend/payment/controller/AdminSubscriptionController.java), [AdminPaymentController](../src/main/java/org/backend/payment/controller/AdminPaymentController.java), [MockPaymentController](../src/main/java/org/backend/payment/controller/MockPaymentController.java), [VnPayCallbackController](../src/main/java/org/backend/payment/controller/VnPayCallbackController.java), [payment API](payment-api.md).

### Nhà tuyển dụng

- [ ] `GET /api/v1/employer/subscription/plans` ([code](../src/main/java/org/backend/payment/controller/EmployerSubscriptionController.java#L47)) — Xem các gói VIP đang bán, giá theo kỳ và khả năng mua.
- [ ] `GET /api/v1/employer/subscription` ([code](../src/main/java/org/backend/payment/controller/EmployerSubscriptionController.java#L53)) — Xem gói hiện tại, chu kỳ và hạn mức đã dùng/còn lại.
- [ ] `GET /api/v1/employer/subscription/quote` ([code](../src/main/java/org/backend/payment/controller/EmployerSubscriptionController.java#L59)) — Tính báo giá mua mới, gia hạn hoặc nâng cấp theo `planCode` và `months`.
- [ ] `POST /api/v1/employer/subscription/orders` ([code](../src/main/java/org/backend/payment/controller/EmployerSubscriptionController.java#L66)) — Tạo đơn thanh toán gói từ báo giá phía server, trả URL thanh toán.
- [ ] `GET /api/v1/employer/subscription/history` ([code](../src/main/java/org/backend/payment/controller/EmployerSubscriptionController.java#L73)) — Xem lịch sử các kỳ đăng ký gói.
- [ ] `POST /api/v1/employer/posts/{id}/feature` ([code](../src/main/java/org/backend/payment/controller/EmployerSubscriptionController.java#L81)) — Dùng lượt nổi bật của gói cho một tin.
- [ ] `GET /api/v1/employer/posts/{id}/stats` ([code](../src/main/java/org/backend/payment/controller/EmployerSubscriptionController.java#L87)) — Xem lượt hiển thị, lượt xem và hồ sơ ứng tuyển của tin.
- [ ] `POST /api/v1/employer/payments/orders/search` ([code](../src/main/java/org/backend/payment/controller/EmployerPaymentController.java#L29)) — Lọc và phân trang các đơn thanh toán của công ty.
- [ ] `GET /api/v1/employer/payments/orders/{code}` ([code](../src/main/java/org/backend/payment/controller/EmployerPaymentController.java#L36)) — Xem chi tiết đơn thanh toán theo mã.
- [ ] `POST /api/v1/employer/payments/orders/{code}/cancel` ([code](../src/main/java/org/backend/payment/controller/EmployerPaymentController.java#L42)) — Huỷ đơn thanh toán còn đủ điều kiện huỷ.

### Admin

- [ ] `GET /api/v1/admin/subscriptions/plans` ([code](../src/main/java/org/backend/payment/controller/AdminSubscriptionController.java#L39)) — Xem danh mục gói VIP.
- [ ] `POST /api/v1/admin/subscriptions/plans` ([code](../src/main/java/org/backend/payment/controller/AdminSubscriptionController.java#L45)) — Tạo gói VIP.
- [ ] `PUT /api/v1/admin/subscriptions/plans/{id}` ([code](../src/main/java/org/backend/payment/controller/AdminSubscriptionController.java#L51)) — Sửa gói VIP.
- [ ] `GET /api/v1/admin/subscriptions/periods` ([code](../src/main/java/org/backend/payment/controller/AdminSubscriptionController.java#L58)) — Xem danh mục kỳ thanh toán.
- [ ] `POST /api/v1/admin/subscriptions/periods` ([code](../src/main/java/org/backend/payment/controller/AdminSubscriptionController.java#L64)) — Tạo kỳ thanh toán.
- [ ] `PUT /api/v1/admin/subscriptions/periods/{id}` ([code](../src/main/java/org/backend/payment/controller/AdminSubscriptionController.java#L70)) — Sửa kỳ thanh toán.
- [ ] `POST /api/v1/admin/subscriptions/search` ([code](../src/main/java/org/backend/payment/controller/AdminSubscriptionController.java#L77)) — Lọc và phân trang đăng ký gói của các công ty.
- [ ] `GET /api/v1/admin/subscriptions/companies/{companyId}` ([code](../src/main/java/org/backend/payment/controller/AdminSubscriptionController.java#L84)) — Xem chi tiết gói và quyền lợi của một công ty.
- [ ] `POST /api/v1/admin/subscriptions/grant` ([code](../src/main/java/org/backend/payment/controller/AdminSubscriptionController.java#L90)) — Cấp gói thủ công cho công ty theo quyền admin.
- [ ] `POST /api/v1/admin/payments/orders/search` ([code](../src/main/java/org/backend/payment/controller/AdminPaymentController.java#L40)) — Lọc và phân trang các đơn thanh toán.
- [ ] `GET /api/v1/admin/payments/orders/{code}` ([code](../src/main/java/org/backend/payment/controller/AdminPaymentController.java#L47)) — Xem đơn thanh toán theo mã.
- [ ] `POST /api/v1/admin/payments/orders/{code}/requery` ([code](../src/main/java/org/backend/payment/controller/AdminPaymentController.java#L53)) — Truy vấn lại trạng thái đơn từ cổng thanh toán.
- [ ] `GET /api/v1/admin/payments/reconciliation` ([code](../src/main/java/org/backend/payment/controller/AdminPaymentController.java#L59)) — Xem dữ liệu đối soát thanh toán.
- [ ] `POST /api/v1/admin/payments/call-billings/search` ([code](../src/main/java/org/backend/payment/controller/AdminPaymentController.java#L65)) — Lọc và phân trang phí cuộc gọi phỏng vấn.
- [ ] `POST /api/v1/admin/payments/call-billings/{interviewId}/settle` ([code](../src/main/java/org/backend/payment/controller/AdminPaymentController.java#L72)) — Quyết toán lại phí gọi cho một buổi phỏng vấn.
- [ ] `GET /api/v1/admin/payments/stats` ([code](../src/main/java/org/backend/payment/controller/AdminPaymentController.java#L78)) — Xem thống kê thanh toán theo bộ lọc thời gian.

### Cổng thanh toán và môi trường mock

- [ ] `GET /api/v1/webhooks/vnpay/ipn` ([code](../src/main/java/org/backend/payment/controller/VnPayCallbackController.java#L46)) — VNPay gửi kết quả thanh toán có chữ ký; backend xử lý và trả `RspCode`/`Message` theo chuẩn VNPay.
- [ ] `GET /api/v1/payments/vnpay/return` ([code](../src/main/java/org/backend/payment/controller/VnPayCallbackController.java#L65)) — VNPay đưa trình duyệt về; backend ghi nhận callback rồi chuyển hướng về trang kết quả.
- [ ] `POST /api/v1/employer/payments/mock/{code}/complete` ([code](../src/main/java/org/backend/payment/controller/MockPaymentController.java#L29)) — Giả lập hoàn tất/thất bại thanh toán khi bật `app.payment.mock.enabled=true` (mặc định tắt).

---

**Tổng: 144 endpoint.** Nên đọc theo luồng: xác thực → công ty/tin → CV → ứng tuyển/offer → phỏng vấn → thông báo → VIP/thanh toán. Với mỗi API, tự trả lời: ai được gọi, request gồm gì, service kiểm tra gì, dữ liệu nào thay đổi, response/lỗi ra sao.
