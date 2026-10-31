# Bước 2 — Thiết kế dữ liệu và API chat hỗ trợ V1

Ngày 29/10/2026. Phát triển từ [nghiệp vụ bước 1](BE-SUPPORT-STEP-1-BUSINESS-SCOPE.md) theo yêu cầu làm bước 2. **Đây là thiết kế để triển khai bước 3, chưa phải chức năng đã chạy.** Không tạo bảng, cấp quyền, thay API hiện có, kết nối DB, cập nhật Bruno thật hoặc push GitHub trong bước này.

Hợp đồng có thể đọc bằng công cụ: [support-api-design.openapi.json](support-api-design.openapi.json). Tất cả operation có `x-design-only: true`; đây không phải `/v3/api-docs` do ứng dụng sinh ra.

## 1. Quyết định chính

- Một module `org.backend.support` phục vụ Admin hỗ trợ Employer/Jobseeker. Hai loại người yêu cầu dùng chung API `/api/v1/support/**`; phía Admin dùng `/api/v1/admin/support/**`.
- Chỉ người yêu cầu sở hữu cuộc hỗ trợ và Admin có quyền đọc được truy cập. Nhân sự cùng công ty không được chia sẻ cuộc chat.
- Giữ ba trạng thái `OPEN`, `IN_PROGRESS`, `RESOLVED`; một cuộc chưa giải quyết mỗi tài khoản; đúng một Admin phụ trách khi đang xử lý.
- Dự kiến **5 bảng riêng**, **21 API mới: 9 phía người yêu cầu và 12 phía Admin**. Không cần bảng participants vì V1 chỉ có một chủ cuộc, một người phụ trách và quyền đọc hộp thư theo Admin.
- Bước 3 làm REST, lưu trữ, phân quyền, cạnh tranh và kiểm thử. Bước 4 thêm thông báo realtime; việc gửi/lấy lịch sử vẫn qua REST để có một luồng lưu tin duy nhất.
- `stateVersion` chỉ thay đổi khi trạng thái/phân công đổi. Tin nhắn có `seq` riêng. Như vậy hai bên nhắn qua lại không liên tục làm form quản trị hết hạn.
- `commandId` chống lặp cho các POST tạo/gửi/chuyển trạng thái. Đánh dấu đã đọc dùng PUT tăng mốc đơn điệu, không cần commandId.
- Lưu trữ bằng repository SQL/JDBC riêng và model thuần của support; chưa thêm JPA entity vào phần scan chung. Cách này hỗ trợ khóa/partial index PostgreSQL và tắt module khi schema chưa được phép tích hợp, không làm Hibernate validate các bảng support chưa có.
- 39 API Admin cũ giữ nguyên hợp đồng. Sau khi toàn bộ module được triển khai, dự kiến tổng **51 API Admin**, cộng 9 API cho người yêu cầu. Hiện tại vẫn chỉ có 39 API Admin đã triển khai.

## 2. Căn cứ mã nguồn và giới hạn tích hợp

Các nhận xét trong đoạn này là hiện trạng source đã đọc, không phải yêu cầu sửa chúng:

- `SecurityConfig` bảo vệ `/api/v1/admin/**` bằng `AdminRequestAuthorizationManager`; đường dẫn khác mặc định cần đăng nhập. Vì thế REST `/support/**` không cần thêm vào danh sách public.
- `JwtAuthenticationFilter` nạp tài khoản/quyền cho từng request, yêu cầu active và emailVerified. `User` được soft-delete qua `is_deleted`; không đọc được bằng repository thông thường thì không cho chat.
- `CurrentUserPrincipal.role()` là loại tài khoản thật. Không lấy `ROLE_ADMIN` từ một role tùy chỉnh làm bằng chứng là Admin.
- `AdminAccessPolicy.beginMutation()` dùng khóa toàn cục của quản trị và có kiểm tra deployment role. Không gọi nó cho mọi tin nhắn. Module hỗ trợ có policy riêng, đọc lại quyền hiện hành, không sửa policy/role của luồng khác.
- `PermissionSeedingJob` có danh sách enum cố định; tự thêm enum mới không có nghĩa quyền sẽ được tạo/cấp cho Admin.
- `ApiResponse`, `PageResponse` và `BaseException.withData()` đã đáp ứng response/lỗi có dữ liệu. Không cần sửa envelope hoặc global exception handler để thêm chat.
- `db.changelog-master.yaml` include hai nhánh business/admin; thay include để triển khai schema hỗ trợ là một điểm tích hợp cần phối hợp.
- Group Swagger Admin hiện dùng `/api/v1/admin/**`. Customizer cũ chỉ hiểu một biểu thức `hasAuthority(...)`; quyền kết hợp của chat cần tài liệu riêng có thứ tự rõ ràng, không được vô tình mất yêu cầu `support_read`.

## 3. Dữ liệu — 5 bảng của module

Kiểu ID dùng `bigint` cho bản ghi/User hiện có, UUID cho commandId, `timestamptz` cho thời gian server. Các giá trị bigint và seq được serialize thành **chuỗi số thập phân** trong API chat để FE JavaScript không làm tròn ID. `stateVersion` là số nguyên không âm; `unreadCount` là số đếm. Không thay cách serialize của API cũ.

### 3.1. `support_conversations`

- `id`: PK, bigint identity.
- `requester_id`: FK `users.id`, bắt buộc; bất biến.
- `requester_type`: snapshot `EMPLOYER` hoặc `JOB_SEEKER` lúc tạo; không dùng snapshot để cấp quyền hiện tại.
- `requester_display_name`: snapshot tên tối thiểu để vẫn hiểu lịch sử khi tài khoản soft-delete; không lưu email/password/token.
- `subject`: varchar(120), không rỗng sau trim.
- `category`: `ACCOUNT`, `COMPANY_VERIFICATION`, `JOB_POST`, `APPLICATION`, `RESUME`, `OTHER`; bất biến trong V1.
- `status`: `OPEN`, `IN_PROGRESS`, `RESOLVED`.
- `assigned_admin_id`: FK `users.id`, nullable; khi RESOLVED có thể giữ người cuối cùng để hiển thị. Khi mở lại/trả hàng chờ thì xóa.
- `state_version`: bigint, bắt đầu 0; tăng đúng 1 cho mỗi claim/release/assign/resolve/reopen có thay đổi.
- `last_message_seq`, `last_event_seq`: bigint, ban đầu 0 trước khi thêm bản ghi con; tăng trong cùng transaction. Tạo thành công đã có tin seq=1 và sự kiện seq=1.
- `last_message_at`, `last_activity_at`: thời gian server; activity gồm tin và chuyển trạng thái. Đọc lịch sử/đánh dấu đã đọc không cập nhật activity.
- `queue_entered_at`: thời điểm gần nhất vào OPEN; dùng ưu tiên chờ lâu, không bị đẩy xuống chỉ vì người dùng gửi thêm tin.
- `resolved_at`, `resolved_by`: nullable khi chưa RESOLVED. Tóm tắt quyết định lưu trong event, không lặp cả nội dung vào conversation.
- `created_at`, `updated_at`: thời gian server. Không thêm soft-delete hoặc API xóa cuộc hỗ trợ trong V1.

Ràng buộc: OPEN phải chưa có assignee; IN_PROGRESS phải có assignee; RESOLVED phải có resolved_at/resolved_by; các trạng thái còn lại phải chưa có resolved_at/resolved_by. Seq/version không âm. FK không cascade xóa từ users; soft-delete tài khoản vẫn giữ lịch sử. Nếu hệ thống bổ sung hard-delete tài khoản sau này, phải thiết kế lưu giữ/ẩn danh trước khi chạy, không tự xóa dây chuyền chat.

### 3.2. `support_messages`

- `id`: PK bigint identity; định danh bất biến để FE loại trùng.
- `conversation_id`: FK conversation, bắt buộc.
- `seq`: thứ tự tăng liên tục trong cuộc, unique `(conversation_id, seq)`. Không dùng ID toàn cục hoặc đồng hồ FE thay thế seq.
- `sender_id`: FK users; server lấy từ principal đã kiểm tra, client không truyền.
- `sender_type`: snapshot `ADMIN`/`EMPLOYER`/`JOB_SEEKER` lúc gửi; `sender_display_name` là snapshot tối thiểu.
- `content`: text thuần, trim, 1–2.000 ký tự theo cùng quy tắc Java validation đã công bố. Không render như HTML. Không có URL file hoặc attachment.
- `created_at`: server time; không có updated_at, sửa/xóa/thu hồi.

Message chỉ chứa tin người thật. Nhận/chuyển/đóng cuộc là event, không giả lập thành tin Admin và không làm tăng unread.

### 3.3. `support_read_states`

- PK `(conversation_id, reader_id)`; reader là chủ cuộc hoặc Admin có support_read tại thời điểm cập nhật.
- `last_read_message_seq`: bigint không âm, mặc định 0.
- `updated_at`: thời điểm cập nhật mốc thực sự tăng, không phải bằng chứng đối phương online/đọc lúc này.

Chưa có row nghĩa là mốc 0. Tạo row khi người đó thực sự cập nhật, không tạo trước cho mọi Admin × mọi cuộc.

Unread chỉ xét message có `seq > last_read_message_seq` từ phía còn lại: với Admin, V1 **chỉ đếm tin của requester**, không đếm tin Admin khác dù sender_id khác reader_id; với requester, chỉ đếm tin ADMIN. Không đếm tin tự gửi hoặc event. Các trang/query/summary phải dùng cùng công thức này.

Không có read receipt công khai cho phía bên kia trong V1. Response chỉ chứa mốc đọc của người đang gọi; không tiết lộ danh sách Admin đã xem cuộc chat.

### 3.4. `support_events`

- `id`: PK bigint; `conversation_id`: FK; `seq`: thứ tự sự kiện, unique `(conversation_id, seq)`.
- `type`: `CREATED`, `CLAIMED`, `RELEASED`, `ASSIGNED`, `RESOLVED`, `REOPENED`.
- `actor_id`, `actor_type`, `actor_display_name`: danh tính server + snapshot tối thiểu.
- `from_status`, `to_status`, `previous_assignee_id`, `new_assignee_id`: dữ liệu thay đổi, nullable phù hợp loại event; tên người phụ trách cũ/mới có snapshot tối thiểu để đọc lịch sử.
- `reason`: 1–500 ký tự khi release/assign; `resolution_summary`: 1–500 khi resolve; các trường này không được dùng như ghi chú nội bộ bí mật vì requester có quyền đọc event đã lược bỏ metadata.
- `state_version_after`, `related_message_id` (tin đầu/tin mở lại nếu có), `created_at`.

Event bất biến, ghi cùng transaction với thay đổi; không có API sửa/xóa event. Requester thấy loại sự kiện, tên hiển thị, trạng thái và nội dung giải thích; không thấy userId nội bộ của Admin, permission, request hash hoặc thông tin role. Admin chỉ thấy các ID phục vụ quản lý, không thấy token/email nội bộ.

### 3.5. `support_command_receipts`

- PK `(actor_id, command_id)`; `command_id`: UUID do FE tạo một lần cho một thao tác và giữ nguyên khi retry.
- `operation`: tên action; `target_conversation_id`: nullable cho CREATE, tham chiếu cuộc đích trong các action khác.
- `request_hash`: SHA-256 của operation + target + JSON chuẩn hóa các trường nghiệp vụ, gồm expectedStateVersion nếu action có. Chuẩn hóa trim trước, sắp khóa cố định; không đưa JWT vào hash.
- `result_conversation_id`, `result_message_id`, `result_event_id`: FK/reference kết quả đã lưu, tùy action.
- `result_snapshot`: jsonb chỉ chứa trạng thái/phân công/stateVersion/seq tại thời điểm thành công. Không lưu token, lỗi SQL, body request hay bản sao toàn bộ hội thoại.
- `created_at`: commit của lệnh thành công. V1 giữ receipt cùng vòng đời dữ liệu cuộc hỗ trợ; không tự xóa sau vài phút làm mất bảo vệ retry.

Chỉ lưu thành công, cùng transaction với dữ liệu. Lệnh thất bại rollback thì không có receipt "đang xử lý" bị treo. Reply vẫn lấy text bất biến từ message, không phải lưu text lần hai ở receipt.

## 4. Ràng buộc, index và khóa

Unique một cuộc đang mở phải được DB bảo vệ, không chỉ `exists()` trong Java. Mẫu SQL thiết kế, **không phải migration để chạy**:

```sql
CREATE UNIQUE INDEX uq_support_one_unresolved_requester
ON support_conversations (requester_id)
WHERE status IN ('OPEN', 'IN_PROGRESS');
```

Index đọc dự kiến: `(requester_id, last_activity_at DESC, id DESC)` cho lịch sử cá nhân; `(status, queue_entered_at, id)` cho hàng chờ; `(assigned_admin_id, status, last_activity_at DESC, id DESC)` cho phần tôi phụ trách; `(last_activity_at DESC, id DESC)` cho toàn hộp thư; unique `(conversation_id, seq)` ở messages/events; PK read_states và receipts như trên. Filter cần phân công lại được tính từ trạng thái/quyền thật của assignee, không lưu flag lâu ngày bị sai. Chưa thêm full-text/trigram hoặc index cho mọi filter khi chưa có query plan.

### Thứ tự transaction cho một POST

1. Xác thực principal/actor type và quyền endpoint. Người yêu cầu đoán ID cuộc khác nhận 404, không tiết lộ nội dung/owner.
2. Lấy **khóa transaction riêng của support theo actor_id** bằng PostgreSQL advisory lock có namespace riêng, rồi kiểm tra lại quyền/tài khoản. Không dùng global AdminMutationLock; không khóa/cập nhật row User chỉ để gửi chat. Actor bigint được ánh xạ bằng hash vào khóa 2 số nguyên có namespace dành riêng; va chạm hash chỉ được phép làm chờ thêm, không quyết định danh tính/quyền. Chốt hằng namespace và kiểm tra không trùng ở bước 3.
3. Tìm receipt `(actor, commandId)`. Có cùng fingerprint thì trả kết quả cũ với replayed=true, sau kiểm tra quyền đọc hiện tại và quyền action. Khác fingerprint thì 409 `SUPPORT_COMMAND_REUSED`. Replay không tạo lại tin/event hoặc thực thi lại chuyển trạng thái. Không yêu cầu trạng thái/phân công hiện tại vẫn giống lúc thực thi để nhận kết quả của chính lệnh đã lưu.
4. Với action trên cuộc có sẵn, khóa row conversation `FOR UPDATE`, kiểm tra lại owner/phân công/trạng thái, eligibility của requester/assignee và expectedStateVersion khi cần.
5. Tạo/cập nhật bảng support, message/event/receipt trong một transaction; thực thi SQL và kiểm tra constraint trước khi báo thành công. Không gọi dịch vụ email, mạng hoặc đợi broker trong lúc giữ khóa.
6. Commit rồi mới thông báo. Bước 3 chưa cần broker hoặc WebSocket. Nếu vi phạm unique do tranh chấp thì rollback toàn bộ, ánh xạ lỗi support cụ thể ở ngoài transaction thất bại; không query tiếp trong transaction PostgreSQL đã lỗi.

Actor lock đứng trước conversation lock. Không khóa thêm actor thứ hai khi assign; không khóa nhiều conversation trong một action. Mọi đường ghi message/claim/assign/release/resolve/reopen đều phải dùng cùng conversation lock để cuộc chạy nhiều instance vẫn nhất quán. Read-state chỉ upsert mốc tăng, không khóa ngược actor/conversation sau khi đã giữ read-state row.

Hai tab cùng requester được actor lock nối tiếp, partial unique là chốt cuối. Hai Admin khác nhau claim cùng cuộc được conversation lock nối tiếp; chỉ một thành công. Create thấy cuộc đang được resolve nhưng chưa commit có thể trả 409 và yêu cầu tải lại; không được tạo lách qua unique.

### Version và gửi đồng thời

- Tạo bắt đầu `stateVersion=0`; claim/release/assign/resolve/reopen tăng version và thêm event.
- Admin POST message phải có expectedStateVersion; nếu đã chuyển người/đóng/mở lại thì trả 409 trước khi lưu. Hai tin đồng thời trên cùng version đều được lưu theo seq nếu trạng thái/phân công không đổi.
- Requester POST message cũng có expectedStateVersion. Một thay đổi phân công xảy ra đồng thời có thể khiến tin bị 409; FE giữ draft, tải detail và yêu cầu gửi lại bằng commandId mới sau khi người dùng xem trạng thái. Không tự gửi vào cuộc đã RESOLVED.
- Resolve có thêm `expectedLastMessageSeq`: nếu người dùng vừa gửi tin mới mà Admin chưa xem, không đóng âm thầm. Tin gửi sau khi resolve khóa/commit xong bị 409, draft được giữ.
- Retry nguyên request dùng commandId cũ đi qua receipt trước version check: không tạo tin trùng dù version đã đổi sau lần gửi trước.
- Assign cho chính assignee hiện tại là 409 `SUPPORT_NO_STATE_CHANGE`, không thêm event/version; hai command khác nhau không giả vờ thành công như đã phân công lần nữa.

### Quyền/tài khoản thay đổi đồng thời

Nạp mới eligibility sau khi chờ khóa, không tái dùng entity/permission đã được filter nạp trước lúc chờ. Quyền bị thu hồi hoặc tài khoản bị khóa đã commit **trước điểm kiểm tra quyền cuối** thì lệnh phải bị từ chối. Với thao tác quyền xảy ra đồng thời sau điểm đó, lệnh đang thực hiện có thể hoàn tất theo lần kiểm tra đã thành công; không hứa cơ chế thu hồi tuyệt đối giữa mọi transaction khi chưa có khóa chung với hệ thống tài khoản/role. Nếu dự án yêu cầu mọi lệnh chat phải dừng ngay tại commit thu hồi, cần phối hợp cơ chế khóa/revocation với BE chung trước khi triển khai, không âm thầm sửa module khác.

## 5. Danh sách API mới

Bearer access token theo Auth hiện có. Dùng HTTP 200 + `ApiResponse.success` khi thành công, kể cả tạo/gửi, để thống nhất envelope/statusCode hiện có. Không dùng refresh token cho API chat. ID/seq trong payload và path/query là chuỗi số dương; cursor có thể là "0"; UUID commandId phải hợp lệ.

### 5.1. Phía người yêu cầu — 9 API

Actor phải là EMPLOYER/JOB_SEEKER còn hợp lệ; mọi tài nguyên bị giới hạn bởi requester_id=principal.id, không nhận requesterId/companyId từ client.

1. `GET /api/v1/support/conversations`: danh sách của tôi; statusGroup=ALL/ACTIVE/RESOLVED, category tùy chọn, page mặc định 0, size mặc định 20/tối đa 100. Sort lastActivityAt DESC, id DESC; PageResponse chuẩn.
2. `POST /api/v1/support/conversations`: commandId, subject, category, content. Tạo OPEN + message đầu + event CREATED + receipt atomically. Nếu đã có cuộc chưa giải quyết thì 409, data có existingConversationId của chính người gọi; không tự bỏ/gửi tin đầu vào cuộc khác.
3. `GET /api/v1/support/conversations/{conversationId}`: detail tối thiểu, quyền hành động, read-state của tôi; không trả toàn bộ lịch sử.
4. `GET /api/v1/support/conversations/{conversationId}/messages`: lịch sử bằng cursor seq.
5. `POST /api/v1/support/conversations/{conversationId}/messages`: commandId, expectedStateVersion, content. Chỉ OPEN/IN_PROGRESS; tác giả lấy từ phiên.
6. `PUT /api/v1/support/conversations/{conversationId}/read-state`: lastReadMessageSeq; chỉ cập nhật reader hiện tại.
7. `GET /api/v1/support/conversations/{conversationId}/events`: lịch sử trạng thái bằng cursor event seq; response requester đã bỏ metadata quản trị.
8. `POST /api/v1/support/conversations/{conversationId}/reopen`: commandId, expectedStateVersion, content. Chỉ owner của RESOLVED, chưa có cuộc ACTIVE khác. Ghi tin mới + event REOPENED + reset assignee, trạng thái OPEN trong cùng transaction.
9. `GET /api/v1/support/summary`: activeConversationId hoặc null, unreadConversationCount và unreadMessageCount trên **tất cả cuộc sở hữu**, kể cả RESOLVED còn tin chưa đọc. Không cộng số unread từ một trang để giả tổng.

### 5.2. Phía Admin — 12 API

Tất cả yêu cầu actor ADMIN hợp lệ và `support_read`. Những quyền ghi dưới đây là **thêm vào**, không thay thế support_read.

1. `GET /api/v1/admin/support/conversations`: view=ALL/OPEN/MINE/NEEDS_REASSIGNMENT/RESOLVED; requesterType, category, keyword tùy chọn; page/size như trên. MINE gồm IN_PROGRESS của chính Admin, RESOLVED ở view riêng. OPEN sort queueEnteredAt ASC/id ASC; các view khác lastActivityAt DESC/id DESC. Keyword 1–100 ký tự tìm chủ đề hoặc tên hiển thị hiện có của requester; tên snapshot fallback khi soft-delete; không tìm nội dung CV/đơn, email/password hoặc toàn bộ tin nhắn.
2. `GET /api/v1/admin/support/conversations/{conversationId}`: detail + capability riêng của Admin hiện tại + requesterAvailable và needsReassignment; không kéo CV/đơn/hồ sơ công ty.
3. `GET /api/v1/admin/support/conversations/{conversationId}/messages`: cùng quy tắc cursor, chỉ support_read.
4. `POST /api/v1/admin/support/conversations/{conversationId}/messages`: thêm support_reply; phải là assignee hiện tại, IN_PROGRESS và requester còn hợp lệ. commandId, expectedStateVersion, content.
5. `PUT /api/v1/admin/support/conversations/{conversationId}/read-state`: support_read đủ; không cần support_reply, cập nhật reader hiện tại.
6. `GET /api/v1/admin/support/conversations/{conversationId}/events`: lịch sử hỗ trợ phục vụ quản lý; không trả receipt/hash/token.
7. `POST /api/v1/admin/support/conversations/{conversationId}/claim`: thêm support_reply; OPEN → IN_PROGRESS, tự lấy Admin từ phiên; không nhận assignedAdminId trong body.
8. `POST /api/v1/admin/support/conversations/{conversationId}/release`: assignee có support_reply **hoặc** Admin có support_manage; chỉ IN_PROGRESS → OPEN, reason 1–500; quản lý giải phóng cuộc có assignee mất quyền được.
9. `POST /api/v1/admin/support/conversations/{conversationId}/assign`: thêm support_manage; body assignedAdminId, reason 1–500; OPEN → IN_PROGRESS hoặc đổi assignee trong IN_PROGRESS. Người được giao phải là ADMIN active, verified, chưa soft-delete, có cả support_read + support_reply. Quản lý muốn giao cho chính mình cũng phải đủ hai quyền này.
10. `POST /api/v1/admin/support/conversations/{conversationId}/resolve`: assignee có support_reply khi IN_PROGRESS **hoặc** Admin có support_manage khi OPEN/IN_PROGRESS; resolutionSummary 1–500, expectedLastMessageSeq. Chỉ đổi trạng thái hỗ trợ, không duyệt tin/khóa user/xác minh công ty. Có thể xử lý khi requester đã không còn hợp lệ; không gửi tin trả lời mới cho họ.
11. `GET /api/v1/admin/support/assignees`: thêm support_manage; page/size/keyword như danh sách; chỉ trả ID và displayName của Admin đủ điều kiện phân công, sort displayName ASC/id ASC; không trả email, tên role hay toàn bộ permission. Danh sách mang tính gợi ý, POST assign phải kiểm lại.
12. `GET /api/v1/admin/support/summary`: đếm toàn bộ OPEN, myInProgress, needsReassignment, RESOLVED; unreadConversationCount và unreadMessageCount **của Admin đang gọi** trên tất cả cuộc có quyền đọc. Không dùng count của Admin khác.

Mọi POST trên tài nguyên hiện có đều cần commandId + expectedStateVersion, kể cả body ít trường như claim. Release/resolve cho phép quyền OR nhưng luôn cần support_read và actor ADMIN thật. Không thêm endpoint quản lý role, sửa hộ hồ sơ, chi tiết đơn hoặc CV.

## 6. DTO và ví dụ

Schema chi tiết, required/nullable/enum/giới hạn và lỗi nằm trong file OpenAPI thiết kế. Tên trường camelCase. UTC ISO-8601 trong response; FE tự hiển thị giờ Việt Nam. Không dùng timestamp làm cursor.

### Tạo hỗ trợ

```json
{
  "commandId": "7f62da20-4589-4dc4-a755-a53956a36adc",
  "subject": "Chưa gửi được hồ sơ xác minh",
  "category": "COMPANY_VERIFICATION",
  "content": "Tôi đã điền hồ sơ nhưng chưa thấy yêu cầu được gửi."
}
```

### Admin gửi tin và đóng cuộc

```json
{
  "commandId": "c9d1437b-9078-4535-a1b1-9b98f2ed204e",
  "expectedStateVersion": 1,
  "content": "Bạn cho mình biết thông báo xuất hiện khi bấm gửi nhé."
}
```

```json
{
  "commandId": "341844b3-3fd2-4b92-a408-aa31b50a090c",
  "expectedStateVersion": 1,
  "expectedLastMessageSeq": "8",
  "resolutionSummary": "Đã hướng dẫn và người dùng xác nhận gửi thành công."
}
```

### Response lệnh thành công

```json
{
  "success": true,
  "statusCode": 200,
  "message": "Thành công",
  "data": {
    "commandId": "c9d1437b-9078-4535-a1b1-9b98f2ed204e",
    "replayed": false,
    "conversation": {
      "id": "42",
      "status": "IN_PROGRESS",
      "stateVersion": 1,
      "lastMessageSeq": "5",
      "lastEventSeq": "2",
      "assignedAdmin": {"id": "12", "displayName": "Nhân viên hỗ trợ", "available": true}
    },
    "message": {
      "id": "905",
      "seq": "5",
      "content": "Bạn cho mình biết thông báo xuất hiện khi bấm gửi nhé.",
      "senderType": "ADMIN",
      "senderDisplayName": "Nhân viên hỗ trợ",
      "isMine": true,
      "createdAt": "2026-10-29T03:00:00Z"
    }
  }
}
```

Snapshot này có thể cũ khi replay; FE không ghi đè detail mới hơn bằng stateVersion cũ. Reload detail khi cần capability/unread/assignee hiện tại. Response phía requester không có Admin userId; schema Admin riêng mới có ID. Tin nhắn không trả email hay senderId; isMine được tính theo principal.

## 7. Lịch sử, cursor và mốc đã đọc

- Messages/events: limit mặc định 50, 1–100. `beforeSeq` và `afterSeq` loại trừ nhau; có cả hai → 400. Cursor phải thuộc miền số hợp lệ, không nhận offset tùy ý hoặc sort từ client.
- Không cursor: lấy tối đa limit bản ghi mới nhất, trả items theo seq ASC để render. beforeSeq: lấy trang cũ gần nhất, vẫn trả ASC. afterSeq: lấy trang mới tiếp theo seq ASC, **không lấy nhảy tới limit tin cuối** làm mất tin giữa.
- Mỗi trang trả `firstSeq`, `lastSeq`, `hasOlder`, `hasNewer`; các seq nullable nếu rỗng. Snapshot conversation mới hơn response trang không làm hỏng cursor. Tiếp tục afterSeq=lastSeq tới hasNewer=false để bắt kịp.
- Event có cursor riêng; không truyền message seq làm event cursor. Timeline hiển thị có thể ghép theo createdAt và ID/type ổn định; chỉ message seq/event seq riêng là thứ tự có thẩm quyền trong từng luồng, không hứa thứ tự tổng liên luồng khi timestamp bằng nhau. Nếu UI cần timeline tổng tuyệt đối, phải bổ sung thiết kế trước khi làm, không suy đoán từ đồng hồ FE.
- GET list/detail/messages/events đều không đánh dấu đọc. PUT read-state nhận **mốc đã tải và hiển thị**, không nhận `now` hoặc lệnh "đọc hết đến hiện tại".
- FE ưu tiên tải phần chưa đọc bằng afterSeq=mốc của mình, chỉ tăng tới cuối vùng liên tục đã hiển thị. Nếu người dùng chỉ xem một trang mới nhất mà còn khoảng trống chưa tải trước đó, không tự coi mọi tin ở khoảng trống đã đọc. Không cần thêm bằng chứng hiển thị do server ký; server không thể xác nhận người dùng đã nhìn màn hình.
- BE kiểm seq trong khoảng 0..lastMessageSeq đã commit; mốc >0 phải có message trong chính cuộc đó. Upsert `GREATEST(old, requested)`, không hạ mốc do tab cũ. Lệnh không tăng stateVersion/activity hoặc tạo event quản trị.
- Ví dụ: FE đã hiển thị tới seq 8; seq 9 đến đồng thời. PUT mốc 8 vẫn để seq 9 chưa đọc, không dùng max mới nhất trên DB để đẩy lên 9. Tab khác gửi mốc 6 sau đó vẫn giữ 8.
- Danh sách có phân trang offset như dự án, refresh hộp thư đang biến động có thể thay vị trí item; FE loại trùng theo conversationId và refresh từ trang 0, không coi đó là mất tin. Lịch sử message bắt buộc cursor, không dùng offset.

## 8. Lỗi và capability

401: thiếu/hết hạn/sai access token, tài khoản không hợp lệ theo Auth hiện có. 403: actor sai hoặc thiếu quyền; Admin không phụ trách không được gửi. 404: không có tài nguyên hoặc requester không sở hữu; không trả owner/ID tài nguyên thật cho người không có quyền. 400: body/enum/cursor/giới hạn không hợp lệ. 409: trạng thái/version/cạnh tranh/idempotency xung đột. Lỗi 5xx không được biến thành thông báo gửi thành công; FE giữ draft và retry command cũ khi chưa biết kết quả.

Lỗi nghiệp vụ support trả `ApiResponse.error(...).data` gồm code và dữ liệu được phép, ví dụ:

```json
{
  "success": false,
  "statusCode": 409,
  "message": "Bạn đã có cuộc hỗ trợ đang mở",
  "data": {"code": "SUPPORT_ACTIVE_EXISTS", "existingConversationId": "42"}
}
```

Các code dự kiến: `SUPPORT_ACTIVE_EXISTS`, `SUPPORT_STALE_STATE`, `SUPPORT_NEW_MESSAGES`, `SUPPORT_ALREADY_CLAIMED`, `SUPPORT_CONVERSATION_RESOLVED`, `SUPPORT_COMMAND_REUSED`, `SUPPORT_ASSIGNEE_UNAVAILABLE`, `SUPPORT_REQUESTER_UNAVAILABLE`, `SUPPORT_NO_STATE_CHANGE`, `SUPPORT_NOT_ASSIGNEE`. Không cố tạo schema mới cho lỗi Auth/filter chung; data/code có thể không có ở lỗi chung. Chỉ trả version/seq hiện tại nếu caller có quyền đọc cuộc đó.

Detail có `capabilities` dành riêng người gọi: canSend, canClaim, canRelease, canAssign, canResolve, canReopen. Đây là gợi ý UI, mỗi mutation vẫn kiểm lại. Không trả raw permission list cho requester. canResolve không đồng nghĩa có thể bỏ qua expectedLastMessageSeq.

## 9. Chuẩn bị realtime cho bước 4

Chốt nguyên tắc ở bước 2: chỉ REST lưu/gửi message. Realtime phát thông báo tối thiểu sau commit gồm eventId (UUID), conversationId, stateVersion, lastMessageSeq, lastEventSeq và loại `CONVERSATION_CHANGED`/`READ_STATE_CHANGED`; không chứa text, subject hoặc thông tin cá nhân. FE nhận thông báo rồi gọi REST đã kiểm quyền để lấy phần thiếu.

Thông báo là best-effort: sau commit mà process chết trước khi phát thì lịch sử vẫn đúng. FE bắt kịp khi reconnect và có cơ chế refresh REST định kỳ lúc màn chat mở (dự kiến 10 giây) để xử lý sự kiện bị lỡ. Không quảng cáo WebSocket là đảm bảo giao đúng một lần. Khi cần giao sự kiện bền vững/multi-instance sẽ thiết kế outbox/relay hoặc broker ở bước 4; **chưa thêm bảng thứ sáu/dependency này trong bước 3**.

Không có topic công khai của từng conversationId cho ai cũng subscribe. Chỉ principal được kiểm tra mới nhận thông báo riêng; phiên hết hạn/mất quyền phải dừng nhận. Transport/handshake/JWT/origin/proxy và fan-out giữa instance là điểm tích hợp phải chốt riêng ở bước 4. Không mở public handshake hoặc gửi token qua query string để "chạy cho được" trong bước 3.

## 10. Phạm vi file cho bước 3 và điểm phối hợp

### Có thể thêm riêng, không sửa code nghiệp vụ khác

- `src/main/java/org/backend/support/`: controllers requester/Admin, DTO response tách actor, enums, model thuần và SQL repositories qua NamedParameterJdbcTemplate, service, SupportAccessPolicy, SupportCommandLock, receipt/hash, scoped exception advice và tài liệu OpenAPI scoped theo module. Không đánh dấu model support là `@Entity`; không thêm repository vào UserRepository chung. JDBC phải tham gia transaction của cùng DataSource hiện có, không mở connection autocommit riêng ngoài transaction; kiểm tra rollback đồng bộ ở integration test.
- `src/test/java/org/backend/support/`: controller boundary, service, receipt, cursor/unread, transaction và SQL concurrency. Dùng PostgreSQL riêng/fixture riêng cho kiểm thử DB, không chạy vào DB chung. Nếu cần dependency test mới trong pom thì dừng phần đó để phối hợp; unit/MVC test dùng công cụ dự án đã có.
- `src/main/resources/db/changelog/support/0001-support-schema.yaml` và changelog support tổng, **chưa include/execute trên ứng dụng chung** khi chưa thống nhất triển khai.
- Tài liệu module và bộ Bruno dự kiến nằm `BackendAdmin/Support` cho 12 Admin API; 9 requester API ở `Support - Requester`, dùng credentials/token riêng, không sửa `Auth/Login.yml`, environment/module của người khác. Thực hiện khi có API thật ở bước 6, không tạo request trỏ endpoint chưa tồn tại hôm nay.
- Chốt `support.enabled=false` mặc định bằng conditional có matchIfMissing=false trên toàn bộ bean support (controller, policy/service, SQL repository, advice, docs config); không cần sửa application.yml chung chỉ để khai báo mặc định. Chỉ bật ở test/profile/biến môi trường riêng khi schema và quyền đã đủ. Model thuần không nằm trong JPA validation; khi tắt không có route/bảng được truy cập, không tạo bảng tự động. Flag không thay migration: migration mới vẫn cần được đăng ký/chạy có phối hợp trước khi bật ở môi trường chung.

### Cần phối hợp trước khi sửa/chạy trên dự án chung

1. **Đăng ký schema:** `src/main/resources/db/changelog/db.changelog-master.yaml` cần include changelog support theo thứ tự users tồn tại trước. Không sửa checksum/migration business/admin cũ. Chỉ chạy migration thật khi được thống nhất môi trường/backup/triển khai; bước 2 không chạy.
2. **Tạo/cấp quyền:** ưu tiên migration dữ liệu riêng trong changelog support, idempotent tạo đúng 3 permission nếu chưa có, không gán role tự động. Phương án này tránh sửa `PermissionSeedingJob`. Người quản lý chỉ định role/Admin nào nhận quyền bằng quy trình vận hành đã duyệt; không thêm lại API role CRUD. Nếu nhóm muốn seeder quản lý quyền thì việc thêm SupportPermission vào `PermissionSeedingJob` là thay đổi chung phải phối hợp.
3. **Swagger/test hợp đồng Admin:** group Admin chạy thật sẽ bao gồm 12 endpoint mới. Các test hiện có đăng ký tập controller cũ riêng có thể vẫn phải giữ kiểm tra 39 endpoint cũ; không thay số 39 thành 51 một cách máy móc. Thêm test support đủ actor/quyền kết hợp; có kiểm tra ứng dụng tích hợp cho 51 Admin endpoint khi module bật. `docs/admin-api-contract.json`, README và Bruno cần được cập nhật theo trạng thái triển khai, không coi file thiết kế này là hợp đồng đang chạy.
4. **Security/WebSocket:** REST bước 3 dùng security hiện tại + policy riêng, không cần nới `SecurityConfig`/`WebConfig`/JWT. Bước 4 có thể cần cấu hình handshake/transport/dependency trong pom và proxy; các file chung này chưa được phép sửa kèm. Khi chưa phối hợp, hoàn thành REST riêng và ghi rõ realtime còn chờ.
5. **Hai FE và Admin FE:** controller requester là code mới thuộc support, nhưng nút/màn trên Employer/Jobseeker phải do phần tích hợp được thống nhất thực hiện. Không sửa controller/domain User/Company/Post/Application/Resume hiện có để chèn chat.
6. **Thu hồi quyền tuyệt đối:** nếu cần chặn cả request đang thực hiện đồng thời với việc thu hồi quyền, phải chốt cơ chế chung như mục 4; chưa có cam kết này chỉ từ refresh JWT/request.

Trong bước 3, hạng mục nào cần đổi file chung nói trên mà chưa được phép thì để chờ và tiếp tục phần module riêng. Không tuyên bố chat production hoàn chỉnh khi schema/quyền/FE/realtime chưa tích hợp.

## 11. Bộ tình huống kiểm thử cần có khi triển khai

1. Tạo và mở lại song song ở hai tab: một ACTIVE, không mất draft; thất bại rollback không để cuộc rỗng thiếu tin đầu.
2. Hai Admin claim: một thành công, bên thua 409, không có hai assignee/event thành công.
3. Gửi–gửi: seq tăng đúng, không cần tăng stateVersion; gửi–chuyển/đóng: khóa/version xử lý đúng phía thắng.
4. Resolve gặp tin mới sau khi Admin đọc: expectedLastMessageSeq cũ bị 409, không đóng bỏ sót.
5. Cùng commandId+body retry tạo/gửi/reopen/claim: một kết quả, một message/event. Cùng commandId khác body/target/action: 409. Lỗi lưu receipt rollback toàn bộ.
6. Reply replay sau khi chuyển assignee: không gửi mới, chỉ trả kết quả cũ nếu caller còn quyền đọc/action; mất quyền thì 403. Requester đoán ID/receipt của người khác không lấy được dữ liệu.
7. Admin chỉ read, reply thiếu read, manager thiếu reply tự assign, custom role tên ADMIN trên Jobseeker: đều bị chặn đúng.
8. Employer chưa VERIFIED nhưng tài khoản hợp lệ vẫn dùng được; requester bị khóa/xóa không nhận reply mới. Manager vẫn tra cứu/giải quyết; soft-delete không làm mất message/event.
9. Mốc đọc riêng cho hai Admin, phân công lại không tự đọc; đọc seq 8 trong lúc seq 9 đến vẫn unread; tab cũ không kéo mốc xuống. Tin tự gửi/tin Admin khác/event không làm tăng sai unread của Admin.
10. Cursor sau nhiều tin offline không nhảy mất phần giữa, trước/sau trả đúng ASC, limit và phạm vi/seq input được kiểm tra.
11. Summary tính cả lịch sử resolved chưa đọc và toàn bộ trang; filter/sort OPEN không thay ưu tiên khi requester gửi thêm.
12. Message chứa HTML vẫn hiển thị text; không có senderId/email/token/permission/đơn/CV lọt vào requester response; snapshot cũ replay không ghi đè state mới ở FE.
13. Sự kiện chỉ sau commit, broker không khả dụng không làm giả rollback tin đã lưu; reconnect/refresh REST lấy lại được tin nếu notify mất. Phần này kiểm khi làm bước 4.
14. 39 API cũ và phần Bruno khác giữ hành vi cũ; test API nghỉ dùng vẫn không truy cập được.

Các tình huống này là tiêu chí cho bước 3–6, **chưa phải kết quả test tính năng chat**. Bước 2 chỉ kiểm tra cấu trúc tài liệu/hợp đồng và việc không sửa source hiện có.

## 12. Tài liệu kỹ thuật đối chiếu

Partial unique bảo vệ giới hạn ACTIVE và row/advisory lock dựa trên PostgreSQL, không dựa vào mutex trong một JVM: [Partial indexes](https://www.postgresql.org/docs/current/indexes-partial.html), [Explicit locking](https://www.postgresql.org/docs/current/explicit-locking.html). Việc chỉ phát sau commit đối chiếu [Spring Framework 6.2 transaction-bound events](https://docs.spring.io/spring-framework/reference/6.2/data-access/transaction/event.html); JDBC cùng DataSource có thể tham gia transaction JPA khi dùng cách lấy connection đúng theo [JpaTransactionManager](https://docs.spring.io/spring-framework/docs/6.2.x/javadoc-api/org/springframework/orm/jpa/JpaTransactionManager.html). Đây là cơ sở cơ chế, không thay cho kiểm thử trên phiên bản PostgreSQL/ứng dụng triển khai thực tế.

**Kết quả bước 2:** thiết kế dữ liệu, REST contract, quyền, retry/concurrency, cursor/unread và danh sách tích hợp đã được ghi rõ. Bước tiếp theo là triển khai REST trong module support trên môi trường kiểm thử riêng theo phạm vi đã thống nhất; chưa bắt đầu bước 3 từ tài liệu này.
