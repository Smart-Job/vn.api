# Ghép trang Tổng quan Admin

Prefix `/api/v1`, Bearer access token của Admin. Dữ liệu mỗi request nằm trong `data`. Gọi song song những nhóm Admin có quyền xem. Khi một nhóm trả lỗi hoặc 403, hiển thị trạng thái riêng của nhóm đó. Số 0 là kết quả thống kê thành công.

## Bộ lọc và bốn ô tổng quan

Ví dụ chọn 01–31/10/2026. Bốn API dashboard dùng `?from=2026-10-01&to=2026-10-31&groupBy=DAY`; API thanh toán dùng `?dateFrom=2026-10-01&dateTo=2026-10-31&groupBy=DAY`. Mặc định cho trang tổng quan: chỉ gửi `groupBy=DAY` cho cả năm request. BE chọn 30 ngày gần nhất theo giờ Việt Nam. Tính đủ cả hai ngày; tối đa 366 ngày; ngày kết thúc không vượt hôm nay. Dùng `MONTH` để gộp theo tháng.

| GET | Quyền | Gắn vào giao diện |
| --- | --- | --- |
| `/admin/dashboard/accounts` | `internal_user_read` | Tổng tài khoản hiện có: `summary.total`. Dòng bên dưới: `summary.newInPeriod` đăng ký mới, chia theo `summary.newByRole`. Tổng có cả ADMIN; nếu cần chỉ hiển thị khách hàng, dùng tổng hai vai trò JOB_SEEKER và EMPLOYER từ byRole/newByRole và ghi rõ nhãn. |
| `/admin/dashboard/posts` | `post_admin_read` | Tin được tạo trong kỳ: `summary.newInPeriod`, gồm bản nháp. Mở đợt tuyển tiếp theo trên một bài cũ không tăng số tin. |
| `/admin/dashboard/applications` | `application_admin_read` | Lượt ứng tuyển trong kỳ: `summary.newInPeriod`, mỗi đơn tính một lượt theo ngày tạo, bao gồm đơn thuộc đợt mở lại. |
| `/admin/payments/stats` | `payment_admin_read` | Doanh thu: `revenueVnd`, định dạng VND, hiển thị nhãn mô phỏng từ `label`. Chỉ tính đơn SUCCESS theo paidAt. |
| `/admin/dashboard/companies` | `company_verification_read` | Số hồ sơ chờ xác minh và các hồ sơ chờ lâu nhất. |

## Việc đang chờ xử lý

Các số này luôn lấy tại thời điểm gọi. Khi mở danh sách từ thẻ, bắt đầu ở trang 0 và bỏ bộ lọc ngày của biểu đồ.

| Số trên dashboard | Bấm để xem danh sách |
| --- | --- |
| companies → `summary.pendingVerificationRequests`. Hồ sơ chờ lâu nhất ở `summary.oldestPendingRequests[0]` nếu có. | `GET /admin/company-verification-requests?status=PENDING&page=0&size=20` |
| posts → `summary.visibleHighRiskNow`. Chỉ tin đang công khai có kết quả AI COMPLETED và riskLevel HIGH. | `POST /admin/posts/search` với `{"visibleHighRiskOnly":true,"page":0,"size":20}`. Danh sách ở `data.content`, lý do ở `riskAssessment.result` theo schema AdminPostResponse. |
| payments/stats → `ordersNeedingAttentionNow`. Đơn REVIEW_REQUIRED hoặc đơn SUCCESS mua gói còn thiếu subscriptionId. | `POST /admin/payments/orders/search` với `{"needsAttention":true,"page":0,"size":20}`. Danh sách ở `data.items`. |

## Biểu đồ và bảng gói

Khi bấm ô tài khoản, tin hoặc ứng tuyển, dùng `data.series` của request tương ứng. Riêng tài khoản, biểu đồ thể hiện **đăng ký mới**. Khi bấm doanh thu, dùng `data.revenueSeries` của request thanh toán ở chế độ ngày lịch. Cả bốn chuỗi có cùng cấu trúc `{bucketStart, bucketEndExclusive, count}`, bao gồm khoảng có giá trị 0. Với doanh thu, `count` có đơn vị VND. Không gửi chung `from/to` dạng timestamp cũ của payment với các tham số ngày lịch.

Mỗi dòng trong `data.planPerformance` gồm `planCode`, `planName`, `successfulOrders` (đơn trong kỳ), `revenueVnd` (tiền trong kỳ), `activeCompaniesNow` (công ty còn thời hạn tại thời điểm gọi). FE sắp xếp theo cột người dùng chọn. Gói trả phí đang bán xuất hiện kể cả khi chưa có đơn. Gói đã ngừng bán vẫn xuất hiện nếu có giao dịch trong kỳ hoặc công ty còn sử dụng. Đăng ký do Admin tặng có thể còn hiệu lực nhưng riêng việc tặng không tạo đơn thanh toán thành công.

Nếu dữ liệu cũ có đơn SUCCESS thiếu mã gói, bảng có thêm dòng `planName="Giao dịch chưa gắn gói"`, `planCode=null` (hoặc bị lược khỏi JSON). Hiển thị dòng này để tổng doanh thu các dòng khớp `revenueVnd` trên thẻ. Đây là nhóm giao dịch lịch sử, không phải gói để mua hoặc sửa.

Swagger nhóm Admin: `/v3/api-docs/admin`. Trong Bruno mở `BackendAdmin/Dashboard`, `BackendAdmin/Posts/Search Posts` và `BackendAdmin/Admin - Payments`.
