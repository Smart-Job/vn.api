# Bước 4 — Realtime cho chat hỗ trợ

Ngày 29/10/2026. Đã nối thông báo sau commit vào module REST của bước 3 và thêm hai kênh SSE được xác thực. **Chưa bật trên DB chung, chưa sửa FE/demo chính, chưa đổi proxy hoặc push GitHub.**

## 1. Quyết định transport

Dùng **SSE để nhận thông báo, REST để gửi/lấy tin**. Đây vẫn là trao đổi hai chiều của sản phẩm: cả Admin và người dùng gửi qua API đã có; mỗi bên có một stream nhận tín hiệu dữ liệu mới tức thời.

SSE được Spring MVC đang có hỗ trợ nên không cần sửa pom, thêm WebSocket/STOMP, mở handshake công khai hoặc thay SecurityConfig/JWT/WebConfig chung. Yêu cầu không tự sửa BE chung được giữ. Transport sau này có thể đổi sang WebSocket mà giữ nguyên lưu trữ, quyền, receipt và lịch sử REST.

Mặc định SSE phát trong **một instance BE**. Có thể bật relay Redis Pub/Sub riêng cho support bằng `SUPPORT_REALTIME_REDIS_FANOUT_ENABLED=true`; relay dùng Redis connection hiện có từ `CACHE_REDIS_HOST`, `CACHE_REDIS_PORT`, `CACHE_REDIS_PASSWORD`, `CACHE_REDIS_SSL`, với kênh mặc định `SUPPORT_REALTIME_REDIS_CHANNEL=smartjob:support:realtime`. Đặt cùng cấu hình trên tất cả instance để sự kiện sau commit tới các tab nối vào instance khác. Redis tạm lỗi thì request đã lưu vẫn không bị rollback; realtime có thể trễ/mất và client phải đồng bộ lại bằng REST. Không có outbox bền vững hoặc đảm bảo giao sự kiện đúng một lần.

## 2. Endpoint và quyền

- `GET /api/v1/support/stream`: Employer/Jobseeker hợp lệ, chỉ nhận thay đổi của các cuộc mình sở hữu.
- `GET /api/v1/admin/support/stream`: ADMIN thật, còn hoạt động/xác minh/chưa xóa và có support_read; nhận thay đổi hàng chờ/phân công chung. Tin nhắn của cuộc đã được giao chỉ gửi tới Admin đang phụ trách.

Cả hai yêu cầu `Authorization: Bearer <access token>`, không nhận query string, senderId, userId hoặc conversationId để chọn người nhận. Refresh token không dùng để subscribe. `Last-Event-ID` được bỏ qua vì UUID sự kiện realtime không phải cursor lưu trữ.

HTTP thành công là `text/event-stream`, không bọc từng frame trong ApiResponse. Lỗi trước khi mở stream vẫn là JSON ApiResponse (401/403/400/429/503). Header stream có `Cache-Control: no-store, no-transform`, `X-Accel-Buffering: no`. Không tạo HTTP session hoặc đưa token vào cookie/URL.

Sau bước này có **21 REST + 2 stream = 23 đường dẫn/method support**, trong đó 13 phía Admin và 10 phía requester. Nếu bật toàn bộ module, tổng Admin dự kiến là 52 gồm 39 cũ + 12 REST support + 1 stream. Khi cờ tắt, 39 API đang dùng vẫn giữ nguyên.

## 3. Payload

Hợp đồng máy đọc: [support-realtime-protocol.json](support-realtime-protocol.json). Frame không có nội dung tin, chủ đề, tên/email, ID nội bộ của người đọc, token hoặc quyền.

Khi mở kết nối:

```text
event: support.ready
data: {"protocol":"support-sse-v1","resyncRequired":true,"refreshIntervalMillis":10000}

```

Khi dữ liệu đã commit:

```text
event: support.changed
id: <UUID của sự kiện>
data: {"eventId":"<UUID>","type":"CONVERSATION_CHANGED","conversationId":"42","stateVersion":1,"lastMessageSeq":"3","lastEventSeq":"2"}

```

Các loại:

- `CONVERSATION_CHANGED`: tạo/gửi tin, nhận/chuyển/trả hàng chờ, giải quyết hoặc mở lại. Gửi cho requester sở hữu; thay đổi hàng chờ/phân công gửi tới mọi Admin có quyền; tin nhắn trong cuộc đã giao chỉ gửi tới Admin phụ trách.
- `READ_STATE_CHANGED`: chỉ các stream **cùng tài khoản và cùng loại kênh** với người vừa cập nhật mốc đọc. Không thông báo mốc đọc riêng của Admin A cho Admin B hay requester.

Heartbeat là comment `:keepalive`, không có dữ liệu nghiệp vụ. Event có thể trễ/lặp/đảo thứ tự hoặc bị lỡ; FE dùng chúng để gọi REST lấy lại trạng thái thật, không dùng frame để tự tạo message hoặc tự nhảy mốc đã đọc.

## 4. Sau commit và khi kênh thông báo lỗi

`SupportChangePublisher` chỉ đăng ký callback trong transaction của lệnh. Callback phát event sau khi commit; rollback không phát. Replay receipt không phát thêm thông báo và không ghi thêm tin.

`SupportStreamBroker` nhận event rồi đưa vào hàng đợi có giới hạn; việc kiểm JWT/đọc quyền/gửi stream chạy ở worker riêng. Không đợi mạng hoặc nhận ack của FE trong transaction ghi tin. Lỗi listener/kênh thông báo không biến một tin đã commit thành response "gửi thất bại".

Mỗi frame được kiểm lại chữ ký/loại access token, tài khoản và quyền hiện hành trước khi gửi. Token hết hạn, tài khoản bị khóa/xóa hoặc Admin mất support_read thì stream ngừng gửi và được dọn. Ngoài kiểm ở mỗi frame, có heartbeat kiểm tra khi không có hoạt động; stream cũng có deadline không vượt hạn token hoặc lease cấu hình.

Ngữ cảnh đăng nhập được giữ trong **request attribute** riêng để Servlet hoàn tất async/error dispatch sạch; không lưu thành session và không dùng ngữ cảnh cũ đó làm bằng chứng cấp quyền cho frame. Mất quyền khi đồng thời với lần kiểm tra cuối vẫn có giới hạn thời điểm kiểm quyền như bước 2; không tự thêm cơ chế thu hồi/khóa toàn cục của BE chung.

Đóng tab/mất mạng được phát hiện khi ghi heartbeat; hoàn tất/lỗi/timeout đều bỏ stream khỏi registry, bỏ token tham chiếu và hủy tác vụ hết hạn. Lifecycle của broker đóng stream trước khi Tomcat graceful shutdown đợi request, tránh giữ server ở trạng thái chờ kết nối dài.

## 5. Kết nối lại và lấy phần thiếu

FE phải dùng **fetch streaming có Authorization header**. Native EventSource không đáp ứng cách truyền header này; không chuyển token thành query param để dùng EventSource.

Thuật toán client cho bước 5:

1. Mở stream bằng access token hiện có, credentials=omit và AbortController. Khi logout/đổi tài khoản/refresh token, hủy stream cũ trước khi mở stream mới; dùng luồng Auth hiện có, không thêm mật khẩu vào chat.
2. Mỗi `support.ready`, kể cả reconnect: tải summary, danh sách và detail cuộc đang xem. Lấy message qua afterSeq=mốc cuối đã nạp; tiếp tục từng trang đến hasNewer=false. Event lifecycle dùng cursor riêng.
3. Khi nhận `support.changed`, gộp các lần refresh gần nhau và gọi REST. Không ghi đè detail mới bằng stateVersion cũ; loại trùng message bằng id/seq. UUID SSE không dùng làm afterSeq.
4. Khi stream đứt/EOF, reconnect với backoff có jitter khoảng 1–30 giây. 401 thì làm mới access token qua Auth có kiểm soát rồi mở lại; 403 thì ngừng và cập nhật quyền giao diện; 429 thì đợi/đóng tab cũ, không lặp liên tục.
5. Khi màn chat mở, refresh REST định kỳ khoảng 10 giây và lúc tab trở lại foreground để xử lý notify bị lỡ hoặc event ở instance khác. Vẫn giữ draft khi mạng lỗi.
6. Chỉ PUT read-state khi tin thực sự đã được nạp/hiển thị liên tục. Nhận SSE, kết nối lại hoặc refresh summary không tự đánh dấu đã đọc.

Bước này kiểm chứng BE lưu đủ lịch sử và cursor để phục hồi, cùng cờ resync trong stream. **Chưa gắn thuật toán client vào các FE hiện tại**; phần màn hình/demo hai phiên thuộc bước 5.

## 6. Cờ bật, origin và giới hạn

Phải có cả `support.enabled=true` và `support.realtime.enabled=true`. Thiếu một trong hai thì không tạo controller/broker/timer/worker realtime. Cờ REST và realtime mặc định đều tắt khi chưa có cấu hình riêng.

Ví dụ property cho môi trường riêng đã chuẩn bị schema/quyền:

```properties
support.enabled=true
support.realtime.enabled=true
support.realtime.allowed-origins=https://admin.example.invalid,https://employer.example.invalid,https://jobseeker.example.invalid
```

Allowed origins phải chính xác scheme/host/port, không wildcard/path/query/fragment. Header Origin có mặt mà không nằm trong danh sách thì 403. Danh sách mặc định rỗng: chặn mọi Origin được gửi; client server-to-server không gửi Origin vẫn phải có token hợp lệ. Không suy luận quyền từ tên miền.

Giới hạn mặc định:

- 200 stream trên một instance, tối đa 4 cho một tài khoản.
- 32 frame chờ mỗi kết nối; worker 4 thread và queue tối đa 256 task.
- Heartbeat 5 giây; một kết nối tối đa 5 phút hoặc hạn access token, tùy mốc nào đến trước.
- Chậm/đầy queue thì đóng kết nối đó và để client reconnect/resync; không tích lũy message history trong RAM.

Các property điều chỉnh nằm dưới `support.realtime`: max-connections, max-connections-per-user, max-pending-per-connection, sender-threads, sender-queue-capacity, heartbeat-millis, max-connection-millis. Giá trị quá giới hạn an toàn bị từ chối lúc khởi tạo.

Không bật các cờ này trên DB chung trước khi migration đã chạy qua quy trình deploy, các quyền đã được cấp có chủ đích, và origin/proxy đã được xác nhận. Changelog đã được đăng ký trong nhánh Admin của Liquibase, nhưng chưa chạy trên DB nào. Proxy thực tế cần kiểm tra streaming không bị buffer và read timeout phù hợp; code chỉ gửi header gợi ý, chưa sửa cấu hình deploy của nhóm.

## 7. Phạm vi thay đổi và kiểm thử

Phần SSE chỉ sửa/thêm trong module support, các test support và runner của module; thêm tài liệu này cùng protocol JSON. Changelog support được include riêng trong nhánh Admin Liquibase; không sửa pom, JWT, SecurityConfig, WebConfig, User/Company/Post/Application/Resume, role grants, Bruno hoặc FE/demo của người khác.

Kiểm thử gồm HTTP server/Tomcat thật trên random loopback port với JWT ký bằng key fixture riêng; kiểm quyền/định tuyến/expiry/reconnect/cleanup/origin/query/giới hạn; client chậm đầy queue; token hết hạn khi đang chờ kiểm quyền; transaction commit/rollback thực tế trên PostgreSQL riêng và REST cursor khôi phục notify bị lỡ. Chạy bằng:

```text
python src/test/integration/check_support_step3.py --all
```

Runner đã chọn toàn bộ `Support*Test` khi chạy riêng module; `--all` chạy toàn dự án và package. Cluster PostgreSQL được tạo mới và dừng trong finally; không dùng application DB config hoặc seed job.

Kết quả ngày 29/10/2026 (trước thay đổi định tuyến sau đó): **670 kiểm thử toàn dự án đạt, 0 failure/error/skipped**, gồm 93 kiểm thử support. Trong đó có 26 bài PostgreSQL, 52 boundary HTTP REST, 8 bài HTTP SSE/Tomcat thật, 2 bài queue/expiry cạnh tranh và 5 bài cờ tắt/cấu hình. JAR package/repackage thành công; 14 response fixture REST vẫn khớp hợp đồng bước 2. Log cuối không còn lỗi async SecurityContext/response đã commit hoặc timeout graceful shutdown đã phát hiện trong lần kiểm thử đầu.

Kiểm tra tiếp ngày 30/10/2026: 96 kiểm thử support đạt trên PostgreSQL tạm trước khi thêm bài Redis opt-in. Hai bài Redis sau đó đạt với Redis 7.4 thật; một bài dùng hai Lettuce client độc lập, bài còn lại chạy hai Spring BE context/HTTP port riêng và xác nhận Admin nối instance B nhận SSE do instance A phát. Không dùng DB ứng dụng; Redis container tạm đã dừng. Đây xác nhận relay đa instance ở môi trường local, chưa xác nhận cấu hình hoặc triển khai production.

## 8. Còn lại để triển khai thật

- Chạy migration trên đúng môi trường theo quy trình đã duyệt; chọn và cấp ba quyền support cho Admin/role phù hợp; bật đúng cờ và allowlist origin.
- Nếu chạy nhiều instance, cấu hình chung `CACHE_REDIS_*`, bật `SUPPORT_REALTIME_REDIS_FANOUT_ENABLED=true` và dùng cùng `SUPPORT_REALTIME_REDIS_CHANNEL` trên mọi instance.
- Bước 5: demo hai phiên và tích hợp client nhận/resync vào đúng phạm vi FE được phép.
- Bước 6: hoàn thiện Swagger/Bruno cho REST và stream; biểu diễn chính xác các biểu thức quyền kết hợp của Admin.
- Bước 7: nhánh/PR và proxy production. Relay Redis đã có nhưng chưa bật/kiểm chứng trên hạ tầng production. Chưa push hoặc deploy chỉ từ bước này.

Cơ sở kỹ thuật: [Spring MVC async/SSE](https://docs.spring.io/spring-framework/reference/6.2/web/webmvc/mvc-ann-async.html), [MDN SSE](https://developer.mozilla.org/en-US/docs/Web/API/Server-sent_events/Using_server-sent_events), [Spring transaction events](https://docs.spring.io/spring-framework/reference/6.2/data-access/transaction/event.html). Không thêm dependency chỉ từ tài liệu tham khảo.
