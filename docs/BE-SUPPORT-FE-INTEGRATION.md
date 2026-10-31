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

## Nhận cập nhật realtime

Mở SSE bằng `fetch` có header Authorization:

- Requester: `GET /api/v1/support/stream`
- Admin: `GET /api/v1/admin/support/stream`
- Gửi `Accept: text/event-stream`; không gửi token trong URL.
- Dùng access token cho đúng role. Cấu hình BE phải cho phép chính xác Origin của từng web FE.
- Native `EventSource` không gửi được Authorization header theo hợp đồng này; dùng fetch streaming.

FE xử lý event:

- `support.ready`: tải lại summary, danh sách, detail đang mở và các trang message/event còn thiếu.
- `support.changed`: đây là thông báo cần đồng bộ; tải dữ liệu mới qua REST, không dùng payload để thay toàn bộ trạng thái.
- Nếu stream đóng, kết nối lại với backoff rồi đồng bộ REST lại. `Last-Event-ID` không phải lịch sử bền vững; message và event có cursor riêng `afterSeq`.
- Message seq là chuỗi số; đừng ép sang JavaScript `Number` nếu có thể vượt giới hạn an toàn.

## Bật trên môi trường FE kiểm thử

BE cần cấu hình `support.enabled=true`, `support.realtime.enabled=true` và `support.realtime.allowed-origins` chứa chính xác các Origin FE, ví dụ `https://admin.example.com,https://employer.example.com,https://web.example.com`.

Khi có nhiều BE instance, bật thêm `SUPPORT_REALTIME_REDIS_FANOUT_ENABLED=true` và cho mọi instance dùng cùng Redis/channel. Cờ relay mặc định tắt. Swagger Admin là `/v3/api-docs/admin`; các endpoint chỉ xuất hiện khi module support đã được bật.

## Kiểm tra ghép FE

1. Đăng nhập Admin, Employer và Jobseeker bằng luồng Auth hiện có; không tạo cơ chế login/token riêng cho chat.
2. Employer hoặc Jobseeker tạo cuộc hỗ trợ; Admin thấy cuộc mới trong queue và nhận `support.changed`.
3. Admin claim cuộc trước khi reply; requester nhận message và vẫn thấy lịch sử sau khi rời rồi mở lại cuộc trò chuyện.
4. Thử reconnect SSE, hai Admin cùng mở inbox, quyền thiếu/hết hạn và refresh tab; FE phải lấy lại trạng thái bằng REST.

Bruno hiện ở repo riêng `Smart-Job/Bruno`; repo BE này không chứa collection đó, nên các request support cần được thêm/đối chiếu tại repo Bruno khi có quyền truy cập.
