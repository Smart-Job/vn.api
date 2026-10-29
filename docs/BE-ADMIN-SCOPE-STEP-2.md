# Thu gọn BE Admin — mục 2

Cập nhật tiếp theo: [phần 3 chỉ sửa Admin](BE-ADMIN-STEP-3-ADMIN-ONLY.md). Overview/lịch sử Admin đã được thu gọn; quy tắc bắt buộc duyệt trước khi công khai được để lại để phối hợp với nhóm khác.

Ngày 27/10/2026. Đây là thay đổi mã nguồn local; không đồng nghĩa đã deploy.

## Các API đã gỡ

- 5 API `/api/v1/admin/applications`: search, detail, CV snapshot, histories, notes.
- 2 API `/api/v1/admin/users/{userId}/resumes`: danh sách và chi tiết CV cá nhân.
- 7 API `/api/v1/admin/roles`: đọc/CRUD role và thêm/gỡ permission.
- 2 API `/api/v1/admin/permissions`: danh sách và chi tiết permission.
- 2 API gán/gỡ role ở `/api/v1/admin/users/{userId}/roles`.
- `PATCH /api/v1/admin/users/{userId}`: sửa hộ họ tên.
- `PATCH /api/v1/admin/users/{userId}/email-verification`: xác minh email thủ công.
- `PATCH /api/v1/admin/companies/{companyId}`: sửa hộ hồ sơ công ty.

Tổng cộng 21 API bị gỡ; còn 39 API Admin, tính cả 4 API dashboard local. Request vào đường cũ không còn handler, thường trả 404/405 sau khi qua biên xác thực. Permission cũ trong DB không khôi phục lại được các API này.

## Điều chỉnh đi kèm

- Bỏ các liên kết CV/đơn ứng tuyển trong `relatedResources` của tài khoản, kể cả người gọi còn permission cũ.
- Nhánh file dành riêng cho actor ADMIN không còn cho đọc avatar CV của người khác qua `resume_admin_read` hoặc `application_admin_read`. Giữ quyền đọc giấy tờ đã gắn hồ sơ xác minh và file do chính Admin sở hữu. Các nhánh Candidate/Employer và file công khai giữ nguyên.
- Điều kiện phục hồi Admin không còn bắt buộc các quyền CRUD role hoặc sửa hộ hồ sơ đã gỡ. Vai trò tin cậy tiếp tục được nhận diện bằng cấu hình, phải có Admin khả dụng và quyền đọc/khóa-mở tài khoản. Giữ kiểm tra actor, permission từng action, phạm vi tài khoản và bảo vệ Admin cuối cùng.
- Thêm dashboard vào bộ kiểm tra hợp đồng/biên HTTP. Sửa lambda trong `AdminDashboardRepository` sang callback void để giải quyết lỗi build đã có trước bước này; không đổi SQL hay định nghĩa số liệu.

## Ảnh hưởng tới BE dùng chung

Không thay controller, hợp đồng API hoặc service của Candidate/Employer/Auth. Không sửa schema, migration, seed, bảng role/permission hoặc dữ liệu DB. Không khởi động ứng dụng kết nối DB để thử ghi.

Ở đợt gỡ API đầu tiên, service/DTO nội bộ được giữ để tránh xóa sâu vào dependency. Đợt dọn code riêng Admin tiếp theo đã gỡ các phần độc lập được liệt kê bên dưới. Hàm sửa hồ sơ công ty trong service chung, DTO của hàm đó và phần role/permission vẫn được giữ. Các nội dung lịch sử/audit không bị xóa.

FE Admin hoặc collection cũ gọi 21 API đã gỡ sẽ cần cập nhật. Chưa sửa/push các repo FE/Bruno và chưa restart/deploy server. Bản JAR đang chạy trước thay đổi vẫn có hành vi cũ cho tới khi triển khai bản mới.

## Phần chưa làm trong bước này

Giữ nguyên các trường thống kê tổng hợp của overview và dashboard, cùng quy trình kiểm duyệt tin hiện có. Chưa triển khai mục 3: thu gọn toàn bộ payload detail/overview hoặc bắt buộc duyệt tin trước công khai. Thay đổi luồng gửi duyệt/hiển thị tin cần được thực hiện thành bước riêng.

## Kiểm chứng

- 355 kiểm tra tập trung đạt: quyền truy cập các API còn lại, 21 API cũ không còn handler kể cả khi Admin có permission cũ, truy cập file và quyền phục hồi.
- Toàn bộ 570 unit/MockMvc/contract test đạt, không fail/error/skip. Chạy lại với chế độ kiểm tra hợp đồng bình thường, không bật cập nhật snapshot. JAR đóng gói thành công.
- Snapshot hợp đồng hiện ghi 39 API Admin, bao gồm 4 API dashboard; 5 controller đã gỡ không xuất hiện trong JAR.
- Đối chiếu 468 file source/resource có trước bước này: 456 file giữ nguyên, 12 file thay đổi/xóa đúng phạm vi đã ghi nhận, gồm README và sửa lỗi callback dashboard. Các controller/service Candidate/Employer/Auth, cấu hình, migration và resource nghiệp vụ giữ nguyên.
- `git diff --check` đạt. Không thực hiện kiểm thử ghi trên DB chung hoặc deploy/restart server.

Bằng chứng chạy cục bộ ở `tools/admin-check/admin-scope-step2/`: `targeted-tests.log`, `full-tests-final.log`, `source-scope-check.json`, `final-verification.json`; không chứa credential DB. Những bộ kiểm tra DB/collection cũ tham chiếu chức năng đã nghỉ chưa được chạy hoặc coi là đã cập nhật.

## Dọn tiếp code riêng Admin theo yêu cầu

Phạm vi đợt này chỉ gồm mã chạy chính độc lập của Admin, không sửa thêm file production dùng chung:

- Xóa `AdminApplicationService` và `AdminApplicationServiceImpl`: không còn caller production sau khi gỡ controller đọc đơn.
- Xóa `AdminResumeService` và `AdminResumeServiceImpl`: không còn caller production sau khi gỡ controller đọc CV cá nhân. Giữ service CV của ứng viên và service quản lý mẫu CV.
- Xóa `updateUser`, `updateEmailVerification` và guard email chỉ dùng cho hàm đó trong `AdminUserManagementService`/implementation. Xóa hai DTO `AdminUpdateUserRequest`, `AdminUpdateEmailVerificationRequest`. Giữ nguyên tìm kiếm, chi tiết, overview và khóa/mở tài khoản.
- Xóa hai truy vấn `isResumeAvatar`, `isApplicationSnapshotAvatar` không còn được gọi trong `AdminFileReferenceRepository`. Giữ truy vấn giấy tờ xác minh và policy file hiện tại.
- Dọn các test/payload mẫu của chức năng đã bỏ, giữ kiểm tra 21 đường API cũ bị gỡ và kiểm tra quyền truy cập file. Bổ sung kiểm tra khóa tài khoản đúng actor và mở khóa không tự đổi tên, loại tài khoản hoặc trạng thái xác minh email.
- Cập nhật helper kiểm tra Admin trong `src/test/java/admincheck` để không gọi hàm sửa tên đã xóa. Chỉ biên dịch helper; không chạy helper lên DB.

Đối chiếu hash trước/sau xác nhận chỉ 9 file production riêng Admin thay đổi: 6 file bị xóa và 3 file chỉnh sửa; 453 file production còn lại giữ nguyên so với đầu đợt dọn. Các API công bố vẫn là 39 API của snapshot đã kiểm tra, không thay request/response trong lượt này.

Giữ nguyên `CompanyService`/`CompanyServiceImpl`, `AdminUpdateCompanyRequest`, toàn bộ role/permission/Auth, code Candidate/Employer, migration và resource dùng chung. Chưa commit/push/deploy hoặc restart server. Bằng chứng đợt dọn nằm ở `tools/admin-check/admin-only-cleanup/`.

Kết quả đợt dọn: **563 kiểm thử đạt**, không fail/error/skip; build JAR thành công. Số test giảm vì đã bỏ test chỉ dành cho các hàm nghỉ, đồng thời giữ/bổ sung kiểm tra của chức năng còn lại. Kiểm tra JAR xác nhận 6 class đã xóa không còn trong artifact; các class nghiệp vụ chung vẫn có. Hợp đồng 39 API Admin giữ nguyên. Không chạy DB hoặc kiểm thử tích hợp trên server thật trong lượt này.
