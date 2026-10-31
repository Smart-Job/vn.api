# Bước 3 — Module REST hỗ trợ người dùng

Ngày 29/10/2026. Triển khai từ nghiệp vụ bước 1 và thiết kế bước 2. **Đã có source REST và kiểm thử; chưa bật trên DB chung, chưa realtime, chưa tích hợp các FE hoặc push GitHub.**

## 1. Đã triển khai

- 21 endpoint: 9 cho Employer/Jobseeker sở hữu cuộc hỗ trợ; 12 cho Admin. Đường dẫn đúng danh sách ở [bước 2](BE-SUPPORT-STEP-2-DATA-API-DESIGN.md).
- Tạo cuộc và tin đầu cùng transaction; một cuộc OPEN/IN_PROGRESS mỗi tài khoản, được partial unique index bảo vệ.
- Nhận xử lý, trả hàng chờ, phân công/chuyển, giải quyết và mở lại. Chỉ Admin đang phụ trách được trả lời; quản lý không có quyền reply cũng không được tự giao cho mình rồi nhắn.
- Tin chữ 1–2.000 ký tự, chủ đề 1–120 và lý do/tóm tắt 1–500, trim trước kiểm tra. Sender lấy từ phiên, không nhận senderId/requesterId/companyId để tự xác nhận danh tính.
- commandId + receipt trong cùng transaction chống tạo/gửi/hành động lặp do retry. Lệnh cũ trả snapshot cũ có replayed=true; không ghi đè trạng thái hiện tại bằng snapshot đó.
- Khóa transaction theo actor rồi khóa conversation cho mọi hành động ghi. stateVersion chỉ tăng khi đổi trạng thái/phân công; tin có seq riêng. Resolve cần expectedLastMessageSeq để không đóng bỏ sót tin mới.
- Lịch sử tin/event có cursor riêng, luôn trả ASC; afterSeq lấy trang tiếp theo từ đầu phần thiếu. Không nhảy thẳng tới những tin mới nhất và bỏ khoảng giữa.
- Mốc đọc riêng theo từng tài khoản/Admin, chỉ tăng bằng GREATEST. Một Admin đọc không đánh dấu cho Admin khác; không đếm tin tự gửi, tin Admin khác hoặc event vào unread của Admin.
- Danh sách/summary, hàng chờ ưu tiên thời điểm vào OPEN, bộ lọc tôi phụ trách/cần phân công lại/đã giải quyết và danh sách Admin đủ điều kiện phân công.
- Policy đọc lại tài khoản/quyền từ SQL, kể cả sau khi chờ khóa; không dựa vào entity/quyền nạp trước khi chờ. Giữ giới hạn thu hồi đồng thời đã mô tả ở bước 2.
- DTO requester không chứa ID nội bộ của Admin, permission/role/email, receipt/hash, CV hoặc chi tiết đơn. Requester vẫn đọc được các lý do/tóm tắt công khai của lifecycle event.
- Guard JSON riêng cho support: từ chối trường lạ/giả sender, khóa JSON trùng, UUID rút gọn, sai kiểu ID/version, body quá lớn hoặc nhiều JSON object ghép lại. Không thay ObjectMapper chung.

## 2. Cách cô lập khỏi BE hiện tại

Tất cả bean support dùng `@SupportEnabled`, chỉ được tạo khi có `support.enabled=true`; thiếu property hoặc false là tắt. Không sửa application.yml chung để tự bật. Khi tắt không có controller, SQL repository/service/advice support được khởi tạo và không truy cập bảng support.

Lưu trữ bằng JDBC và model thuần trong `org.backend.support`, không thêm JPA entity vào persistence unit chung. Vì vậy Hibernate không validate bảng support chưa có khi module tắt. JDBC tham gia transaction của cùng DataSource/JpaTransactionManager đang có; kiểm thử đã kiểm tra rollback thực tế bằng loại transaction manager này.

Source mới nằm trong:

- `src/main/java/org/backend/support/`: config/guard, controller, DTO, model, repository, policy và service.
- `src/main/resources/db/changelog/support/`: changelog riêng cho 5 bảng và 3 permission definition.
- `src/test/java/org/backend/support/`: boundary HTTP, cờ bật/tắt và kiểm thử PostgreSQL.
- `src/test/java/supportfixture/`: metadata JPA chỉ dành cho test transaction, ở ngoài package org.backend để tránh bị scan vào app/demo chung khi dùng test classpath.
- `src/test/integration/check_support_step3.py`: runner PostgreSQL dùng cluster riêng rồi tự dừng.

Không sửa User/Company/Post/Application/Resume, JWT, SecurityConfig, WebConfig, PermissionSeedingJob, role assignment, pom hoặc changelog master/admin/business cũ. Bộ Bruno, demo và 39 API Admin cũ không được cập nhật/gỡ kèm.

## 3. Schema/quyền đã đăng ký trong changelog BE

`db/changelog/db.changelog-admin.yaml` include `db/changelog/support/db.changelog-support.yaml`; changelog master dùng lại nhánh Admin nên cả profile mặc định và `admin-existing-db` đều thấy thay đổi này. Khi ứng dụng chạy Liquibase trên DB đã chọn, migration tạo 5 bảng support và thêm định nghĩa `support_read`, `support_reply`, `support_manage` nếu chưa có. Migration không gán các quyền vào role, không undelete permission đã soft-delete và không đổi checksum các changeset cũ. Chưa chạy migration trên DB nào trong bước tiếp theo này.

Các việc vận hành còn chờ phối hợp trước khi bật môi trường thật:

1. Chạy migration bằng quy trình deploy đã duyệt trên đúng DB/profile sau khi bảng users/roles/permissions sẵn sàng.
2. Người quản lý chọn Admin/role nào nhận read/reply/manage và cấp quyền bằng quy trình vận hành đã thống nhất. Định nghĩa permission không đồng nghĩa đã cấp quyền.
3. Chỉ bật `support.enabled=true` (và `support.realtime.enabled=true` nếu dùng SSE) sau khi schema, quyền và allowlist origin đã được chuẩn bị. Mặc định module vẫn tắt.
4. Tích hợp FE và xác nhận proxy/giới hạn một instance; relay nhiều instance chưa có.

Chưa coi đây là module chat đã deploy. Khi support tắt, BE vẫn phục vụ 39 API Admin cũ; 12 Admin support REST và 9 requester REST chỉ xuất hiện khi bật module có chủ đích. Không có thao tác cấp quyền hoặc migration nào được chạy lên DB chung.

## 4. Kiểm thử

Runner tạo **cluster PostgreSQL mới** trong `target/support-step3-tests/<run>/postgres`, random loopback port, DB `support_test`, tài khoản fixture riêng. Test từ chối database không rỗng và chỉ chấp nhận URL/marker của fixture. Nó không đọc application config hoặc connection.json và không chạy SmartJobApplication/seed/scheduler/email job.

Các nhóm kiểm thử:

- 2 kiểm thử cờ tắt, chứng minh không cần có DataSource/JWT/service khi module tắt.
- 52 kiểm thử HTTP: production SecurityConfig/JWT filter/method security, 12 route Admin và 9 route requester, quyền kết hợp, body nghiêm ngặt và đối chiếu chính xác 21 method/path với hợp đồng bước 2. Business service được mock trong nhóm HTTP; không dùng nhóm này để chứng minh SQL.
- 22 kiểm thử PostgreSQL với Liquibase và JpaTransactionManager thật: chạy migration lần hai là no-op, không cấp role; create/retry/claim đồng thời; quyền bị thu hồi lúc chờ khóa; send–resolve/send–transfer; chống trùng; rollback tất cả khi receipt lỗi; unread/cursor/history/summary; requester bị khóa/xóa; API snapshot không lộ dữ liệu quản trị.
- 14 response fixture từ service/DB được đối chiếu các payload schema trong hợp đồng bước 2. Đây là đối chiếu payload, không phải tuyên bố đã hoàn tất kiểm toán Swagger runtime của bước 6.

Kết quả chạy ngày 29/10/2026: **653 kiểm thử toàn dự án đạt, 0 lỗi/failure/skipped**, gồm 76 kiểm thử support nêu trên; Maven package/repackage JAR thành công. PostgreSQL fixture đã dừng. Hash của 723 file có sẵn được đối chiếu và giữ nguyên; chỉ thêm source/test/schema/tài liệu thuộc support. Đây là kết quả trên workspace cục bộ, không phải thông báo triển khai hoặc xác nhận số liệu của DB chung.

Chạy riêng module, sau khi đã có JDK 21+, Maven dependencies và PostgreSQL binaries:

```text
python src/test/integration/check_support_step3.py
```

Chạy toàn bộ test và package trong cùng fixture:

```text
python src/test/integration/check_support_step3.py --all
```

Runner mặc định Maven offline; thêm `--online` nếu cần tải dependency. Có thể chỉ định `PG_BIN`, `MAVEN_BIN`, `JAVA_HOME`; mặc định dò PATH và dùng các vị trí Windows đang có trên máy phát triển. Không đặt URL/mật khẩu DB chung vào lệnh test. Báo cáo/log nằm dưới `target/support-step3-tests`, runner dừng cluster trong finally ngay cả khi test fail.

Maven test thông thường không có property fixture sẽ bỏ qua riêng 22 bài PostgreSQL opt-in; hai nhóm cờ tắt và HTTP vẫn chạy. Vì thế phải dùng runner khi muốn kiểm chứng giao dịch/cạnh tranh thực tế.

## 5. Những phần chưa nằm trong bước 3

- WebSocket/STOMP, thông báo sau commit, reconnect/refresh giữa các FE và fan-out nhiều instance: bước 4, chưa có dependency/handshake public nào được thêm.
- FE/demo hai phiên: bước 5; không sửa demo đang mở hoặc FE của người khác.
- Swagger runtime đủ error/schema/quyền kết hợp và collection Bruno support: bước 6, đồng bộ khi module thật được tích hợp. Các `@Operation` mô tả cơ bản đã có trên controller mới; không sửa contract 39 API đang publish chỉ để ghi trước những route hiện đang tắt.
- Đăng ký migration/cấp quyền/triển khai/push: cần đúng bước và đúng phạm vi được yêu cầu; chưa thực hiện ở bước 3.

Endpoint không tự sửa trạng thái tuyển dụng/xác minh, không mở lại API đọc CV/đơn hoặc quản lý role đã gỡ. Giao diện phải render content bằng text; backend không chuyển tin nhắn thành HTML.
