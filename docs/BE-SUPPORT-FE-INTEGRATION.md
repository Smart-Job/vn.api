# FE ghép chat hỗ trợ với BE

Tài liệu này ghi các điểm FE cần để kết nối trực tiếp với API hiện có trong `org.backend.support`.

## Ai gọi API nào

- Jobseeker và tài khoản Employer dùng nhóm requester. Employer đại diện công ty; không gửi `companyId` hay `requesterId`, BE tự lấy danh tính từ access token.
- Admin dùng nhóm `/api/v1/admin/support/**`. Admin phải là tài khoản ADMIN còn hoạt động và có quyền phù hợp.
- Mọi request REST gửi `Authorization: Bearer <access-token>`. Không dùng refresh token.

## REST API

Requester:

- `GET /api/v1/support/summary`
- `GET /api/v1/support/conversations?statusGroup=ALL&page=0&size=20`
- `POST /api/v1/support/conversations` — tạo yêu cầu và tin nhắn đầu tiên
- `GET /api/v1/support/conversations/{conversationId}`
- `GET /api/v1/support/conversations/{conversationId}/messages?afterSeq={seq}&limit=50`
- `POST /api/v1/support/conversations/{conversationId}/messages`
- `PUT /api/v1/support/conversations/{conversationId}/read-state`
- `GET /api/v1/support/conversations/{conversationId}/events?afterSeq={seq}&limit=50`
- `POST /api/v1/support/conversations/{conversationId}/reopen`

Admin:

- `GET /api/v1/admin/support/summary`
- `GET /api/v1/admin/support/conversations?view=ALL&page=0&size=20`
- `GET /api/v1/admin/support/assignees?page=0&size=20` — cần `support_manage`
- `GET /api/v1/admin/support/conversations/{conversationId}`
- `GET /api/v1/admin/support/conversations/{conversationId}/messages?afterSeq={seq}&limit=50`
- `POST /api/v1/admin/support/conversations/{conversationId}/messages`
- `PUT /api/v1/admin/support/conversations/{conversationId}/read-state`
- `GET /api/v1/admin/support/conversations/{conversationId}/events?afterSeq={seq}&limit=50`
- `POST /api/v1/admin/support/conversations/{conversationId}/claim`
- `POST /api/v1/admin/support/conversations/{conversationId}/release`
- `POST /api/v1/admin/support/conversations/{conversationId}/assign`
- `POST /api/v1/admin/support/conversations/{conversationId}/resolve`

Xem schema request/response và các quyền chi tiết tại Swagger. Response REST dùng envelope chung `{ success, statusCode, message, data }`. Khi gửi lệnh có thay đổi trạng thái hoặc gửi tin, giữ nguyên `commandId` khi retry để BE nhận ra request lặp; dùng `stateVersion` mới nhất theo schema Swagger.

## Làm mới dữ liệu

Chat hiện chỉ dùng REST, chưa có kết nối realtime. Sau khi gửi/nhận tin hoặc quay lại tab, FE tải lại danh sách và tin nhắn bằng các API ở trên. Khi màn hình đang mở, FE có thể gọi lại API theo chu kỳ phù hợp; không gọi API quá dày.

Message seq là chuỗi số; đừng ép sang JavaScript `Number` nếu có thể vượt giới hạn an toàn. Swagger Admin là `/v3/api-docs/admin`; endpoint chat chỉ xuất hiện khi `support.enabled=true`.

## Kiểm tra ghép FE

1. Đăng nhập Admin, Employer và Jobseeker bằng luồng Auth hiện có; không tạo cơ chế login/token riêng cho chat.
2. Employer hoặc Jobseeker tạo cuộc hỗ trợ; Admin tải danh sách để thấy cuộc mới.
3. Admin xử lý cuộc rồi trả lời; requester tải lại tin nhắn để thấy phản hồi và lịch sử vẫn còn sau khi rời rồi mở lại trang.
4. Kiểm tra quyền thiếu/hết hạn và refresh tab; FE tải lại trạng thái từ REST.

Bruno hiện ở repo riêng `Smart-Job/Bruno`; repo BE này không chứa collection đó, nên các request support cần được thêm/đối chiếu tại repo Bruno khi có quyền truy cập.
