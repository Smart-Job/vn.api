# Thanh toán — Kế hoạch triển khai sau phản biện (v2.5, 2026-10-28)

> ⚠️ **Hướng kinh doanh đã đổi (2026-10-28): gói VIP theo tháng cho công ty — xem [`vip-subscription-design.md`](vip-subscription-design.md).** Ví nạp tiền, gói đăng tin từng lần, mua nổi bật và mua phút lẻ trong file này **không còn áp dụng**; chỉ phần hạ tầng VNPay (tạo đơn, ký, IPN, QueryDR, MOCK, trang kết quả) còn giá trị.

> **v2.5** — phút gọi **tặng kèm gói đăng tin** (`post_packages.call_minutes_grant`, minute ledger `PACKAGE_GRANT`); mua thêm phút chỉ là phương án phụ (2 gói); bỏ 60 phút tặng khi tạo ví, thay bằng 60 phút chuyển đổi cho Company có sẵn.

> **Luồng sản phẩm (NTD thấy gì, làm gì, từng tình huống, ví dụ xuyên suốt):** [`payment-feature-flows.md`](payment-feature-flows.md). File này là phần kỹ thuật tương ứng.
>
> **v2.4** — đưa **tin nổi bật** vào phạm vi (§2.7, cổng H); thêm **gia hạn sớm** nối tiếp kỳ đăng (`POST /posts/{id}/renew`); `returnContext` trên đơn nạp để quay lại việc đang làm dở; thống kê hiệu quả tin `post_daily_stats`; bộ email nhắc hạn cho cả ba dịch vụ.
>
> **v2.3** — thêm **mua phút gọi phỏng vấn online** cho nhà tuyển dụng (§2.6, cổng G): gói phút mua bằng tiền ví, tặng phút ban đầu, **giữ phút khi đặt lịch ONLINE**, **quyết toán theo thời lượng gọi thực tế** từ VideoSDK sau khi phòng đóng.
>
> **v2.2** — đổi mô hình sang **ví tiền đồng + gói đăng tin ưu đãi**: bỏ đơn vị credit; `service_prices` → `post_packages` (giá gốc, giá ưu đãi có thời hạn, giới hạn lượt dùng); lượt miễn phí thành gói **Dùng thử 0đ**; `post_publication_terms` → `post_package_usages`; gói nạp → `topup_packages` với tiền tặng ghi bút toán riêng (§2.5).
>
> **v2.1** — vá sau rà soát: giữ nguyên contract API đăng tin (§2.3), bảng diễn giải mã kết quả (2.1a), unique `gateway_txn_no` chỉ cho `SUCCESS`, hạn mức PENDING bỏ qua đơn đã huỷ, migration cắt `expire_date`, profile MOCK cụ thể, quy tắc `vnp_RequestId`/`94`, đường dẫn seed, chính sách tin bị moderation chặn (§6.6).
>
> **Tài liệu duy nhất để code theo.** Đây là kế hoạch thay thế cho [`payment-implementation-plan.md`](payment-implementation-plan.md) khi bắt đầu code. Giữ bản v1 và [`payment-design.md`](payment-design.md) làm tài liệu tham khảo; các quyết định và điều kiện nghiệm thu trong file này được ưu tiên nếu hai bản cũ mâu thuẫn.
>
> Phạm vi: VNPay **sandbox**, **ví tiền đồng** theo Company, **gói đăng tin ưu đãi** (Dùng thử 0đ tối đa 2 lần, 15/30/60 ngày), trừ tiền ví khi bắt đầu **một kỳ đăng tin mới** và tin hiển thị đúng số ngày của gói; **phút gọi phỏng vấn online tặng kèm gói đăng tin**, mua thêm khi thiếu (§2.6); **tin nổi bật** (§2.7). Hoàn tiền thật, tạm dừng thời gian khi tin bị ẩn và chặn cứng giữa cuộc gọi để giai đoạn sau. Số dư ví chỉ dùng để mua dịch vụ trên SmartHire, **không** rút ra tiền mặt.

## 1. Những điểm phải chốt trước khi triển khai

| Chủ đề | Quyết định v2 | Lý do |
|---|---|---|
| Mô hình bán | **Ví tiền đồng** (nạp 100.000đ → ví 100.000đ) + **gói đăng tin** chọn lúc đăng. Không có đơn vị credit | HR hiểu ngay “đăng bài thì trừ tiền, số ngày theo gói”; bỏ bước quy đổi |
| Gói đăng tin | `post_packages`: giá gốc, giá ưu đãi, ưu đãi có thời hạn, giới hạn lượt dùng/công ty (§2.5) | Bán theo kiểu “gói ưu đãi” như các trang tuyển dụng |
| Điểm thu phí | Tất cả đường chuyển tin sang `ACTIVE` đi qua **một** hàm `publishOrReopen()`; cập nhật nội dung không tự thu phí | Hiện POST tạo tin, PUT sửa tin và PATCH trạng thái đều có thể gọi `activate()` |
| Kỳ đăng | Mỗi lần hết `paid_until` rồi đăng lại tạo một `post_package_usages` mới (“tin X dùng gói Y”); usage có giá > 0 có đúng một ledger `SPEND` | Cho phép gia hạn cùng post, truy vết giá và idempotency theo từng kỳ |
| Miễn phí | Là gói **Dùng thử** giá 0đ, 30 ngày, `max_uses_per_company = 2`; không có cột/bút toán miễn phí riêng | Thêm gói “khách mới” sau này chỉ là thêm một dòng gói |
| Phút gọi phỏng vấn | Company có **số dư phút** riêng. Phút **tặng kèm mỗi gói đăng tin** (Dùng thử 30 · 15 ngày 60 · 30 ngày 120 · 60 ngày 240); **mua thêm** bằng tiền ví chỉ là phương án phụ. Đặt lịch ONLINE **giữ** `duration_minutes`; sau buổi gọi **trừ theo thời lượng thực tế** (VideoSDK) và nhả phần giữ (§2.6) | Gọi video ngoài thị trường gần như miễn phí nên không bán riêng; vẫn kiểm soát chi phí VideoSDK; giữ phút trước để ứng viên không bao giờ bị chặn vào phòng vì NTD hết phút |
| Tin nổi bật | Gói 7/14 ngày mua bằng ví cho tin đang mở; khối “Việc làm nổi bật” (tối đa 3 tin khớp bộ lọc, xoay vòng theo giờ) ở trang 1 tìm kiếm + mục trang chủ + nhãn “Nổi bật”; **không đổi** contract `/api/v1/posts/search` (§2.7) | Bán được “hiển thị tốt hơn” mà không phá phân trang/thứ tự hiện có |
| Gia hạn tin | `POST /posts/{id}/renew`: kỳ mới bắt đầu `max(now, paid_until)` — gia hạn sớm không mất ngày | Email “sắp hết hạn → Gia hạn” phải dùng được trước khi tin hết hạn |
| Quay lại việc dở | Đơn nạp lưu `return_context` (`PUBLISH_POST`/`FEATURE_POST`/`BUY_CALL_MINUTES`/`SCHEDULE_INTERVIEW` + id); server chỉ trả lại, **không** tự thực hiện | Nối luồng thiếu tiền → nạp → tiếp tục, để các dịch vụ không rời rạc |
| Ưu đãi khi nạp | `topup_packages.bonus_amount` (VD nạp 500k tặng 50k) ghi bút toán `TOPUP_BONUS` riêng; doanh thu chỉ tính tiền VNPay thực nhận | Không tính nhầm tiền tặng thành doanh thu |
| Nguồn xác nhận | Chỉ IPN đã ký hoặc QueryDR có chữ ký phản hồi hợp lệ mới chốt kết quả. Ngoại lệ local: `VNPAY_CONFIRM_FROM_RETURN=true` cho Return URL đã ký đi qua cùng bộ xử lý (mặc định `false`) | Return URL chỉ điều hướng và hiển thị; ở local VNPay không gọi IPN về được và QueryDR sandbox đang trả 99 |
| QueryDR | Phân biệt `SUCCESS`, `DEFINITIVE_FAILURE`, `PENDING`, `NOT_FOUND`, `QUERY_ERROR`, `REVIEW_REQUIRED` | `vnp_ResponseCode` của QueryDR là kết quả **truy vấn**, không phải trực tiếp kết quả thanh toán |
| Huỷ từ HR | Ghi `cancel_requested_at`, dừng đưa lại URL cho FE; vẫn đối soát đến khi có kết quả. Đơn đã yêu cầu huỷ **không tính** vào hạn mức 3 PENDING (§4) | Không thể vô hiệu hóa một URL thanh toán VNPay đã phát hành chỉ bằng đổi trạng thái nội bộ; không để HR bị khóa mua ~40 phút sau khi huỷ |
| MOCK | Bật/tắt **chỉ bằng cờ** `app.payment.mock.enabled` (`PAYMENT_MOCK_ENABLED`, mặc định `false`), không tách file cấu hình theo profile. Chỉ bật ở dev / demo có **DB và tài khoản riêng** | Tránh cộng tiền ví không có thanh toán trên server có người dùng thật |
| Contract API cũ | Giữ nguyên `/api/v1/...` và request/response của POST/PUT/PATCH tin; chỉ thêm trường tùy chọn và endpoint mới (§2.3) | FE hiện tại tiếp tục chạy; không đập lại module post |
| Admin permission | Seed permission nhưng cấp quyền bằng quy trình RBAC được rà soát, kiểm thử tài khoản demo | Migration hiện tại chủ ý không tự gán quyền mới |

### Tài liệu VNPay cần dùng khi code

- [PAY, IPN và Return URL](https://sandbox.vnpayment.vn/apis/docs/thanh-toan-pay/pay.html): tham số, chữ ký, `vnp_Amount × 100`, mã kết quả.
- [QueryDR](https://sandbox.vnpayment.vn/apis/docs/truy-van-hoan-tien/querydr%26refund.html): chuỗi ký request/response, mã `91`, trạng thái giao dịch.
- Không dùng một test “tự ký rồi tự verify” làm bằng chứng duy nhất. Cần vector checksum độc lập và một giao dịch sandbox thật trong giai đoạn gateway.

## 2. Hợp đồng nghiệp vụ và bất biến

### 2.1 Đơn thanh toán (nạp tiền vào ví)

`PENDING` là trạng thái chờ kết quả. `SUCCESS` chỉ khi có kết quả đã xác thực, đúng merchant, đúng order, đúng gateway, đúng số tiền, `vnp_ResponseCode=00` **và** `vnp_TransactionStatus=00`. `FAILED` chỉ khi có kết quả thất bại xác định. `EXPIRED` chỉ khi qua thời gian thanh toán và thời gian chờ, QueryDR hợp lệ nhiều lần vẫn không thấy giao dịch. `REVIEW_REQUIRED` dùng cho kết quả mâu thuẫn, nghi ngờ hoặc đảo giao dịch.

| Đầu vào | Hành động |
|---|---|
| IPN hợp lệ, thành công, đơn chưa `SUCCESS` | Khóa order → khóa wallet → chuyển `SUCCESS`, cộng ví, ghi đúng một `TOPUP` (= `amount_vnd`) và, nếu gói nạp có tặng, đúng một `TOPUP_BONUS` (= `bonus_amount`); commit cùng transaction |
| IPN hợp lệ, thất bại xác định (bảng 2.1a) | Chuyển `FAILED` nếu chưa có kết quả thanh toán thành công; không cộng ví |
| QueryDR `ResponseCode=00`, `TransactionStatus=00` | Xử lý giống IPN thành công sau khi kiểm chữ ký response và số tiền |
| QueryDR `ResponseCode=00`, `TransactionStatus=02` | Thất bại xác định → `FAILED` (nếu chưa `SUCCESS`) |
| QueryDR `TransactionStatus=01` | Giữ `PENDING`, lên lịch hỏi lại |
| QueryDR `ResponseCode=91` | Giữ `PENDING` trong grace period; sau đó có thể `EXPIRED` theo chính sách ở §6 |
| QueryDR `ResponseCode=94` (truy vấn trùng/quá dày) | Giữ `PENDING`, lùi lịch hỏi lại; **không** tính là một lần “không thấy giao dịch” |
| QueryDR timeout, `02/03/97/99`, chữ ký response sai | Giữ `PENDING`, log lỗi, retry/cảnh báo; **không** suy ra thanh toán thất bại |
| Trạng thái nghi ngờ/đảo hoặc hai nguồn báo khác nhau | Nếu chưa `SUCCESS`, chuyển `REVIEW_REQUIRED`; nếu đã `SUCCESS`, giữ trạng thái và đặt cờ cần rà soát. Cảnh báo admin; không tự trừ ví đã tiêu hoặc tự tạo bút toán hoàn |
| IPN thành công gửi lại | Trả `RspCode=02`, không cộng ví lần hai |
| IPN thành công đến sau yêu cầu huỷ hoặc sau `EXPIRED` | Vẫn ghi nhận `SUCCESS` và cộng ví đúng một lần; lưu lịch sử chuyển trạng thái và cảnh báo admin |

**Bảng 2.1a — Diễn giải kết quả (IPN và QueryDR khi `ResponseCode` của truy vấn = `00`).** Quyết định theo `vnp_TransactionStatus`, không theo riêng `vnp_ResponseCode` của thanh toán:

| `vnp_TransactionStatus` | `vnp_ResponseCode` (thanh toán) | Kết quả nội bộ |
|---|---|---|
| `00` | `00` | `SUCCESS` (sau khi kiểm merchant/order/gateway/amount) |
| `00` | khác `00` | `REVIEW_REQUIRED` (hai trường mâu thuẫn) |
| bất kỳ | `07` (trừ tiền thành công nhưng nghi ngờ) | `REVIEW_REQUIRED` — **không** `FAILED` |
| `02` | `09/10/11/12/13/24/51/65/75/79/99` | `FAILED` (thất bại xác định; `24` = khách huỷ) |
| `01` | bất kỳ | Giữ `PENDING` |
| `04` (đảo), `07` (nghi gian lận), `05/06/09` (liên quan hoàn tiền — GĐ1 không dùng refund) | bất kỳ | `REVIEW_REQUIRED`; nếu đơn đã `SUCCESS` thì giữ và đặt cờ rà soát |
| giá trị lạ / thiếu | bất kỳ | `REVIEW_REQUIRED`, log nguyên payload |

Áp dụng **dòng đầu tiên khớp, đọc từ trên xuống** (VD `02` + `07` → `REVIEW_REQUIRED`, không phải `FAILED`). Bảng này nằm trong một hàm thuần (`VnPayResultInterpreter`) có unit test cho từng dòng; IPN và QueryDR dùng chung.

`FAILED` và `EXPIRED` là kết luận vận hành, nhưng **không được làm mất một thanh toán thành công đến muộn**. Việc mở lại cần sự kiện đã xác thực và audit. `SUCCESS` không tự chuyển ngược sang thất bại; kết quả đảo giao dịch được đánh dấu để xử lý riêng.

Các trường callback phải kiểm: checksum trước khi xử lý, tập tham số bắt buộc không thiếu/trùng, `vnp_TmnCode`, `vnp_TxnRef`, gateway của order, số tiền nguyên dương chia hết cho 100 và khớp snapshot. Giới hạn độ dài dữ liệu đầu vào. Lưu `gateway_txn_no` và đặt unique `(gateway, gateway_txn_no)` **chỉ cho order `SUCCESS`** (partial index `WHERE status = 'SUCCESS'`). Giao dịch khách huỷ/thất bại có thể mang `vnp_TransactionNo=0` hoặc giá trị lặp — unique trên mọi order sẽ làm IPN của đơn huỷ thứ hai lỗi `99` và bị VNPay gửi lại 10 lần (kiểm lại giá trị thực tế ở giao dịch sandbox cổng D). Trước khi chốt `SUCCESS`, nếu `gateway_txn_no` đã gắn với một order `SUCCESS` khác thì chuyển review thay vì cộng ví.

### 2.2 Ví và kỳ đăng

- Mọi số tiền là **số nguyên VND** (`BIGINT`), không có đơn vị trung gian.
- `wallets.balance = SUM(wallet_ledger_entries.amount)` trong mọi transaction đã commit. Ledger append-only; sửa sai bằng entry bù có lý do và actor.
- Mỗi `payment_order SUCCESS` có **đúng một** entry `TOPUP` và tối đa **một** entry `TOPUP_BONUS` tham chiếu order đó. Unique partial index ở DB là chốt cuối.
- Mỗi `post_package_usage` có `charged_price > 0` có **đúng một** entry `SPEND` (= `-charged_price`) tham chiếu usage ID; usage giá 0đ (Dùng thử, gói được admin đặt 0đ) **không** có ledger entry. Cùng một post được có nhiều usage ở các lần gia hạn.
- Mỗi `post_package_usage` có `call_minutes_granted > 0` có **đúng một** minute ledger `PACKAGE_GRANT` cùng số phút, ghi **trong cùng transaction** với usage (khóa wallet đã có trong luồng publish/renew).
- Một tin đang còn `paid_until > now` có thể đóng rồi mở lại, không tạo usage mới và không mất tiền. `expire_date` luôn không vượt `paid_until` khi tin đang ACTIVE.
- **Gia hạn** (`renew`) tạo usage mới với `starts_at = max(now, paid_until cũ)`, `ends_at = starts_at + duration_days`; `paid_until = ends_at`; `expire_date = paid_until` mới. Tin ACTIVE còn hạn được gia hạn sớm không bị gián đoạn; tin ACTIVE đã quá hạn hoặc CLOSED cũng gia hạn qua cùng endpoint (CLOSED thì chuyển `ACTIVE`). Usage nối tiếp không được chồng thời gian (`starts_at ≥ ends_at` của usage trước, kiểm dưới khóa post).
- Giá, số ngày, tên gói của usage lưu snapshot tại lúc publish; admin sửa gói hoặc ưu đãi hết hạn sau đó không thay usage cũ.
- Không cho `ACTIVE` khi post bị moderation `HIDDEN`/`REJECTED` (dùng `PostPublicationPolicy.isAllowed`) hoặc Company không còn `VERIFIED`. Đây là **hành vi mới**: `activate()` hiện chưa kiểm moderation. Việc admin gỡ một tin đã trả phí cần chính sách hỗ trợ thủ công trong GĐ1 (§6.6); GĐ2 mới tự động hoàn theo quy tắc đã thống nhất.
- Moderation hiện là **hậu kiểm**: tin `ACTIVE` hiển thị ngay, `PENDING` chỉ là trạng thái suy ra (chưa có quyết định admin), chỉ `HIDDEN`/`REJECTED` mới chặn. Vì vậy thu phí tại lúc publish là đúng; không cần giữ tiền chờ duyệt.

### 2.3 Các đường API đăng tin hiện có — giữ nguyên contract

Code hiện tại cho `EmployerPostRequest.status` đi qua `createEmployerPost()` và `updateEmployerPost()` (`applyRequest` → `applyStatus`, [EmployerPostServiceImpl.java:207](../src/main/java/org/backend/post/service/impl/EmployerPostServiceImpl.java)), ngoài `updateEmployerPostStatus()`. **Không đổi contract của ba endpoint**; chỉ đổi điểm hội tụ bên trong:

1. `POST /api/v1/employer/posts`, `PUT /api/v1/employer/posts/{id}`, `PATCH /api/v1/employer/posts/{id}/status` giữ nguyên request/response hiện tại. FE cũ không phải sửa để tiếp tục chạy.
2. `applyStatus(post, ACTIVE)` là **chỗ duy nhất** gọi `publishOrReopen(post, postPackageCode, expectedPrice)`. Vì cả ba endpoint đều qua `applyStatus`, không còn đường đăng tin không qua thu phí. Không thêm nhánh thu phí ở controller hay service khác.
3. Hai trường **tùy chọn** thêm vào `EmployerPostRequest` và `UpdateEmployerPostStatusRequest`:
   - `postPackageCode`: gói HR chọn. Null → nếu Company còn lượt **Dùng thử** thì dùng gói Dùng thử, hết lượt thì dùng gói mặc định (`POST_30D`). Nhờ vậy FE cũ không gửi gì vẫn đăng được 2 tin đầu miễn phí.
   - `expectedPrice`: giá HR thấy ở `publish-quote`. Nếu khác giá đang áp dụng lúc publish (VD ưu đãi vừa hết hạn) → `409 POST_PACKAGE_PRICE_CHANGED` kèm giá mới, không trừ tiền. Null → không kiểm (client cũ).
4. `POST` tạo tin kèm `status=ACTIVE`: lưu tin trước để có `post.id`, rồi publish **trong cùng transaction** qua `publishOrReopen()`; thiếu tiền thì rollback cả việc tạo tin và trả `WALLET_INSUFFICIENT_BALANCE` (kèm số tiền cần, số dư hiện có).
5. `PUT` gửi `status` bằng status hiện tại (`ACTIVE` → `ACTIVE`): **không** thu phí, kể cả khi `paid_until` đã qua — sửa nội dung không bao giờ tự gia hạn. Chỉ chuyển từ trạng thái khác sang `ACTIVE` mới đi vào `publishOrReopen()`. Muốn gia hạn (còn hạn hoặc đã hết hạn): FE gọi `publish-quote`, rồi `POST /posts/{id}/renew` (§2.2).
6. `CLOSED`/`DRAFT` không thu phí. `publishOrReopen()` dùng cùng chính sách khóa của `PostPublicationPolicy.lockPost`.
7. **Hành vi mới FE cần biết** (không đổi cấu trúc API): lỗi `WALLET_INSUFFICIENT_BALANCE`, `POST_PACKAGE_PRICE_CHANGED`, `POST_PACKAGE_USAGE_LIMIT_REACHED`; lỗi khi đăng tin đang bị moderation `HIDDEN`/`REJECTED` (hiện `activate()` chưa kiểm moderation); `EmployerPostResponse` thêm `paidUntil` và gói đang dùng; endpoint mới `GET /posts/{id}/publish-quote`.

Code cũ chỉ sửa: `EmployerPost` (+`paidUntil`), `EmployerPostServiceImpl.applyStatus/activate`, hai request DTO (+`postPackageCode`, `expectedPrice`), `EmployerPostController` (+`publish-quote`), `SecurityConfig` (2 route public), `PermissionSeedingJob`, `ErrorMessage`, i18n, `application.yml`. Phần còn lại nằm trong package mới `org.backend.payment`.

### 2.4 API thống nhất cho GĐ1

| Method | Path | Quyền và tác dụng |
|---|---|---|
| `GET` | `/api/v1/employer/payments/topup-packages` | Employer xem gói nạp active (số tiền, tiền tặng nếu có) |
| `GET` | `/api/v1/employer/post-packages?serviceType=POST_PUBLISH\|POST_FEATURED` | Employer xem gói đăng tin / gói nổi bật active: giá gốc, giá đang áp dụng, nhãn ưu đãi, hạn ưu đãi, lượt còn lại với gói có giới hạn |
| `POST` | `/api/v1/employer/payments/orders` | Employer đã xác minh tạo order từ `topupPackageId`, gateway, `returnContext` tùy chọn (kiểm `action` thuộc danh sách cho phép và id thuộc Company); không nhận số tiền từ client. `GET orders/{code}` trả lại `returnContext` |
| `POST` | `/api/v1/employer/payments/orders/search` | Employer chỉ thấy đơn của Company mình |
| `GET` | `/api/v1/employer/payments/orders/{code}` | Employer xem trạng thái order để FE poll |
| `POST` | `/api/v1/employer/payments/orders/{code}/cancel` | Đặt `cancel_requested_at`, trả thông điệp chờ đối soát |
| `GET` | `/api/v1/employer/wallet` | Số dư (VND) và số lượt Dùng thử còn lại |
| `POST` | `/api/v1/employer/wallet/ledger/search` | Lịch sử biến động số dư theo Company |
| `GET` | `/api/v1/employer/posts/{id}/publish-quote` | **Mới.** Danh sách gói kèm giá đang áp dụng, `affordable`, lượt còn lại, gói mặc định/được chọn sẵn, `paidUntil` hiện tại và ngày hết hạn nếu gia hạn; tham khảo, không giữ giá |
| `POST` | `/api/v1/employer/posts/{id}/renew` | **Mới.** `{postPackageCode, expectedPrice}` → usage nối tiếp từ `max(now, paid_until)` |
| `GET` | `/api/v1/employer/posts/{id}/feature-quote` | **Mới.** Gói nổi bật, giá đang áp dụng, số ngày đăng còn lại, `featuredUntil` hiện tại |
| `POST` | `/api/v1/employer/posts/{id}/feature` | **Mới.** `{featuredPackageCode, expectedPrice}` → trừ ví, nổi bật (§2.7) |
| `GET` | `/api/v1/employer/posts/{id}/stats` | **Mới.** Lượt hiển thị nổi bật, lượt xem, hồ sơ theo ngày; trung bình trong/ngoài thời gian nổi bật |
| `POST` | `/api/v1/posts/featured/search` | **Mới, public.** Cùng body bộ lọc với `/posts/search`; trả tối đa `limit` (3 cho tìm kiếm, 8 cho trang chủ) tin đang nổi bật khớp bộ lọc, xoay vòng theo giờ |
| `POST` / `PUT` / `PATCH` | `/api/v1/employer/posts`, `/{id}`, `/{id}/status` | **Giữ nguyên contract.** Chuyển sang `ACTIVE` đi qua `publishOrReopen()`; `postPackageCode`, `expectedPrice` tùy chọn (§2.3) |
| `GET` | `/api/v1/employer/call-minutes` | Số dư phút, phút đang giữ, phút khả dụng |
| `GET` | `/api/v1/employer/call-minutes/packages` | Gói phút **mua thêm** active: số phút (+ tặng), giá gốc, giá đang áp dụng, nhãn ưu đãi |
| `POST` | `/api/v1/employer/call-minutes/purchases` | `{packageCode, expectedPrice}` → trừ tiền ví, cộng phút; thiếu tiền → `WALLET_INSUFFICIENT_BALANCE` |
| `POST` | `/api/v1/employer/call-minutes/ledger/search` | Lịch sử phút: mua, tặng, giữ/nhả theo buổi, trừ theo buổi |
| `POST` / `PUT` | `/api/v1/employer/applications/{applicationId}/interviews`, `/api/v1/employer/interviews/{id}` | **Giữ nguyên contract.** Buổi ONLINE giữ phút; thiếu phút → `CALL_MINUTES_INSUFFICIENT` (§2.6) |
| `GET` | `/api/v1/webhooks/vnpay/ipn` | Public, chỉ xử lý khi checksum và nội dung hợp lệ |
| `GET` | `/api/v1/payments/vnpay/return` | Public, chỉ redirect về FE |

Admin có search/detail order và gateway log, requery, search wallet/ledger, adjust, CRUD gói nạp và gói đăng tin, stats theo cổng F. Mọi API ghi admin kiểm permission trong service và ghi audit; không chỉ dựa vào annotation ở controller. MOCK là endpoint riêng nêu ở cổng A/C và vắng mặt ngoài môi trường cách ly.

### 2.5 Gói đăng tin và giá ưu đãi

**HR thấy khi bấm “Đăng tin”** (dữ liệu seed, admin sửa được):

| Mã | Gói | Thời hạn | Giá gốc | Giá ưu đãi | Kèm phút gọi | Giới hạn | Ghi chú |
|---|---|---|---|---|---|---|---|
| `TRIAL_30D` | Dùng thử | 30 ngày | — | **0đ** | 30 | 2 lần / công ty | |
| `POST_15D` | Tin 15 ngày | 15 ngày | 35.000đ | **30.000đ** | 60 | — | |
| `POST_30D` ⭐ | Tin 30 ngày | 30 ngày | 60.000đ | **50.000đ** | 120 | — | Mặc định, “Tiết kiệm 17%” |
| `POST_60D` | Tin 60 ngày | 60 ngày | 120.000đ | **90.000đ** | 240 | — | Ưu đãi có thời hạn (VD đến 31/12) |

HR chọn gói → xác nhận → server lấy **giá đang áp dụng** tại thời điểm publish, trừ tiền ví, tin hiển thị đúng số ngày của gói (`paid_until = now + duration_days`). Ví không đủ → FE hiện nút **“Nạp thêm”** → luồng VNPay.

**Quy tắc giá đang áp dụng** (hàm thuần `PostPackagePricing.effectivePrice(pkg, now)`, có unit test ranh giới):

| Trường hợp | Giá áp dụng | Hiển thị |
|---|---|---|
| `original_price` null | `price` | Không gạch giá |
| Không đặt `promo_from`/`promo_to` | `price` (giảm giá cố định) | Gạch `original_price`, hiện `price` + `promo_label` |
| `promo_from ≤ now < promo_to` | `price` | Như trên + “Ưu đãi đến …” |
| Ngoài khoảng ưu đãi | `original_price` | Không gạch giá, ẩn `promo_label` |

Ràng buộc: `price ≥ 0`; `original_price` null hoặc `≥ price`; nếu có một trong hai mốc ưu đãi thì phải có cả hai và `promo_from < promo_to`. Mốc thời gian lưu `TIMESTAMPTZ`, so với `Clock` của server.

**Giới hạn lượt dùng:** `max_uses_per_company` null = không giới hạn. Đếm `post_package_usages` của Company theo `package_id` **dưới khóa Company** (luồng publish đã khóa Company trước, §4) → không vượt giới hạn khi hai tin publish đồng thời. Hết lượt → `POST_PACKAGE_USAGE_LIMIT_REACHED`.

**Gói mặc định:** đúng một gói active có `is_default = true` (partial unique index “tối đa một” + service bảo đảm “có một”). Gói mặc định phải có giá > 0 và không giới hạn lượt; Dùng thử không được làm mặc định.

**Ưu đãi khi nạp:** `topup_packages` có `amount` (tiền HR trả qua VNPay) và `bonus_amount` (tiền tặng, mặc định 0). Seed: 100.000đ; 200.000đ; 500.000đ tặng 50.000đ. Khi order `SUCCESS`: `TOPUP` = `amount`, `TOPUP_BONUS` = `bonus_amount`. Báo cáo doanh thu chỉ cộng `payment_orders.amount_vnd` của order `SUCCESS`; tiền tặng hiển thị riêng (“tiền khuyến mãi đã phát”).

### 2.6 Phút gọi phỏng vấn online

**Bối cảnh code hiện có** (module `interview`, xem [interview-design.md](interview-design.md) §5.4, §7.4, §7.6): phòng VideoSDK chỉ tạo khi có người `join`; phòng tự đóng ở `joinClosesAt` (= giờ kết thúc + 30 phút); `syncCallStats` lấy sessions từ VideoSDK và ghi `interviews.call_duration_seconds` (tổng thời lượng các phiên, gồm cả phòng cũ trước khi dời lịch); `InterviewRoomListener` đóng phòng và sync khi buổi `ENDED`; `closeExpiredRooms` đóng phòng sót và sync. VideoSDK tính phí ~$0.004/phút/người (~200đ/phút cho buổi 2 người).

**Định vị (đã chốt — hướng A):** phút gọi **không bán như dịch vụ chính** vì gọi video ngoài thị trường gần như miễn phí. Phút **tặng kèm gói đăng tin**; mua thêm chỉ là phương án phụ khi thiếu. Luồng sản phẩm: [`payment-feature-flows.md`](payment-feature-flows.md) §4.

**Nguồn phút:**

| Nguồn | Số phút | Khi nào | Minute ledger |
|---|---|---|---|
| **Kèm gói đăng tin** (`post_packages.call_minutes_grant`) | `TRIAL_30D` 30 · `POST_15D` 60 · `POST_30D` 120 · `POST_60D` 240; gói `POST_FEATURED` = 0 | Cùng transaction với tạo `post_package_usage` (publish hoặc renew) | `PACKAGE_GRANT`, unique theo `post_package_usage_id` |
| Chuyển đổi (một lần) | 60 | Migration, cho Company đã tồn tại trước khi bật tính năng | `GRANT` có reason “Tặng chuyển đổi” |
| **Mua thêm** (phụ) | `CALL_60M` 60 phút ~~40.000đ~~ **30.000đ** · `CALL_300M` 300 phút ~~200.000đ~~ **120.000đ** | Khi NTD chủ động mua | `PURCHASE`, unique theo `call_minute_purchase_id` |

Công ty mới **không** được tặng phút khi tạo ví (`app.call-minutes.initial-grant = 0`); phút đầu tiên đến từ lượt Dùng thử. Phút thuộc Company, **không** gắn với tin; tin đóng/hết hạn/bị ẩn **không** thu hồi phút. Chi phí VideoSDK tham chiếu: 120 phút × 2 người × ~$0.004 ≈ 24.000đ trên gói 30 ngày 50.000đ.

Mua thêm: chọn gói → trừ tiền ví (VND ledger `SPEND`) → cộng phút (minute ledger `PURCHASE`) **trong cùng transaction**; thiếu tiền → “Nạp thêm” → VNPay. Giá dùng chung quy tắc ưu đãi ở §2.5 (`PackagePricing.effectivePrice`), có `expectedPrice` → `409 CALL_MINUTE_PACKAGE_PRICE_CHANGED`.

**Số dư phút** nằm trên `wallets`: `call_minutes_balance`, `call_minutes_reserved`; `available = balance − reserved`; bất biến `0 ≤ reserved ≤ balance` (CHECK ở DB). Phút **không** đổi ngược ra tiền và GĐ1 không hết hạn.

**Vòng đời phút của một buổi phỏng vấn** — mỗi buổi ONLINE có **đúng một** dòng `interview_call_billings` (unique `interview_id`):

| Sự kiện (code hiện có) | Hành động với phút |
|---|---|
| NTD tạo buổi ONLINE (`EmployerInterviewServiceImpl.create`) | Khóa Company → wallet; `available ≥ duration_minutes` thì **giữ** `duration_minutes` (`reserved += d`, billing `RESERVED`, ledger `RESERVE`); không đủ → `400 CALL_MINUTES_INSUFFICIENT` kèm số phút cần/đang có, **không** tạo buổi |
| NTD sửa buổi (`update`): đổi `durationMinutes` | Giữ thêm/nhả bớt phần chênh (`RESERVE`/`RELEASE` theo delta); thiếu phút khi tăng → lỗi như trên |
| `update` đổi ONLINE → ONSITE | Nếu chưa có phiên gọi nào: nhả toàn bộ, billing `RELEASED`. Nếu đã có phiên (phòng cũ có `call_duration_seconds > 0`): chuyển sang chờ quyết toán như buổi kết thúc |
| `update` đổi ONSITE → ONLINE | Giữ phút như lúc tạo |
| `acceptReschedule` / đổi giờ không đổi thời lượng | Không đổi phần giữ |
| Ứng viên/NTD `join` | **Không** kiểm phút (đã giữ khi đặt lịch) → ứng viên không bao giờ bị chặn vì NTD hết phút |
| Buổi kết thúc (`complete`, `noShow`, `cancel`, `decline`, SYSTEM cancel qua `ApplicationClosedListener`) hoặc `closeExpiredRooms` | Sau khi `closeRooms` + `syncCallStats` xong (`InterviewRoomListener`/job) → **quyết toán** |

**Quyết toán** (`CallMinuteBillingService.settle(interviewId)`, idempotent, khóa billing → wallet):

1. Chỉ chạy khi billing `RESERVED`/`PENDING_SETTLEMENT` **và** phòng đã đóng (`room_closed_at` hoặc không có phòng) **và** `call_synced_at` có giá trị sau khi đóng phòng. Chưa đủ điều kiện → để job thử lại.
2. `billed_seconds = interviews.call_duration_seconds` (thời lượng phiên — đúng cái VideoSDK tính tiền; không dùng `both_attended_seconds`).
3. `billed_minutes = billed_seconds < 60 ? 0 : ceil(billed_seconds / 60)` — dưới 1 phút (thử mic/camera) không tính.
4. `charged = min(billed_minutes, balance − reserved_của_các_buổi_khác)` (tức phần giữ của buổi này + phút khả dụng; không đụng phút đang giữ cho buổi khác); `shortfall = billed_minutes − charged` (chỉ xảy ra khi gọi lố quá phần giữ, tối đa tới `joinClosesAt`).
5. Một transaction: `reserved −= reserved_minutes`, `balance −= charged`; ledger `RELEASE` (+phần giữ) và `USAGE` (−`charged`); billing `SETTLED` lưu `billed_seconds`, `billed_minutes`, `charged_minutes`, `shortfall_minutes`, `settled_at`.
6. `shortfall > 0` → đặt cờ cho admin xem, email nhắc NTD mua thêm phút; **không** để số dư âm.

Buổi bị huỷ/từ chối **trước khi có phiên gọi** → quyết toán ra `billed = 0` → nhả hết. Sync lỗi (VideoSDK không truy cập được) → giữ `PENDING_SETTLEMENT`, job thử lại; quá 24h vẫn lỗi → cảnh báo admin, admin quyết toán tay với số liệu webhook (`call_duration_seconds` hiện có) và ghi audit.

**FE trong phòng:** hiển thị “còn khoảng N phút” = `reserved_minutes − ceil(call_duration_so_far/60)` (thông tin, không chặn cứng). Chặn cứng giữa cuộc gọi (job gọi `endSession` khi vượt phần giữ + phút khả dụng) để GĐ2.

**Cấu hình:** `app.call-minutes.initial-grant` (mặc định 0 — phút đến từ gói đăng tin), `app.call-minutes.migration-grant` (60, chỉ dùng trong migration), `app.call-minutes.min-billable-seconds` (60), `app.call-minutes.settlement-retry-hours` (24).

### 2.7 Tin nổi bật

Luồng sản phẩm, vị trí hiển thị và ví dụ: [`payment-feature-flows.md`](payment-feature-flows.md) §3. Phần kỹ thuật:

**Gói:** `post_packages` với `service_type = POST_FEATURED` (migration sửa `CHECK`), `duration_days` 7/14, cùng bộ cột giá §2.5. Seed `FEATURED_7D` (~~70.000đ~~ 50.000đ, mặc định của loại `POST_FEATURED`), `FEATURED_14D` (~~130.000đ~~ 90.000đ). Gói `POST_FEATURED` không được dùng ở luồng đăng tin và ngược lại.

**Mua (`POST /employer/posts/{id}/feature`)** — một transaction, khóa Company → post (`lockPost`) → wallet, kiểm **sau khi khóa**:

1. Post thuộc Company, `ACTIVE`, `paid_until > now`, `expire_date > now`, Company `VERIFIED`, `PostPublicationPolicy.isAllowed` → nếu không: `FEATURED_POST_NOT_OPEN`.
2. `start = max(now, featured_until hiện tại)`; `end = start + duration_days`; `end > paid_until` → `FEATURED_EXCEEDS_PUBLICATION` kèm số ngày đăng còn lại.
3. Giá đang áp dụng = `expectedPrice` (nếu gửi), không thì `409 POST_PACKAGE_PRICE_CHANGED`.
4. Tạo `post_featured_periods` (snapshot gói, giá), VND ledger `SPEND` (unique theo `post_featured_period_id`), `employer_posts.featured_until = end`; xóa cache tìm kiếm công khai.

**Hiển thị — không đổi `/api/v1/posts/search`:**

- `EmployerPostResponse` thêm `featured` (= `featured_until > now`), `featuredUntil` để FE gắn nhãn ở mọi nơi.
- `POST /api/v1/posts/featured/search` (permitAll trong `SecurityConfig`): `openSpecification(now)` + bộ lọc của `PublicPostFilterRequest` + `featured_until > now`; sắp theo `md5(id || date_trunc('hour', now))` (native/expression), `limit` 1–8. Cache 60 giây, khóa = bộ lọc + giờ; dùng `FailOpenCacheManager` như các cache công khai khác.
- Gia hạn tin (`renew`) không đổi `featured_until`; hết hạn đăng thì tin không qua `openSpecification` nên tự rời khối nổi bật.

**Thống kê hiệu quả:** bảng `post_daily_stats(post_id, stat_date, featured_impressions, detail_views)` PK `(post_id, stat_date)`. Tăng bằng `INSERT … ON CONFLICT DO UPDATE SET x = x + 1` trong `@Async` sau khi trả response (lỗi chỉ log): `featured_impressions` khi tin nằm trong kết quả `featured/search`; `detail_views` khi `GET /api/v1/posts/{id}` thành công và người xem không phải chủ tin. `GET /employer/posts/{id}/stats` ghép thêm số hồ sơ theo ngày từ `applications`, tính trung bình/ngày trong và ngoài các `post_featured_periods`.

**Thông báo:** job ngày (cùng `@Scheduled` hiện có hoặc job thanh toán) gửi `POST_EXPIRING` (3 ngày trước `paid_until`), `POST_EXPIRED`, `FEATURED_EXPIRING` (1 ngày trước), `FEATURED_ENDED` (kèm số liệu thống kê), `CALL_MINUTES_SHORTFALL`; mỗi email gửi một lần nhờ cột đánh dấu (`*_notified_at`) và UPDATE có điều kiện như `InterviewScheduler.sendReminders`.

## 3. Dữ liệu và migration

### 3.1 Các bảng

Giữ các bảng của bản v1 nhưng đổi tên/cột theo mô hình tiền đồng: `topup_packages` (thay `payment_packages`), `post_packages` (thay `service_prices`), `wallets`, `payment_orders`, `wallet_ledger_entries`, `payment_gateway_logs`, thêm `post_package_usages`. Chỉnh:

- `topup_packages`: `code`, `name`, `amount` (VND, `≥ 10000`), `bonus_amount` (`≥ 0`), `sort_order`, `recommended`, `active`, soft-delete. Bỏ `credits`/`bonus_credits`.
- `post_packages`: `code`, `name`, `service_type` (`POST_PUBLISH`, `POST_FEATURED` — cổng H thêm bằng migration sửa `CHECK`), `duration_days`, `original_price`, `price`, `promo_label`, `promo_from`, `promo_to`, `call_minutes_grant` (`INT NOT NULL DEFAULT 0`, `≥ 0`; gói `POST_FEATURED` phải = 0), `max_uses_per_company`, `is_default`, `sort_order`, `active`, soft-delete, các `CHECK` ở §2.5. Partial unique index `(service_type) WHERE is_default AND active AND NOT is_deleted` bảo đảm **tối đa một** default **mỗi loại**; service bảo đảm **có một** default active trước khi cho thay đổi catalog; chuyển default bỏ cờ cũ rồi đặt cờ mới trong cùng transaction.
- `wallets`: `company_id` unique, `balance` (VND, `CHECK ≥ 0`), `version`. **Bỏ** `free_posts_remaining` (lượt Dùng thử đếm từ usages).
- `payment_orders`: snapshot `topup_package_code/name`, `amount_vnd`, `bonus_amount` (bất biến); thêm `cancel_requested_at`, `review_required_at`, `review_reason`, `last_verified_no_transaction_at`; status thêm `REVIEW_REQUIRED`. Không dùng `CANCELLED` làm trạng thái tài chính cuối khi URL cổng còn hiệu lực. Lưu `gateway_create_date` (`vnp_CreateDate`) để dùng làm `vnp_TransactionDate` khi QueryDR. Index cho các order cần reconcile và unique partial `(gateway, gateway_txn_no) WHERE status = 'SUCCESS'` (xem §2.1).
- `payment_gateway_logs`: ghi loại `IPN`, `RETURN`, `QUERYDR`; lưu tham số cần đối soát sau khi giới hạn độ dài và che dữ liệu không cần thiết. Không lưu `HashSecret`. Log lỗi phải commit độc lập với transaction xử lý order để vẫn còn khi xử lý rollback; có retention và quyền admin đọc riêng.
- `wallet_ledger_entries`: `entry_type` ∈ `TOPUP`, `TOPUP_BONUS`, `SPEND`, `REFUND`, `ADJUST_PLUS`, `ADJUST_MINUS`; `CHECK` dấu (`SPEND`/`ADJUST_MINUS` < 0, còn lại > 0); `amount` và `balance_after` là VND. Partial unique cho `TOPUP` và cho `TOPUP_BONUS` theo `payment_order_id`; unique cho `SPEND` theo `post_package_usage_id`. Không đặt unique `(post_id, entry_type)` vì cần gia hạn. Trigger chặn UPDATE/DELETE.

Thêm bảng `post_package_usages` (“tin X đã dùng gói Y” = một kỳ đăng):

| Trường | Mục đích |
|---|---|
| `id`, `post_id`, `company_id`, `wallet_id`, `package_id` | Định danh kỳ đăng, chủ sở hữu, gói đã dùng |
| `starts_at`, `ends_at` | Hạn đã trả; `ends_at > starts_at` |
| `package_code`, `package_name`, `duration_days`, `original_price`, `charged_price`, `promo_label`, `call_minutes_granted` | Snapshot gói, **giá thực trả** (`charged_price = 0` với Dùng thử) và **số phút gọi đã tặng** tại lúc publish/renew |
| `created_at`, `created_by_user_id` | Truy vết |

Index `(company_id, package_id)` để đếm lượt dùng; `(post_id, starts_at DESC)` để xem lịch sử kỳ đăng của tin.

Bảng cho phút gọi (§2.6):

| Bảng | Trường chính | Ràng buộc |
|---|---|---|
| `wallets` (+cột) | `call_minutes_balance`, `call_minutes_reserved` | `CHECK (call_minutes_reserved BETWEEN 0 AND call_minutes_balance)`; ví mới bắt đầu 0 phút; Company có sẵn được 60 phút chuyển đổi trong migration (ledger `GRANT`, đúng một lần) |
| `call_minute_packages` (gói **mua thêm**) | `code`, `name`, `minutes`, `bonus_minutes`, cùng bộ cột giá §2.5 (`original_price`, `price`, `promo_label`, `promo_from`, `promo_to`), `max_uses_per_company`, `recommended`, `sort_order`, `active`, soft-delete | Dùng chung `@Embeddable PackagePrice` và `PackagePricing` với `post_packages` |
| `call_minute_purchases` | `company_id`, `wallet_id`, `package_id`, snapshot `package_code/name`, `minutes`, `bonus_minutes`, `original_price`, `charged_price`, `created_by_user_id`, `created_at` | Mỗi purchase có đúng một VND ledger `SPEND` (unique theo `call_minute_purchase_id`) và một minute ledger `PURCHASE` |
| `interview_call_billings` | `interview_id` (unique), `company_id`, `wallet_id`, `status` (`RESERVED`/`PENDING_SETTLEMENT`/`SETTLED`/`RELEASED`), `reserved_minutes`, `billed_seconds`, `billed_minutes`, `charged_minutes`, `shortfall_minutes`, `settled_at`, `settle_attempts`, `last_error`, `version` | Index `(status, created_at)` cho job |
| `call_minute_ledger_entries` | `wallet_id`, `company_id`, `entry_type` (`PACKAGE_GRANT`, `GRANT`, `PURCHASE`, `RESERVE`, `RELEASE`, `USAGE`, `ADJUST_PLUS`, `ADJUST_MINUS`), `minutes` (có dấu), `balance_after`, `reserved_after`, `ref_type`, `ref_id`, `reason`, `created_by_user_id`, `created_at` | Append-only (trigger); unique `PACKAGE_GRANT` theo `post_package_usage_id`, unique `PURCHASE` theo purchase, unique `USAGE` theo billing; `RESERVE`/`RELEASE` chỉ đổi `reserved_after`, `PACKAGE_GRANT/GRANT/PURCHASE/USAGE/ADJUST_*` đổi `balance_after` |

Bảng cho tin nổi bật, gia hạn và quay lại việc dở (§2.7, §2.2):

| Bảng / cột | Trường chính | Ràng buộc |
|---|---|---|
| `employer_posts` (+cột) | `featured_until`, `expiring_notified_at`, `featured_expiring_notified_at` | Index `(featured_until)` cho khối nổi bật |
| `post_featured_periods` | `post_id`, `company_id`, `wallet_id`, `package_id`, snapshot `package_code/name`, `duration_days`, `original_price`, `charged_price`, `starts_at`, `ends_at`, `created_by_user_id`, `created_at` | `ends_at > starts_at`; `ends_at ≤ paid_until` lúc mua; mỗi period đúng một VND `SPEND` |
| `post_daily_stats` | `post_id`, `stat_date`, `featured_impressions`, `detail_views` | PK `(post_id, stat_date)` |
| `payment_orders` (+cột) | `return_context` (`jsonb`: `action`, `postId`/`applicationId`, `packageCode`) | Kiểm hợp lệ lúc tạo đơn; chỉ trả lại cho chủ đơn |

VND ledger thêm `ref_type = CALL_MINUTE_PURCHASE`, `POST_FEATURED_PERIOD`; partial unique `SPEND` theo `call_minute_purchase_id` (bên cạnh unique theo `post_package_usage_id`). Interview ONLINE đã tồn tại trước migration (đang mở) **không** bị giữ phút ngược; tạo billing `RESERVED` với `reserved_minutes = 0` để vẫn quyết toán sau buổi (có thể ra `shortfall`, admin xử lý mềm).

Thêm `employer_posts.paid_until` để đọc nhanh. Việc tạo usage, trừ tiền ví (nếu giá > 0), ghi ledger, cập nhật `paid_until`/status/expire date đều chung một transaction.

### 3.2 Dữ liệu cũ

Trước migration chạy truy vấn thống kê `status`, `expire_date`, số tin có hạn bất thường xa tương lai, tin ACTIVE đã hết hạn và tin `expire_date IS NULL`. Không lấy toàn bộ `expire_date` client từng gửi làm hạn được miễn phí mà không kiểm.

Chính sách đề xuất: tin cũ đang còn hạn được grandfather đến `LEAST(expire_date, migration_time + 30 days)`; tin đã hết hạn có `paid_until = expire_date`; tin không có hạn được 30 ngày từ migration. **Cùng changeset** phải cắt `expire_date = LEAST(expire_date, paid_until)` cho mọi tin không phải DRAFT có `paid_until` (ACTIVE và CLOSED), để giữ bất biến `expire_date ≤ paid_until` ở §2.2; ghi số tin bị cắt hạn vào biên bản và báo HR/FE nếu có. DRAFT giữ `paid_until = NULL` và không đổi `expire_date`. Chụp mốc `migration_time` một lần cho cả migration, ghi số dòng từng nhóm vào biên bản triển khai. Nếu dữ liệu thật có hợp đồng thời hạn dài, lập danh sách ngoại lệ duyệt thủ công trước khi chạy. Tin cũ không cần usage/ledger giả và **không** bị tính vào 2 lượt Dùng thử; `paid_until` là ngoại lệ legacy có ghi chú trong tài liệu dữ liệu.

Migration có rollback kỹ thuật cho schema; **không** tự xóa bút toán tài chính khi rollback ứng dụng. Thử cả DB trống và bản sao DB có dữ liệu cũ.

## 4. Thứ tự khóa và giao dịch

| Luồng | Thứ tự khóa |
|---|---|
| Tạo order và kiểm hạn mức 3 PENDING | Company `FOR UPDATE` → kiểm count → tạo wallet nếu chưa có → insert order |
| IPN/QueryDR thành công | Order `FOR UPDATE` → wallet `FOR UPDATE` → order + ledger + balance |
| Publish | Company → post (`PostPublicationPolicy.lockPost`) → wallet; **sau khi khóa** kiểm lại owner, verified, moderation, `paid_until`, giá đang áp dụng (so `expectedPrice`) và số lượt đã dùng của gói |
| Admin adjust | Admin mutation lock → wallet |
| Mua gói phút | Company `FOR UPDATE` → wallet `FOR UPDATE` → purchase + VND `SPEND` + minute `PURCHASE` |
| Gia hạn tin / mua nổi bật | Company → post (`lockPost`) → wallet; như Publish |
| Tạo/sửa/huỷ buổi ONLINE (giữ/nhả phút) | Interview (luồng hiện có) → Company `FOR UPDATE` → wallet `FOR UPDATE` → billing. Gọi trong transaction hiện có của `EmployerInterviewServiceImpl` |
| Quyết toán phút | Gọi VideoSDK (sync) **ngoài** transaction → transaction mới: billing `FOR UPDATE` → wallet `FOR UPDATE`; kiểm lại `status` trước khi áp dụng |

Không có luồng khóa wallet rồi quay lại khóa order/post. Transaction gọi gateway qua mạng **không giữ khóa DB**: QueryDR lấy snapshot order, gọi cổng với timeout, sau đó mở transaction mới, khóa order và kiểm lại trạng thái trước khi áp dụng. Job nhiều instance cần claim/lease trong DB hoặc ShedLock; không chạy cùng một order song song.

Giới hạn 3 PENDING phải kiểm dưới khóa Company. Dựa vào `count` thông thường sẽ vượt hạn mức khi hai request tạo order đồng thời. Chỉ đếm `status = 'PENDING' AND cancel_requested_at IS NULL`; thêm giới hạn tổng **10 order / Company / giờ** (đếm theo `created_at`, mọi trạng thái) để huỷ-tạo liên tục không thành spam. Đơn code dùng định danh đủ ngẫu nhiên và unique DB; lỗi trùng cần retry ở transaction mới, không bắt unique violation rồi tiếp tục transaction đã hỏng.

## 5. Lộ trình triển khai

### A — Contract, sandbox và kiểm dữ liệu cũ (1–2 ngày công, chưa tính chờ cấp credential)

- Chốt API duy nhất: `/api/v1/employer/payments/...`, `/api/v1/employer/post-packages`, `GET /api/v1/webhooks/vnpay/ipn`, `GET /api/v1/payments/vnpay/return`, `POST /api/v1/employer/payments/mock/{code}/complete` chỉ ở môi trường cách ly.
- Chốt contract FE cho create/update/publish (hộp chọn gói, `expectedPrice`, nút “Nạp thêm”) và thông điệp “huỷ yêu cầu, thanh toán vẫn có thể hoàn tất nếu đang thao tác tại VNPay”.
- Chốt bảng gói đăng tin và gói nạp seed ở §2.5 (giá, thời hạn ưu đãi).
- Lấy credential sandbox, chuẩn bị IPN URL HTTPS public, xác nhận URL và tham số theo merchant account được cấp. Giao dịch callback thật chạy ở cổng D sau khi có endpoint.
- Khảo sát dữ liệu `employer_posts` trước migration; xác nhận danh sách ngoại lệ grandfather.

**Qua cổng A khi:** có kết quả khảo sát dữ liệu, contract FE/API, bảng gói seed, URL IPN/Return thống nhất; credential đã có hoặc blocker cấp credential được ghi rõ.

### B — Schema, wallet, ledger, gói đăng tin, kỳ đăng (2–3 ngày)

- Liquibase bảng/constraint/index/trigger append-only; seed `topup_packages` + `post_packages`; migration `paid_until` theo §3.2.
- `WalletService` transaction bắt buộc, khóa ví, không cho âm; `balance_after` lấy từ balance đã cập nhật.
- `PostPackagePricing` (giá đang áp dụng) + unit test ranh giới `promo_from`/`promo_to`, `original_price` null, giá 0đ.
- `post_package_usages` và unique ledger `SPEND` theo usage; test hai thread cùng debit, rollback khi ghi ledger lỗi, hai lần gia hạn cùng post tạo hai usage hợp lệ.
- Query kiểm `wallet.balance = SUM(ledger.amount)`; thêm query kiểm order SUCCESS ↔ đúng một TOPUP (và TOPUP_BONUS khi `bonus_amount > 0`), usage có `charged_price > 0` ↔ đúng một SPEND bằng `-charged_price`, usage `charged_price = 0` ↔ không có ledger.

**Qua cổng B khi:** app khởi động với DB trống và DB cũ, test tích hợp Postgres cho concurrency và constraint xanh.

### C — Publish theo gói và nạp tiền qua MOCK cách ly (2–3 ngày)

- Làm `PaymentOrderService` tạo/xem order: kiểm chủ Company đã `VERIFIED`, gói nạp active, snapshot gói và giới hạn 3 PENDING dưới khóa Company; làm `PaymentResultProcessor` dùng chung cho gateway trước khi nối VNPay. MOCK đi qua đúng processor này, không có đường cộng ví riêng.
- Tách `publishOrReopen()` theo §2.3; quote là tham khảo, giá được đọc lại trong transaction publish và so với `expectedPrice`.
- Chọn gói khi `postPackageCode` null: Dùng thử nếu còn lượt, hết lượt dùng gói mặc định. Gói có `max_uses_per_company` đếm dưới khóa Company.
- Dùng khóa Company/post/wallet theo §4; lấy thời gian từ `Clock` để test ranh giới `paid_until` và ưu đãi.
- MOCK chỉ được khởi tạo khi `app.payment.mock.enabled=true`; mặc định tắt nên deployment có user thật không có route MOCK. Không tách `application-local.yml` / `application-demo.yml` — chỉ dùng biến môi trường `PAYMENT_MOCK_ENABLED` (+ `PAYMENT_MOCK_PAGE_URL`, `PAYMENT_RESULT_URL` khi chạy FE local).
  - Bean MOCK (`MockPaymentGatewayClient`, `MockPaymentController`) gắn `@ConditionalOnProperty(name = "app.payment.mock.enabled", havingValue = "true")`. Cờ tắt → không có bean, route trả 404.
  - Hệ quả cho buổi bảo vệ: phương án dự phòng khi sandbox lỗi là **máy local hoặc một bản deploy demo riêng** (DB riêng) chạy với `PAYMENT_MOCK_ENABLED=true` — chuẩn bị và chạy thử trước, không bật MOCK trên server thật.
- Test POST/PUT/PATCH không bypass, sửa nội dung không thu phí, đóng/mở trong hạn không thu, hết hạn thu kỳ mới, double-click chỉ một usage, moderation hold không thu, Dùng thử lần 3 bị chặn, hai publish đồng thời không vượt 2 lượt Dùng thử, ưu đãi hết hạn giữa quote và publish → `POST_PACKAGE_PRICE_CHANGED`.

**Qua cổng C khi:** E2E local “2 tin Dùng thử → tin thứ 3 chọn gói 30 ngày, ví không đủ → nạp MOCK 100.000đ → publish trừ 50.000đ” có đúng balance, usage và ledger; không có đường tạo ACTIVE 0đ ngoài gói Dùng thử.

### D — VNPay URL, IPN và Return (2–3 ngày)

- Signer và parser theo tài liệu PAY; test vector checksum độc lập, encode đặc biệt, dữ liệu sai/thiếu/trùng, amount ×100 và giới hạn kiểu số.
- Nối VNPay vào `PaymentOrderService.create()` đã làm ở cổng C; URL chỉ tạo khi gateway sẵn sàng. `cancel()` đặt `cancel_requested_at`, không đánh dấu đã đối soát xong.
- IPN: verify chữ ký → kiểm merchant/order/gateway/amount/status → xử lý trong transaction order + wallet + ledger; trả JSON `RspCode` theo VNPay (`00`, `01`, `02`, `04`, `97`, `99`). Exception rollback nghiệp vụ và ghi log lỗi độc lập.
- Return chỉ redirect về FE theo order code sau khi verify và encode; FE gọi API order của chính Company để xem trạng thái, không tin nội dung query Return để hiện “đã cộng tiền”.
- Test IPN lặp, IPN đồng thời, IPN sai chữ ký/số tiền/merchant, thành công đến sau `cancel_requested_at` hoặc `EXPIRED`, callback cho order MOCK, gói nạp có tặng ghi đủ hai bút toán, lỗi DB giữa chừng.

**Qua cổng D khi:** một giao dịch sandbox thật dẫn đến đúng một TOPUP (và TOPUP_BONUS nếu có); Return đến trước IPN vẫn chỉ hiện “đang xác nhận”; IPN lặp không đổi balance.

### E — QueryDR và xử lý bất thường (1–2 ngày)

- Ký request và verify **response** QueryDR theo chuỗi trường riêng của API; kiểm `ResponseCode` trước khi diễn giải `TransactionStatus` (bảng 2.1a).
  - Request: `vnp_RequestId|vnp_Version|vnp_Command|vnp_TmnCode|vnp_TxnRef|vnp_TransactionDate|vnp_CreateDate|vnp_IpAddr|vnp_OrderInfo`; `vnp_TransactionDate` = `vnp_CreateDate` lúc tạo URL thanh toán (lưu ở order).
  - Response: `vnp_ResponseId|vnp_Command|vnp_ResponseCode|vnp_Message|vnp_TmnCode|vnp_TxnRef|vnp_Amount|vnp_BankCode|vnp_PayDate|vnp_TransactionNo|vnp_TransactionType|vnp_TransactionStatus|vnp_OrderInfo|vnp_PromotionCode|vnp_PromotionAmount`.
  - `vnp_RequestId` sinh mới cho **mỗi** lần gọi (≤ 32 ký tự, không trùng trong ngày); không tái dùng khi retry. Gặp `94` → lùi lịch (backoff), không tăng bộ đếm `91`.
- Job chạy mỗi 5 phút, order quá 10 phút và chưa query gần đây; gọi gateway ngoài transaction khóa. `91` sau expiry + grace 15 phút phải được xác nhận lại ở ít nhất hai lần query cách nhau; sau đó mới `EXPIRED`. Timeout/lỗi cấu hình/chữ ký sai không được thành `FAILED`/`EXPIRED`.
- Quá ngưỡng lỗi liên tiếp: giữ trạng thái, tạo cảnh báo admin và cho requery thủ công có rate limit. Nhiều instance dùng claim/lease.
- Test `00/00`, `00/01`, `00/02`, `00/04`, `00/07`, `91`, `94`, timeout, checksum sai, kết quả đến muộn, hai job đồng thời, RequestId không lặp giữa hai lần retry.

**Qua cổng E khi:** tắt IPN thử nghiệm mà QueryDR vẫn hoàn thành giao dịch thành công; gateway không truy cập được không làm order bị kết luận thất bại.

### F — Admin, thông báo và bàn giao FE (2–3 ngày)

- Trước hết làm admin read order/log/wallet/ledger, requery và adjust có lý do/audit; cấp quyền thật cho admin demo bằng quy trình RBAC hiện có, không tự gán trong migration.
- Sau khi luồng tiền xanh mới thêm CRUD gói nạp, gói đăng tin (giá gốc, giá ưu đãi, thời hạn ưu đãi, giới hạn lượt) và thống kê. Khi đổi default phải còn đúng một gói mặc định active cho `POST_PUBLISH`. Sửa gói không ảnh hưởng usage/order cũ (snapshot).
- Dashboard gắn nhãn **doanh thu sandbox mô phỏng**, không trình bày là tiền thật. Doanh thu = tổng `amount_vnd` order `SUCCESS`; hiển thị riêng tiền khuyến mãi đã phát (`TOPUP_BONUS`), tiền đã tiêu cho đăng tin (`SPEND`) theo gói, số lượt Dùng thử đã dùng, tổng số dư đang lưu hành. Đối soát hiển thị ba kiểm tra: balance↔ledger, SUCCESS↔TOPUP/TOPUP_BONUS, usage↔SPEND.
- Email sau commit, lỗi gửi không rollback thanh toán. Viết `docs/payment-api.md`, Postman và kịch bản FE; cập nhật `.env.example`/README, không commit secret.
- E2E với DB sạch và DB có dữ liệu cũ; test quyền 403/200, audit, email, các luồng hồi phục. Seed cho E2E thanh toán dùng `tools/seed_mock_employer.sql` (tài khoản giả `mock.employer@smartjob.local`). **Không** dùng `scripts/seed-employer-demo.sql` — script đó seed vào tài khoản của một người thật; nếu cần dữ liệu ví/đơn mẫu thì viết script seed riêng cho thanh toán, chạy trên DB cách ly.

**Qua cổng F khi:** demo trọn luồng HR + admin; số dư và cả ba query đối soát đúng; admin không có quyền bị 403; log không chứa secret.

### G — Phút gọi phỏng vấn online (2–3 ngày, làm sau cổng C; không phụ thuộc VNPay)

- Migration §3.1 (cột phút trên `wallets`, `post_packages.call_minutes_grant` + seed 30/60/120/240, `post_package_usages.call_minutes_granted`, 4 bảng mới, trigger append-only, 60 phút chuyển đổi cho Company có sẵn, billing cho buổi ONLINE đang mở); seed `call_minute_packages` (`CALL_60M`, `CALL_300M`).
- Cộng `PACKAGE_GRANT` trong `publishOrReopen()`/`renew()` khi tạo usage (nếu cổng G làm sau C thì bổ sung vào hai hàm này; test lại publish/renew).
- `CallMinuteService`: `purchase()`, `reserve()`, `adjustReservation()`, `release()`; `CallMinuteBillingService.settle()`; tách `PackagePricing` dùng chung với gói đăng tin.
- Nối vào module interview **không đổi contract API**: `EmployerInterviewServiceImpl.create/update/cancel/complete/noShow`, `InterviewServiceImpl.decline`, `ApplicationClosedListener` (SYSTEM cancel); `InterviewRoomListener` và `closeExpiredRooms` gọi `settle()` sau `syncCallStats`. Job quyết toán chạy cùng `InterviewScheduler` (mỗi 5 phút) cho billing `PENDING_SETTLEMENT`.
- `InterviewResponse` (NTD) thêm `reservedMinutes`, `billedMinutes`, `billingStatus`; `JoinInterviewResponse` thêm `reservedMinutes` để FE hiện “còn khoảng N phút”.
- Admin: xem số dư/ledger phút theo Company, danh sách billing (lọc `shortfall > 0`, `PENDING_SETTLEMENT` quá hạn), điều chỉnh phút có lý do + audit, quyết toán tay; CRUD gói phút mua thêm và trường `call_minutes_grant` trên gói đăng tin; thống kê phút tặng kèm gói / mua thêm / đã dùng / đang giữ (tỉ lệ dùng để chỉnh số phút tặng).
- Cập nhật [interview-design.md](interview-design.md) §7.6 và `interview-api.md` (mã lỗi `CALL_MINUTES_INSUFFICIENT`, trường mới).
- Test: tạo ONLINE đủ/thiếu phút; hai buổi tạo đồng thời không giữ vượt số dư; tăng/giảm thời lượng; ONLINE↔ONSITE; huỷ trước khi gọi nhả hết; gọi 45 phút trên buổi giữ 45 → trừ 45; gọi 30 giây → 0; gọi lố tới `joinClosesAt` khi hết phút khả dụng → `shortfall`, số dư không âm; sync lỗi → `PENDING_SETTLEMENT` rồi quyết toán ở lần job sau; `settle()` gọi 2 lần chỉ trừ 1 lần; dời lịch tạo phòng mới vẫn tính đủ thời lượng cả phòng cũ.

**Qua cổng G khi:** E2E local (VideoSDK thật hoặc `base-url` giả theo cách test interview hiện có) “đăng tin 30 ngày → +120 phút → tạo buổi ONLINE 45 phút → gọi → complete → quyết toán; thiếu phút → mua thêm 60 phút bằng ví → tạo được buổi tiếp theo” có đúng số dư phút, ledger phút, VND ledger; đối soát `call_minutes_balance = SUM(minute ledger balance deltas)` và `call_minutes_reserved = SUM(reserved_minutes của billing RESERVED/PENDING_SETTLEMENT)` không lệch.

### H — Tin nổi bật, gia hạn, quay lại việc dở, thống kê (2–3 ngày, làm sau cổng C)

- Migration §3.1 (cột `featured_until` + cột đánh dấu email, `post_featured_periods`, `post_daily_stats`, `payment_orders.return_context`, sửa `CHECK service_type`); seed `FEATURED_7D/14D`.
- `renew()` theo §2.2; `feature()` theo §2.7; `feature-quote`; `featured/search` public + cache; `featured`/`featuredUntil` trong `EmployerPostResponse`; `stats`.
- `returnContext` trên đơn nạp (validate + trả lại); trang kết quả FE dùng để hiện nút “Tiếp tục …”.
- Job email nhắc hạn (§2.7 Thông báo) + `EmailTemplateCode` mới.
- Test: mua nổi bật cho tin không mở / vượt `paid_until` / cộng nối khi đang nổi bật; hai lần bấm mua đồng thời chỉ trừ một lần; `featured/search` chỉ trả tin khớp bộ lọc, không trả tin hết hạn/bị ẩn, xoay vòng đổi theo giờ (`Clock`); contract `/posts/search` không đổi; gia hạn sớm nối tiếp đúng ngày, gia hạn tin quá hạn bắt đầu từ `now`; `returnContext` với id công ty khác bị từ chối; email nhắc gửi đúng một lần.

**Qua cổng H khi:** E2E ví dụ “Công ty ABC” ở [`payment-feature-flows.md`](payment-feature-flows.md) §5 chạy đúng mọi con số ví, phút, kỳ đăng, nổi bật; khối nổi bật hiển thị đúng ở tìm kiếm và trang chủ.

Ước lượng cho một người làm backend: **15–22 ngày công** cho A–H, chưa tính thời gian VNPay cấp credential, sửa FE và xử lý lỗi sandbox. Mốc A–E tạo được lõi thanh toán có thể kiểm chứng; G và H làm song song được sau C; CRUD gói, dashboard và email hoàn thiện sau khi lõi đã qua E2E.

## 6. Chính sách timeout, huỷ và hỗ trợ khách hàng

1. `vnp_ExpireDate` và `expires_at` cùng một mốc 15 phút theo `Asia/Ho_Chi_Minh` khi format cho VNPay; nội bộ lưu `Instant` UTC.
2. HR bấm huỷ: `cancel_requested_at=now`; API không trả lại `payment_url`. UI giải thích nếu đã thanh toán ở tab VNPay, tiền vẫn được cộng vào ví sau xác nhận. Đơn đã yêu cầu huỷ không chặn HR tạo đơn mới (§4).
3. Sau `expires_at + 15 phút`, chỉ kết luận `EXPIRED` khi QueryDR hợp lệ trả `91` ở ít nhất hai lần khác nhau. Nếu gateway lỗi, giữ `PENDING`/cờ cần hỗ trợ và cảnh báo.
4. IPN thành công đến muộn sau `EXPIRED` vẫn có thể chốt `SUCCESS` và cộng ví một lần. Lưu `completed_by`, thời điểm, trạng thái cũ và gateway transaction để admin tra cứu.
5. Nếu khách báo đã bị trừ tiền nhưng order chưa SUCCESS, admin dùng requery; không điều chỉnh ví thủ công trước khi kiểm gateway. Nếu cần bút toán thủ công, bắt buộc reason và audit tham chiếu order.
6. **Tin trả phí bị moderation chặn.** Thời gian tin ở `REJECTED`/`HIDDEN` vẫn tính vào kỳ đã trả (`paid_until` không dừng). GĐ1 không tự hoàn hay cộng ngày: nếu admin xem xét lại (REJECTED → APPROVED) hoặc khôi phục (restore) và thấy HR bị thiệt, admin bù bằng bút toán `ADJUST_PLUS` có reason tham chiếu post/usage. Lượt Dùng thử đã dùng cho tin bị từ chối **không** tự trả lại trong GĐ1. Ghi chính sách này vào trang trợ giúp HR và quy trình admin. GĐ2 mới tự động hoàn/cộng ngày.
7. **Ưu đãi hết hạn khi HR đang xác nhận.** Giá chỉ chốt lúc publish. Nếu `expectedPrice` khác giá đang áp dụng, trả `POST_PACKAGE_PRICE_CHANGED` kèm giá mới để HR xác nhận lại; không tự trừ theo giá mới.
8. **Phút gọi.** Phút đã mua không hoàn thành tiền. Gọi lố quá phần giữ khi không còn phút khả dụng → ghi `shortfall`, nhắc NTD mua thêm; GĐ1 không truy thu và không chặn giữa cuộc gọi. Buổi có `shortfall` chưa xử lý không chặn NTD, nhưng NTD chỉ tạo được buổi ONLINE mới khi đủ phút khả dụng. Khiếu nại về thời lượng: admin đối chiếu `interview_call_events`/sessions VideoSDK rồi bù bằng `ADJUST_PLUS` phút có lý do.

## 7. Checklist nghiệm thu cuối

- [ ] Mọi đường tạo/sửa/trạng thái tin đều tuân theo contract §2.3; không đăng tin có phí mà không có usage/ledger; request/response cũ của POST/PUT/PATCH vẫn chạy với FE hiện tại.
- [ ] Mỗi dòng bảng 2.1a có unit test; `07`/`04` không bao giờ thành `FAILED`; đơn huỷ có `vnp_TransactionNo=0` không làm IPN lỗi.
- [ ] Giá đang áp dụng đúng ở mọi ranh giới ưu đãi; `expectedPrice` lệch → 409, không trừ tiền.
- [ ] Gói Dùng thử tối đa 2 lần/công ty kể cả khi publish đồng thời; gia hạn cùng post tạo usage mới, không vướng unique key.
- [ ] Hai request publish hoặc debit đồng thời không trừ hai lần/âm ví; hai request tạo order không vượt 3 PENDING.
- [ ] IPN/QueryDR verify độc lập, đúng merchant/order/gateway/amount; Return không đổi trạng thái.
- [ ] `QueryDR 00/01`, `91` sớm, timeout và chữ ký lỗi không bị ghi `FAILED`.
- [ ] IPN lặp hoặc đến muộn chỉ có một TOPUP (và tối đa một TOPUP_BONUS); gateway transaction number không gắn hai order.
- [ ] Doanh thu chỉ tính tiền VNPay thực nhận; tiền tặng hiển thị riêng.
- [ ] MOCK không hoạt động ở môi trường có dữ liệu/người dùng thật.
- [ ] Migration dữ liệu cũ có báo cáo và ngoại lệ grandfather đã duyệt; sau migration không có tin không phải DRAFT nào có `expire_date > paid_until`; app khởi động sạch ở hai loại DB.
- [ ] Ba phép đối soát ở §5F không phát hiện lệch sau toàn bộ E2E.
- [ ] Tin nổi bật chỉ cho tin đang mở, không vượt `paid_until`; khối nổi bật tôn trọng bộ lọc và xoay vòng; `/posts/search` giữ nguyên contract; gia hạn sớm không mất ngày.
- [ ] Ví dụ “Công ty ABC” (`payment-feature-flows.md` §5) tái hiện đúng toàn bộ số liệu.
- [ ] Phút gọi: tạo buổi ONLINE luôn giữ đủ phút hoặc bị từ chối; ứng viên không bao giờ bị chặn `join` vì phút; mỗi buổi quyết toán đúng một lần theo `call_duration_seconds`; số dư phút không âm; hai phép đối soát phút ở cổng G không lệch.
- [ ] FE, admin permission, audit, email sau commit, log đã che dữ liệu và tài liệu API hoàn tất.
