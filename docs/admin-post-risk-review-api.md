# Admin AI rà soát dấu hiệu rủi ro của tin tuyển dụng

## API

`POST /api/v1/admin/posts/{id}/risk-review`

- Chỉ dành cho Admin có quyền `post_admin_read`; request không cần body.
- Đọc tin hiện tại rồi gửi các trường tuyển dụng cần thiết tới AI đã cấu hình qua `app.llm`.
- Trả `riskScore` từ 0–100, `riskLevel` (`LOW`, `MEDIUM`, `HIGH`), tóm tắt, gợi ý bước kiểm tra và danh sách dấu hiệu. Mỗi dấu hiệu có trích dẫn nguyên văn để Admin đối chiếu.
- Điểm là mức độ cần chú ý, không phải xác suất lừa đảo. Kết quả luôn yêu cầu con người quyết định.
- API không lưu kết quả và không thay đổi trạng thái tin. Admin vẫn dùng các API duyệt/từ chối/ẩn hiện có.

Ví dụ gọi: `POST {{baseUrl}}/admin/posts/68/risk-review` với Bearer access token Admin.

`503` nghĩa là AI chưa cấu hình hoặc tạm thời không sẵn sàng; `502` nghĩa là AI trả dữ liệu không hợp lệ. Swagger nhóm **Backend Admin** tự lấy hợp đồng từ controller.
