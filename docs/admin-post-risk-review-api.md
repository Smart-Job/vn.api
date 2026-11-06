# Tự động rà soát AI tin tuyển dụng cho Admin

Khi doanh nghiệp đăng tin hoặc sửa nội dung tin đang hoạt động, backend tạo trạng thái `PENDING` và gọi AI ở luồng nền sau khi giao dịch lưu tin thành công. Nếu tin được tạo dưới dạng nháp, chưa phân tích cho tới khi doanh nghiệp đăng tin.

Admin đọc kết quả qua API danh sách / chi tiết tin hiện có:

- `POST /api/v1/admin/posts/search`
- `GET /api/v1/admin/posts/{id}`

Response có trường `riskAssessment`:

- `status`: `PENDING`, `COMPLETED`, `UNAVAILABLE` hoặc `FAILED`.
- `result`: có khi `COMPLETED`, gồm `riskScore` (0–100), `riskLevel` (`LOW`, `MEDIUM`, `HIGH`), `summary`, `recommendedAction`, `findings`, `humanDecisionRequired`, `analyzedAt` và `modelVersion`.

Không cần API để Admin bấm chấm từng tin hay API batch. Điểm là mức độ cần chú ý, không phải xác suất lừa đảo. AI không duyệt, từ chối hoặc ẩn tin; Admin vẫn tự quyết định bằng các API kiểm duyệt hiện có. Nếu LLM chưa cấu hình hoặc tạm thời không sẵn sàng, trạng thái là `UNAVAILABLE`; lỗi phân tích khác là `FAILED`. Kết quả phân tích được lưu theo tin và thay bằng kết quả mới khi tin được phân tích lại.
