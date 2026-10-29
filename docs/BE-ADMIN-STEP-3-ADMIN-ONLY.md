# Phần 3 — chỉ sửa BE Admin

Ngày 27/10/2026. Yêu cầu mới nhất: không sửa phần của nhóm Employer/User hoặc BE dùng chung; mục nào cần phối hợp thì để lại. Các thay đổi mục 2 đã hoàn thành được giữ nguyên.

## Đã làm trong phạm vi Admin

- Tổng quan tài khoản chỉ trả `userId`, thông tin công ty liên quan theo quyền, thống kê tin theo quyền, thời điểm và liên kết được phép sử dụng. Không lặp toàn bộ `user`, không trả số CV, số đơn đã gửi/nhận hoặc trạng thái ứng tuyển cá nhân.
- Tổng quan công ty trả `companyId`, `postCount`, `postsByStatus`, `generatedAt`. Không lặp hồ sơ công ty và không trả số/trạng thái đơn ứng tuyển. Thiếu quyền đọc tin thì không cấp bộ đếm tin qua quyền đọc công ty.
- Hồ sơ xác minh chỉ trả `company` và `verificationRequest`. Lịch sử lấy qua API riêng `GET /api/v1/admin/company-verification-requests/{requestId}/histories`, giữ nguyên API lịch sử hiện có.
- Dùng `AdminCompanyReadService` và hai DTO mới chỉ dành cho controller Admin. Không sửa `CompanyService`/`CompanyServiceImpl` hoặc DTO mà service chung đang dùng. Những hàm Admin cũ nằm trong service chung được giữ lại để không thay đổi file của nhóm khác.
- Dashboard ứng tuyển tổng hợp được giữ nguyên. Không phục hồi các API đọc chi tiết đơn/CV cá nhân hoặc quản lý role đã gỡ ở mục 2.

API Admin vẫn có 39 action. Snapshot mới: `ADMIN-SCOPE-STEP-3-ADMIN-ONLY`. FE Admin cần tải hồ sơ tài khoản/công ty bằng endpoint detail thay cho đọc object lặp từ overview; khi cần lịch sử xác minh thì gọi endpoint lịch sử riêng. Các đường gọi User/Employer không đổi.

## Đã hoàn tác và để lại để phối hợp

Chưa triển khai bắt buộc duyệt trước khi công khai. Điều đó cần phối hợp API gửi duyệt của Employer và điều kiện tìm kiếm/chi tiết/ứng tuyển của BE chung.

Mọi sửa đổi thử trong lượt này tại Employer post service, policy công khai/ứng tuyển, SQL chiếu trạng thái tin, lịch sử kiểm duyệt dùng chung và changelog đã được khôi phục về đúng hash trước lượt làm phần 3. Các API Employer gửi duyệt, DTO/service tương ứng và migration thử đã được gỡ khỏi mã chạy chính. Không áp migration, không chạy helper lên DB, không ghi dữ liệu hoặc restart/deploy server.

Hành vi kiểm duyệt/publication hiện tại vì thế vẫn như trước phần 3; không tuyên bố các tin chưa được duyệt đã bị chặn công khai. Không tự gán trạng thái duyệt cho dữ liệu cũ.

## Đối chiếu phạm vi

So với đầu phần 3: 4 file production riêng Admin được sửa, thêm 3 file riêng Admin; 452 file production có trước còn lại giữ nguyên byte. Toàn bộ resource/migration và các file nghiệp vụ Employer/User/Auth/publication dùng chung giữ nguyên.

Bằng chứng tại `tools/admin-check/admin-step3/admin-only-scope-check.json`. Chỉ kết quả test/build sau khi hoàn tác mới được dùng để nghiệm thu phạm vi này; các log thử luồng chung trước đó không xác nhận tính năng đã triển khai.

Kiểm chứng sau hoàn tác: **573 unit/MockMvc/contract test đạt**, không lỗi hoặc bỏ qua, với chế độ kiểm tra snapshot bình thường; build JAR thành công. Giữ kiểm tra quyền cho toàn bộ 39 API Admin và kiểm tra các đường API đã gỡ ở mục 2 không hoạt động trở lại. Không chạy ứng dụng kết nối DB, không migration/seed hoặc kiểm thử ghi trên DB trong lượt này.
