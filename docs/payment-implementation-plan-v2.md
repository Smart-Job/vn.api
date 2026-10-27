# Thanh toán — Kế hoạch triển khai sau phản biện (v2, 2026-10-27)

> Đây là kế hoạch thay thế cho [`payment-implementation-plan.md`](payment-implementation-plan.md) khi bắt đầu code. Giữ bản v1 và [`payment-design.md`](payment-design.md) làm tài liệu tham khảo; các quyết định và điều kiện nghiệm thu trong file này được ưu tiên nếu hai bản cũ mâu thuẫn.
>
> Phạm vi: VNPay **sandbox**, ví credit theo Company, 2 lượt đăng tin 30 ngày miễn phí, thu credit khi bắt đầu **một kỳ đăng tin mới**. Tin nổi bật và hoàn tiền thật để giai đoạn sau. Credit là đơn vị sử dụng nội bộ, **không** quy đổi ngược thành tiền mặt; bonus làm giá thực tế mỗi credit khác nhau.

## 1. Những điểm phải chốt trước khi triển khai

| Chủ đề | Quyết định v2 | Lý do |
|---|---|---|
| Điểm thu phí | Tất cả đường chuyển tin sang `ACTIVE` đi qua **một** hàm `publishOrReopen()`; cập nhật nội dung không tự thu phí | Hiện POST tạo tin, PUT sửa tin và PATCH trạng thái đều có thể gọi `activate()` |
| Kỳ đăng | Mỗi lần hết `paid_until` rồi đăng lại tạo một `post_publication_terms` mới; mỗi term có đúng một ledger entry | Cho phép gia hạn cùng post, truy vết giá và idempotency theo từng kỳ |
| Miễn phí | Chỉ gói mặc định 30 ngày được dùng một lượt miễn phí; 15/60 ngày luôn tính credit | Tránh dùng lượt miễn phí cho gói dài |
| Nguồn xác nhận | Chỉ IPN đã ký hoặc QueryDR có chữ ký phản hồi hợp lệ mới chốt kết quả | Return URL chỉ điều hướng và hiển thị |
| QueryDR | Phân biệt `SUCCESS`, `DEFINITIVE_FAILURE`, `PENDING`, `NOT_FOUND`, `QUERY_ERROR`, `REVIEW_REQUIRED` | `vnp_ResponseCode` của QueryDR là kết quả **truy vấn**, không phải trực tiếp kết quả thanh toán |
| Huỷ từ HR | Ghi `cancel_requested_at`, dừng đưa lại URL cho FE; vẫn đối soát đến khi có kết quả | Không thể vô hiệu hóa một URL thanh toán VNPay đã phát hành chỉ bằng đổi trạng thái nội bộ |
| MOCK | Chỉ ở profile `local`, `test` hoặc môi trường demo **cách ly DB và tài khoản**; đồng thời phải bật cờ cấu hình | Tránh phát hành credit không có thanh toán trên server có người dùng thật |
| Admin permission | Seed permission nhưng cấp quyền bằng quy trình RBAC được rà soát, kiểm thử tài khoản demo | Migration hiện tại chủ ý không tự gán quyền mới |

### Tài liệu VNPay cần dùng khi code

- [PAY, IPN và Return URL](https://sandbox.vnpayment.vn/apis/docs/thanh-toan-pay/pay.html): tham số, chữ ký, `vnp_Amount × 100`, mã kết quả.
- [QueryDR](https://sandbox.vnpayment.vn/apis/docs/truy-van-hoan-tien/querydr%26refund.html): chuỗi ký request/response, mã `91`, trạng thái giao dịch.
- Không dùng một test “tự ký rồi tự verify” làm bằng chứng duy nhất. Cần vector checksum độc lập và một giao dịch sandbox thật trong giai đoạn gateway.

## 2. Hợp đồng nghiệp vụ và bất biến

### 2.1 Đơn thanh toán

`PENDING` là trạng thái chờ kết quả. `SUCCESS` chỉ khi có kết quả đã xác thực, đúng merchant, đúng order, đúng gateway, đúng số tiền, `vnp_ResponseCode=00` **và** `vnp_TransactionStatus=00`. `FAILED` chỉ khi có kết quả thất bại xác định. `EXPIRED` chỉ khi qua thời gian thanh toán và thời gian chờ, QueryDR hợp lệ nhiều lần vẫn không thấy giao dịch. `REVIEW_REQUIRED` dùng cho kết quả mâu thuẫn, nghi ngờ hoặc đảo giao dịch.

| Đầu vào | Hành động |
|---|---|
| IPN hợp lệ, thành công, đơn chưa `SUCCESS` | Khóa order → khóa wallet → chuyển `SUCCESS`, cộng credit, ghi đúng một `TOPUP`, commit cùng transaction |
| IPN hợp lệ, thất bại xác định | Chuyển `FAILED` nếu chưa có kết quả thanh toán thành công; không cộng credit |
| QueryDR `ResponseCode=00`, `TransactionStatus=00` | Xử lý giống IPN thành công sau khi kiểm chữ ký response và số tiền |
| QueryDR `TransactionStatus=01` | Giữ `PENDING`, lên lịch hỏi lại |
| QueryDR `ResponseCode=91` | Giữ `PENDING` trong grace period; sau đó có thể `EXPIRED` theo chính sách ở §6 |
| QueryDR timeout, `02/03/94/97/99`, chữ ký response sai | Giữ `PENDING`, log lỗi, retry/cảnh báo; **không** suy ra thanh toán thất bại |
| Trạng thái nghi ngờ/đảo hoặc hai nguồn báo khác nhau | Nếu chưa `SUCCESS`, chuyển `REVIEW_REQUIRED`; nếu đã `SUCCESS`, giữ trạng thái và đặt cờ cần rà soát. Cảnh báo admin; không tự trừ ví đã tiêu hoặc tự tạo bút toán hoàn |
| IPN thành công gửi lại | Trả `RspCode=02`, không cộng ví lần hai |
| IPN thành công đến sau yêu cầu huỷ hoặc sau `EXPIRED` | Vẫn ghi nhận `SUCCESS` và cộng credit đúng một lần; lưu lịch sử chuyển trạng thái và cảnh báo admin |

`FAILED` và `EXPIRED` là kết luận vận hành, nhưng **không được làm mất một thanh toán thành công đến muộn**. Việc mở lại cần sự kiện đã xác thực và audit. `SUCCESS` không tự chuyển ngược sang thất bại; kết quả đảo giao dịch được đánh dấu để xử lý riêng.

Các trường callback phải kiểm: checksum trước khi xử lý, tập tham số bắt buộc không thiếu/trùng, `vnp_TmnCode`, `vnp_TxnRef`, gateway của order, số tiền nguyên dương chia hết cho 100 và khớp snapshot. Giới hạn độ dài dữ liệu đầu vào. Lưu `gateway_txn_no` và đặt unique `(gateway, gateway_txn_no)` cho giá trị khác null; nếu mã giao dịch gắn với order khác, chuyển review thay vì cộng credit.

### 2.2 Ví và kỳ đăng

- `wallets.balance = SUM(wallet_ledger_entries.amount)` trong mọi transaction đã commit. Ledger append-only; sửa sai bằng entry bù có lý do và actor.
- Mỗi `payment_order SUCCESS` có **đúng một** entry `TOPUP` tham chiếu order đó. Unique partial index ở DB là chốt cuối.
- Mỗi `post_publication_term` mới có **đúng một** entry `SPEND` hoặc `FREE_USE` tham chiếu term ID; cùng một post được có nhiều term ở các lần gia hạn.
- Một tin đang còn `paid_until > now` có thể đóng rồi mở lại, không tạo term mới và không mất credit. `expire_date` luôn không vượt `paid_until` khi tin đang ACTIVE.
- Giá và thời hạn của term lưu snapshot tại lúc publish; thay bảng giá sau đó không thay term cũ.
- Không cho `ACTIVE` khi post bị moderation `HIDDEN`/`REJECTED` hoặc Company không còn `VERIFIED`. Việc admin gỡ một tin đã trả phí cần chính sách hỗ trợ thủ công trong GĐ1; GĐ2 mới tự động hoàn theo quy tắc đã thống nhất.

### 2.3 Các đường API đăng tin hiện có

Code hiện tại cho `EmployerPostRequest.status` đi qua `createEmployerPost()` và `updateEmployerPost()`, ngoài `updateEmployerPostStatus()`. Trước khi thu phí phải thống nhất contract:

1. `POST /api/v1/employer/posts` **chỉ tạo DRAFT**. Nếu client gửi `ACTIVE`, trả lỗi yêu cầu publish riêng; ghi rõ thay đổi này cho FE.
2. `PUT /api/v1/employer/posts/{id}` chỉ sửa nội dung, không đổi status. Nếu client gửi `status` khác hiện tại, trả lỗi, tránh âm thầm bỏ qua.
3. `PATCH /api/v1/employer/posts/{id}/status` xử lý chuyển `ACTIVE` qua `publishOrReopen()`, nhận `publishPriceCode` tùy chọn. `CLOSED`/`DRAFT` không thu phí.
4. Khi sửa một post ACTIVE đã hết hạn, chỉ lưu nội dung; không tự gia hạn. FE gọi `publish-quote`, rồi PATCH publish nếu HR đồng ý.
5. Mọi thay đổi status phải đi qua cùng chính sách khóa và moderation của `PostPublicationPolicy`; không tạo đường bypass thứ hai.

Nếu cần giữ khả năng “tạo và đăng ngay” cho FE cũ, thực hiện tạo DRAFT rồi publish **trong cùng transaction** qua cùng hàm và buộc request khai báo rõ `publishPriceCode`; không viết nhánh thu phí khác.

### 2.4 API thống nhất cho GĐ1

| Method | Path | Quyền và tác dụng |
|---|---|---|
| `GET` | `/api/v1/employer/payments/packages` | Employer xem gói active |
| `GET` | `/api/v1/employer/payments/service-prices` | Employer xem giá đăng tin active |
| `POST` | `/api/v1/employer/payments/orders` | Employer đã xác minh tạo order từ `packageId`, gateway; không nhận amount/credits từ client |
| `POST` | `/api/v1/employer/payments/orders/search` | Employer chỉ thấy đơn của Company mình |
| `GET` | `/api/v1/employer/payments/orders/{code}` | Employer xem trạng thái order để FE poll |
| `POST` | `/api/v1/employer/payments/orders/{code}/cancel` | Đặt `cancel_requested_at`, trả thông điệp chờ đối soát |
| `GET` | `/api/v1/employer/wallet` | Số dư và lượt miễn phí |
| `POST` | `/api/v1/employer/wallet/ledger/search` | Lịch sử credit theo Company |
| `GET` | `/api/v1/employer/posts/{id}/publish-quote` | Báo giá tham khảo, không giữ giá |
| `PATCH` | `/api/v1/employer/posts/{id}/status` | `ACTIVE` qua `publishOrReopen()`, `publishPriceCode` tùy chọn |
| `GET` | `/api/v1/webhooks/vnpay/ipn` | Public, chỉ xử lý khi checksum và nội dung hợp lệ |
| `GET` | `/api/v1/payments/vnpay/return` | Public, chỉ redirect về FE |

Admin có search/detail order và gateway log, requery, search wallet/ledger, adjust, catalog, stats theo cổng F. Mọi API ghi admin kiểm permission trong service và ghi audit; không chỉ dựa vào annotation ở controller. MOCK là endpoint riêng nêu ở cổng A/C và vắng mặt ngoài môi trường cách ly.

## 3. Dữ liệu và migration

### 3.1 Các bảng

Giữ các bảng của bản v1: `payment_packages`, `service_prices`, `wallets`, `payment_orders`, `wallet_ledger_entries`, `payment_gateway_logs`. Chỉnh:

- `payment_orders`: thêm `cancel_requested_at`, `review_required_at`, `review_reason`, `last_verified_no_transaction_at`; status thêm `REVIEW_REQUIRED`. Không dùng `CANCELLED` làm trạng thái tài chính cuối khi URL cổng còn hiệu lực. Snapshot `package_*`, VND và credits là bất biến.
- `payment_gateway_logs`: ghi loại `IPN`, `RETURN`, `QUERYDR`; lưu tham số cần đối soát sau khi giới hạn độ dài và che dữ liệu không cần thiết. Không lưu `HashSecret`. Log lỗi phải commit độc lập với transaction xử lý order để vẫn còn khi xử lý rollback; có retention và quyền admin đọc riêng.
- `service_prices`: partial unique index chỉ bảo đảm **tối đa một** default. Service phải bảo đảm **có một** default đang active trước khi cho thay đổi catalog; thao tác chuyển default bỏ cờ cũ trước rồi đặt cờ mới trong cùng transaction. GĐ2 thêm service type phải sửa `CHECK` bằng migration mới.
- `wallet_ledger_entries`: partial unique cho `TOPUP` theo `payment_order_id`; unique cho `SPEND`/`FREE_USE` theo `post_publication_term_id`. Không đặt unique `(post_id, entry_type)` vì cần gia hạn.
- `payment_orders` tạo index cho các order cần reconcile và unique partial `(gateway, gateway_txn_no)` khi khác null.

Thêm bảng `post_publication_terms`:

| Trường | Mục đích |
|---|---|
| `id`, `post_id`, `company_id`, `wallet_id` | Định danh kỳ đăng và chủ sở hữu |
| `starts_at`, `ends_at` | Hạn đã trả; `ends_at > starts_at` |
| `price_code`, `duration_days`, `list_credits`, `charged_credits` | Snapshot giá, số ngày và số credit thực thu |
| `kind` = `PAID`/`FREE` | Phân biệt tiền ví và lượt miễn phí |
| `created_at`, `created_by_user_id` | Truy vết |

Thêm `employer_posts.paid_until` để đọc nhanh. Việc tạo term, trừ lượt miễn phí hoặc credit, ghi ledger, cập nhật `paid_until`/status/expire date đều chung một transaction.

### 3.2 Dữ liệu cũ

Trước migration chạy truy vấn thống kê `status`, `expire_date`, số tin có hạn bất thường xa tương lai, tin ACTIVE đã hết hạn và tin `expire_date IS NULL`. Không lấy toàn bộ `expire_date` client từng gửi làm hạn được miễn phí mà không kiểm.

Chính sách đề xuất: tin cũ đang còn hạn được grandfather đến `LEAST(expire_date, migration_time + 30 days)`; tin đã hết hạn có `paid_until = expire_date`; tin không có hạn được 30 ngày từ migration. Chụp mốc `migration_time` một lần cho cả migration, ghi số dòng từng nhóm vào biên bản triển khai. Nếu dữ liệu thật có hợp đồng thời hạn dài, lập danh sách ngoại lệ duyệt thủ công trước khi chạy. Tin cũ không cần term/ledger giả; `paid_until` là ngoại lệ legacy có ghi chú trong tài liệu dữ liệu.

Migration có rollback kỹ thuật cho schema; **không** tự xóa bút toán tài chính khi rollback ứng dụng. Thử cả DB trống và bản sao DB có dữ liệu cũ.

## 4. Thứ tự khóa và giao dịch

| Luồng | Thứ tự khóa |
|---|---|
| Tạo order và kiểm hạn mức 3 PENDING | Company `FOR UPDATE` → kiểm count → tạo wallet nếu chưa có → insert order |
| IPN/QueryDR thành công | Order `FOR UPDATE` → wallet `FOR UPDATE` → order + ledger + balance |
| Publish | Company → post (`PostPublicationPolicy.lockPost`) → wallet; kiểm lại owner, verified, moderation và `paid_until` **sau khi khóa** |
| Admin adjust | Admin mutation lock → wallet |

Không có luồng khóa wallet rồi quay lại khóa order/post. Transaction gọi gateway qua mạng **không giữ khóa DB**: QueryDR lấy snapshot order, gọi cổng với timeout, sau đó mở transaction mới, khóa order và kiểm lại trạng thái trước khi áp dụng. Job nhiều instance cần claim/lease trong DB hoặc ShedLock; không chạy cùng một order song song.

Giới hạn 3 PENDING phải kiểm dưới khóa Company. Dựa vào `count` thông thường sẽ vượt hạn mức khi hai request tạo order đồng thời. Đơn code dùng định danh đủ ngẫu nhiên và unique DB; lỗi trùng cần retry ở transaction mới, không bắt unique violation rồi tiếp tục transaction đã hỏng.

## 5. Lộ trình triển khai

### A — Contract, sandbox và kiểm dữ liệu cũ (1–2 ngày công, chưa tính chờ cấp credential)

- Chốt API duy nhất: `/api/v1/employer/payments/...`, `GET /api/v1/webhooks/vnpay/ipn`, `GET /api/v1/payments/vnpay/return`, `POST /api/v1/employer/payments/mock/{code}/complete` chỉ ở môi trường cách ly.
- Chốt contract FE cho create/update/publish và thông điệp “huỷ yêu cầu, thanh toán vẫn có thể hoàn tất nếu đang thao tác tại VNPay”.
- Lấy credential sandbox, chuẩn bị IPN URL HTTPS public, xác nhận URL và tham số theo merchant account được cấp. Giao dịch callback thật chạy ở cổng D sau khi có endpoint.
- Khảo sát dữ liệu `employer_posts` trước migration; xác nhận danh sách ngoại lệ grandfather.

**Qua cổng A khi:** có kết quả khảo sát dữ liệu, contract FE/API, URL IPN/Return thống nhất; credential đã có hoặc blocker cấp credential được ghi rõ.

### B — Schema, wallet, ledger, kỳ đăng (2–3 ngày)

- Liquibase bảng/constraint/index/trigger append-only; migration `paid_until` theo §3.2.
- `WalletService` transaction bắt buộc, khóa ví, không cho âm; `balance_after` lấy từ balance đã cập nhật.
- `post_publication_terms` và unique ledger theo term; test hai thread cùng debit, rollback khi ghi ledger lỗi, hai lần gia hạn cùng post tạo hai term hợp lệ.
- Query kiểm `wallet.balance = SUM(ledger.amount)`; thêm query kiểm order SUCCESS ↔ đúng một TOPUP và term ↔ đúng một SPEND/FREE_USE.

**Qua cổng B khi:** app khởi động với DB trống và DB cũ, test tích hợp Postgres cho concurrency và constraint xanh.

### C — Publish miễn phí và trả credit qua MOCK cách ly (2–3 ngày)

- Làm `PaymentOrderService` tạo/xem order: kiểm chủ Company đã `VERIFIED`, gói active, snapshot gói và giới hạn 3 PENDING dưới khóa Company; làm `PaymentResultProcessor` dùng chung cho gateway trước khi nối VNPay. MOCK đi qua đúng processor này, không có đường cộng ví riêng.
- Tách `publishOrReopen()` theo §2.3; quote là tham khảo, giá được đọc lại trong transaction publish.
- Chỉ dùng `FREE_USE` cho default 30 ngày; chọn 15/60 ngày trừ credit.
- Dùng khóa Company/post/wallet theo §4; lấy thời gian từ `Clock` để test ranh giới `paid_until`.
- MOCK chỉ được khởi tạo khi **cả** profile cho phép **và** `mock.enabled=true`; không có route MOCK ở deployment có user thật. Dùng DB demo riêng nếu cần trình bày trên server.
- Test POST/PUT/PATCH không bypass, sửa nội dung không thu phí, đóng/mở trong hạn không thu, hết hạn thu kỳ mới, double-click chỉ một term, moderation hold không thu.

**Qua cổng C khi:** E2E local “2 tin miễn phí → tin thứ 3 thiếu credit → nạp MOCK → publish” có đúng balance, term và ledger; không có đường tạo ACTIVE miễn phí ngoài quota.

### D — VNPay URL, IPN và Return (2–3 ngày)

- Signer và parser theo tài liệu PAY; test vector checksum độc lập, encode đặc biệt, dữ liệu sai/thiếu/trùng, amount ×100 và giới hạn kiểu số.
- Nối VNPay vào `PaymentOrderService.create()` đã làm ở cổng C; URL chỉ tạo khi gateway sẵn sàng. `cancel()` đặt `cancel_requested_at`, không đánh dấu đã đối soát xong.
- IPN: verify chữ ký → kiểm merchant/order/gateway/amount/status → xử lý trong transaction order + wallet + ledger; trả JSON `RspCode` theo VNPay (`00`, `01`, `02`, `04`, `97`, `99`). Exception rollback nghiệp vụ và ghi log lỗi độc lập.
- Return chỉ redirect về FE theo order code sau khi verify và encode; FE gọi API order của chính Company để xem trạng thái, không tin nội dung query Return để hiện “đã cộng credit”.
- Test IPN lặp, IPN đồng thời, IPN sai chữ ký/số tiền/merchant, thành công đến sau `cancel_requested_at` hoặc `EXPIRED`, callback cho order MOCK, lỗi DB giữa chừng.

**Qua cổng D khi:** một giao dịch sandbox thật dẫn đến đúng một TOPUP; Return đến trước IPN vẫn chỉ hiện “đang xác nhận”; IPN lặp không đổi balance.

### E — QueryDR và xử lý bất thường (1–2 ngày)

- Ký request và verify **response** QueryDR theo chuỗi trường riêng của API; kiểm `ResponseCode` trước khi diễn giải `TransactionStatus`.
- Job chạy mỗi 5 phút, order quá 10 phút và chưa query gần đây; gọi gateway ngoài transaction khóa. `91` sau expiry + grace 15 phút phải được xác nhận lại ở ít nhất hai lần query cách nhau; sau đó mới `EXPIRED`. Timeout/lỗi cấu hình/chữ ký sai không được thành `FAILED`/`EXPIRED`.
- Quá ngưỡng lỗi liên tiếp: giữ trạng thái, tạo cảnh báo admin và cho requery thủ công có rate limit. Nhiều instance dùng claim/lease.
- Test `00/00`, `00/01`, `91`, `94`, timeout, checksum sai, kết quả đến muộn, hai job đồng thời.

**Qua cổng E khi:** tắt IPN thử nghiệm mà QueryDR vẫn hoàn thành giao dịch thành công; gateway không truy cập được không làm order bị kết luận thất bại.

### F — Admin, thông báo và bàn giao FE (2–3 ngày)

- Trước hết làm admin read order/log/wallet/ledger, requery và adjust có lý do/audit; cấp quyền thật cho admin demo bằng quy trình RBAC hiện có, không tự gán trong migration.
- Sau khi luồng tiền xanh mới thêm CRUD catalog và thống kê. Khi đổi default phải còn đúng một default active cho `POST_PUBLISH`.
- Dashboard gắn nhãn **doanh thu sandbox mô phỏng**, không trình bày là tiền thật. Đối soát hiển thị ba kiểm tra: balance↔ledger, SUCCESS↔TOPUP, term↔SPEND/FREE_USE.
- Email sau commit, lỗi gửi không rollback thanh toán. Viết `docs/payment-api.md`, Postman và kịch bản FE; cập nhật `.env.example`/README, không commit secret.
- E2E với DB sạch và DB có dữ liệu cũ; test quyền 403/200, audit, email, các luồng hồi phục. Script seed hiện nằm trong `scripts/`, không dùng đường dẫn `tools/seed_mock_employer.sql` của plan cũ.

**Qua cổng F khi:** demo trọn luồng HR + admin; số dư và cả ba query đối soát đúng; admin không có quyền bị 403; log không chứa secret.

Ước lượng cho một người làm backend: **10–16 ngày công** cho A–F, chưa tính thời gian VNPay cấp credential, sửa FE và xử lý lỗi sandbox. Mốc A–E tạo được lõi thanh toán có thể kiểm chứng; CRUD catalog, dashboard và email hoàn thiện sau khi lõi đã qua E2E.

## 6. Chính sách timeout, huỷ và hỗ trợ khách hàng

1. `vnp_ExpireDate` và `expires_at` cùng một mốc 15 phút theo `Asia/Ho_Chi_Minh` khi format cho VNPay; nội bộ lưu `Instant` UTC.
2. HR bấm huỷ: `cancel_requested_at=now`; API không trả lại `payment_url`. UI giải thích nếu đã thanh toán ở tab VNPay, credit vẫn được cộng sau xác nhận.
3. Sau `expires_at + 15 phút`, chỉ kết luận `EXPIRED` khi QueryDR hợp lệ trả `91` ở ít nhất hai lần khác nhau. Nếu gateway lỗi, giữ `PENDING`/cờ cần hỗ trợ và cảnh báo.
4. IPN thành công đến muộn sau `EXPIRED` vẫn có thể chốt `SUCCESS` và cộng credit một lần. Lưu `completed_by`, thời điểm, trạng thái cũ và gateway transaction để admin tra cứu.
5. Nếu khách báo đã bị trừ tiền nhưng order chưa SUCCESS, admin dùng requery; không điều chỉnh ví thủ công trước khi kiểm gateway. Nếu cần bút toán thủ công, bắt buộc reason và audit tham chiếu order.

## 7. Checklist nghiệm thu cuối

- [ ] Mọi đường tạo/sửa/trạng thái tin đều tuân theo contract §2.3; không đăng tin có phí mà không có term/ledger.
- [ ] Gói miễn phí chỉ 30 ngày; gia hạn cùng post tạo term mới, không vướng unique key.
- [ ] Hai request publish hoặc debit đồng thời không trừ hai lần/âm ví; hai request tạo order không vượt 3 PENDING.
- [ ] IPN/QueryDR verify độc lập, đúng merchant/order/gateway/amount; Return không đổi trạng thái.
- [ ] `QueryDR 00/01`, `91` sớm, timeout và chữ ký lỗi không bị ghi `FAILED`.
- [ ] IPN lặp hoặc đến muộn chỉ có một TOPUP; gateway transaction number không gắn hai order.
- [ ] MOCK không hoạt động ở môi trường có dữ liệu/người dùng thật.
- [ ] Migration dữ liệu cũ có báo cáo và ngoại lệ grandfather đã duyệt; app khởi động sạch ở hai loại DB.
- [ ] Ba phép đối soát ở §5F không phát hiện lệch sau toàn bộ E2E.
- [ ] FE, admin permission, audit, email sau commit, log đã che dữ liệu và tài liệu API hoàn tất.
