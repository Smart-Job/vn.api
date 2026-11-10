# Chat trực tiếp doanh nghiệp – ứng viên

Phạm vi: nhắn chữ, lưu lịch sử, số chưa đọc, đã đọc và chấm xanh online. Chỉ EMPLOYER/JOB_SEEKER đã đăng nhập, đang hoạt động và xác thực email được dùng. Admin support, chat AI và thông báo hiện có là các module riêng.

## Mở chat từ hồ sơ ứng tuyển

Hai bên phải có hồ sơ ứng tuyển: ứng viên mở từ đơn của mình; employer mở từ hồ sơ gửi tới bài của mình. BE tự lấy người nhận từ applicationId, FE không truyền senderId/candidateId/companyId. Hồ sơ thuộc người khác trả 404.

Mỗi cặp employer – ứng viên có một hội thoại, dùng lại qua nhiều bài/đợt tuyển. `sourceApplicationId` là hồ sơ dùng để mở lần đầu, không thay đổi mỗi lần mở lại. Đơn đã rút/từ chối vẫn thể hiện hai bên từng có ứng tuyển; được mở chat nếu đơn, bài, công ty và các tài khoản chưa bị xóa. Tin đã đóng/hết hạn vẫn có thể trao đổi về hồ sơ cũ.

## Năm API REST

Prefix `/api/v1`, header `Authorization: Bearer <accessToken>`, `Content-Type: application/json`. Kết quả nằm trong `response.data`.

1. `POST /chat/conversations` — body `{"applicationId":123}`. Mở hoặc lấy lại hội thoại; trả Conversation có `id`, thông tin đối tác, tin cuối, số chưa đọc và các con trỏ đọc. Chưa gửi tin nhắn ở bước này.
2. `GET /chat/conversations?page=0&size=20` — hộp thư hiện tại. `data.items[]` xếp theo thời gian tin mới nhất, `totalItems` là số hội thoại. `unreadMessages` và `unreadConversations` là tổng toàn hộp thư, không chỉ trang đang xem. size từ 1 đến 100.
3. `GET /chat/conversations/{id}/messages?size=50` — lấy tối đa 50 tin mới nhất, trả theo thứ tự cũ đến mới. Thêm `beforeSequence=...` để xem tin cũ; hoặc `afterSequence=...` để lấy tin bị lỡ khi kết nối lại. Không gửi cả hai con trỏ. size từ 1 đến 100.
4. `POST /chat/conversations/{id}/messages` — body `{"clientMessageId":"UUID","content":"Nội dung tin nhắn"}`. Nội dung chữ từ 1 đến 4000 ký tự. FE tạo UUID một lần cho mỗi lần gửi, giữ cùng UUID khi thử lại. Cùng UUID/nội dung trả lại tin đã lưu; UUID cũ nhưng nội dung khác trả 409.
5. `PATCH /chat/conversations/{id}/read` — body `{"throughSequence":12}`. Đánh dấu đã đọc đến đúng tin đang hiển thị. Giá trị không âm, không vượt lastSequence. Gửi lại con trỏ cũ không làm lùi trạng thái đã đọc. Tin mới đến sau con trỏ vẫn chưa đọc.

Message gồm `id`, `conversationId`, `sequence`, `senderId`, `clientMessageId`, `content`, `createdAt`. Dùng id để chống hiển thị trùng giữa response POST và sự kiện WebSocket; dùng sequence để sắp xếp và tải bù. Dữ liệu lưu trong DB, không mất khi đổi tab/đăng nhập lại.

Conversation gồm `peerId`, `peerName`, `peerRole`, `peerAvatarFileId` nếu có, `companyId`, `companyName`, `peerOnline`, `lastSequence`, `myReadSequence`, `peerReadSequence`, `unreadCount`, `lastMessage`, `createdAt`, `updatedAt`. `lastMessage` có thể null khi vừa mở hội thoại. `peerOnline` chỉ nói kết nối chat, không khẳng định đối tác đang đọc tin.

MessagePage gồm `items`, `hasMore`, `nextBeforeSequence`, `nextAfterSequence`. Tin luôn trả từ cũ đến mới. Khi hasMore=true, dùng con trỏ cùng hướng để tải tiếp; tải bù với afterSequence thì cập nhật con trỏ sau từng trang, không nhảy thẳng đến lastSequence của hộp thư trước khi lấy đủ tin.

Lấy lịch sử không tự đánh dấu đã đọc. FE gọi read khi người dùng thật sự mở hội thoại và đã hiển thị tin. Không coi HTTP 400/401/403/404/409/500 là hộp thư rỗng.

## Một kết nối WebSocket

Đường dẫn `/ws/chat` trên cùng host BE, không có prefix `/api/v1`. Local: `ws://localhost:8080/ws/chat`; HTTPS: `wss://api.phhjob.click/ws/chat`. Đây là native WebSocket JSON, không phải Socket.IO hoặc STOMP.

Mở kết nối sau khi đăng nhập và duy trì ở cấp ứng dụng để chấm xanh còn hoạt động khi chuyển trang. Trong 10 giây đầu, frame đầu tiên phải là:

```json
{"type":"AUTH","token":"<accessToken>"}
```

Không đặt token trong URL. BE kiểm tra chữ ký, hạn dùng, đúng loại access token và trạng thái tài khoản trước khi gửi dữ liệu hoặc đánh dấu online. Refresh token bị từ chối. Một người tối đa 5 kết nối trên một instance.

Sau `ready`, FE gửi `{"type":"PING"}` mỗi 20 giây; BE trả `pong`. Mất heartbeat khoảng 60 giây thì offline. Đóng tab cuối cùng thì offline; còn tab/thiết bị kết nối thì vẫn online. Token hết hạn hoặc tài khoản bị khóa thì BE đóng socket bằng code 1008; FE dùng luồng refresh/đăng nhập hiện có rồi mở kết nối mới.

Mọi frame server đều có dạng `{"type":"...","data":...}`:

- `ready`: userId, heartbeatSeconds=20, timeoutSeconds=60. Sau ready, đồng bộ hộp thư/lịch sử để lấy tin bỏ lỡ trước lúc kết nối.
- `message.created`: data là Message đã commit vào DB. Cập nhật hộp thư, hội thoại đang mở và số chưa đọc bằng REST nếu cần.
- `conversation.updated`: data `{conversationId}` khi mở/lấy lại hội thoại; tải lại hộp thư nếu cần.
- `conversation.read`: data `{conversationId,readerId,throughSequence,unreadCount}`. unreadCount là số chưa đọc của readerId; chỉ dùng trực tiếp cho badge của chính mình khi readerId khớp tài khoản đang đăng nhập.
- `presence.changed`: data `{userId,online}`; chỉ chuyển cho người đã có hội thoại với userId đó. Chấm xanh ban đầu lấy peerOnline từ hộp thư, rồi cập nhật qua sự kiện.
- `pong`: data có serverTime.
- `error`: frame không hỗ trợ. Gửi tin/đánh dấu đã đọc qua REST; không gửi lệnh gửi tin qua socket.

Server tự xác định người nhận. FE không subscribe tùy ý bằng userId/conversationId, nên không thể nghe lén hộp thư của người khác.

Khi mạng mất: đóng/hủy interval cũ, kết nối lại có backoff. Sau AUTH/ready, gọi lại danh sách và messages?afterSequence=<sequence đã nhận>, lặp đến khi hasMore=false. WebSocket là thông báo tức thời; REST/DB là nguồn lịch sử. Nếu POST bị timeout, thử lại với cùng clientMessageId.

Hiển thị content bằng text binding của Angular/React, không chèn làm HTML. Ngày giờ createdAt là UTC ISO-8601; chuyển sang giờ Việt Nam khi hiển thị.

## Cấu hình và triển khai BE

Migration riêng `db/changelog/chat/20261110-recruitment-chat.yaml` chỉ thêm `recruitment_chat_conversations`, `recruitment_chat_messages` cùng index/ràng buộc. Không sửa bảng hội thoại AI, thông báo, hồ sơ hay dữ liệu Admin. Master changelog chỉ thêm một include ở cuối; không sửa checksum migration đã chạy.

Thư viện mới: spring-boot-starter-websocket, dùng version Spring Boot đang có. Chat có thể tắt bằng `APP_CHAT_ENABLED=false`; migration vẫn quản lý hai bảng mới. Origin mặc định cho hai web phhjob và localhost; triển khai domain khác cấu hình `APP_CHAT_ALLOWED_ORIGINS_0`, `APP_CHAT_ALLOWED_ORIGINS_1`, ... hoặc `app.chat.allowed-origins`.

Reverse proxy phải chuyển tiếp Upgrade/Connection cho `/ws/chat`, dùng HTTP/1.1 và thời gian chờ lớn hơn heartbeat. REST giữ routing `/api/v1/chat/**` như các API khác. Không cần sửa SecurityConfig/JwtService của các module hiện có: security chain mới chỉ áp dụng đúng `/ws/chat`, phần AUTH nằm trong handler.

**Bản này dùng một BE instance cho WebSocket và online.** Nếu chạy nhiều instance, cần bổ sung broker/Redis cho phân phối sự kiện và presence trước khi bật chat trên nhiều instance; chỉ sticky session không bảo đảm hai người nối cùng instance. DB vẫn lưu tin dùng chung nhưng sự kiện tức thời/chấm xanh hiện là cục bộ. Không dùng chung registry/kênh notification để tránh trộn hai loại sự kiện.

Swagger tự sinh đúng năm route trong nhóm `[Chat] Recruitment` ở `/v3/api-docs`. WebSocket là giao thức riêng, cách AUTH/sự kiện mô tả tại đây. Bruno có thư mục `Recruitment Chat`; dùng token employer và candidate tương ứng để thử hai phía.

## Kiểm thử BE

`src/test/integration/run_recruitment_chat_tests.py` tạo một PostgreSQL trống trên loopback, chạy migration chat thật, mở HTTP/WebSocket thật và dừng cluster ở cuối. Không đọc .env và không ghi DB chung. Cần Python, PostgreSQL 17 bin, JDK 21+ và Maven đã có dependency; cấu hình PG_BIN/MAVEN_CMD nếu khác máy.

Kiểm thử DB chung phải thực hiện riêng sau khi kết nối được: xác nhận schema hiện tại, chạy đúng migration chat, rồi thử bằng hai tài khoản có hồ sơ ứng tuyển thật. Kiểm thử fixture local không thay thế bước này.
