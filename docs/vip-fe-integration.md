# Gói VIP — Tài liệu tích hợp FE (2026-10-28)

Thiết kế nghiệp vụ: [`vip-subscription-design.md`](vip-subscription-design.md). File này thay `payment-fe-integration.md`
(mô hình ví cũ — **không dùng nữa**). Mọi API dưới `/api/v1`, trả `ApiResponse { data, message, statusCode, success }`.
Tiền là số nguyên VND. Thời gian là ISO-8601 UTC — hiển thị theo giờ Việt Nam.

---

## 1. Tóm tắt cho FE

| Màn hình | API |
|---|---|
| Thẻ "Gói của bạn" (header / dashboard NTD) | `GET /employer/subscription` |
| Trang "Gói dịch vụ" | `GET /employer/subscription/plans` → chọn số tháng → `GET /employer/subscription/quote` → `POST /employer/subscription/orders` |
| Trang kết quả thanh toán (`PAYMENT_RESULT_URL?code=…`, server: `https://employer.phhjob.click/payment/result`) | poll `GET /employer/payments/orders/{code}` |
| Lịch sử mua gói / đơn | `GET /employer/subscription/history`, `POST /employer/payments/orders/search` |
| Đăng / mở lại tin | **không đổi**: `POST /employer/posts`, `PUT /employer/posts/{id}`, `PATCH /employer/posts/{id}/status` |
| Nút "Đẩy nổi bật" | `POST /employer/posts/{id}/feature` (không body) |
| Hiệu quả tin | `GET /employer/posts/{id}/stats` |
| Đặt lịch phỏng vấn ONLINE | **không đổi** — có thể nhận lỗi hết phút |
| Trang chủ / tìm việc | `POST /posts/search` (đã sắp theo gói), `POST /posts/featured/search` |

**Một lỗi duy nhất cần xử lý cho mọi hạn mức:** `400` với `data.feature` → hiện hộp "Nâng cấp gói" (§4).

Đã bỏ: `/employer/wallet*`, `/employer/payments/topup-*`, `POST /employer/payments/orders`, `/employer/post-packages`,
`/employer/posts/{id}/publish-quote`, `/feature-quote`, `/renew`, `/employer/call-minutes/*`, và các field
`postPackageCode` / `expectedPrice` trong request tin.

---

## 2. API NTD (`hasRole('EMPLOYER')`)

### 2.1 `GET /employer/subscription` — gói hiện tại

```json
{
  "companyId": 1, "companyName": "FlexTech Vietnam",
  "subscriptionId": 12, "planCode": "VIP", "planName": "VIP", "free": false,
  "badgeLabel": "Nhà tuyển dụng VIP", "listingPriority": 1,
  "postVisibleDays": 30, "featuredDays": 7,
  "startsAt": "2026-11-05T03:00:00Z", "endsAt": "2026-12-05T03:00:00Z",
  "cycleStart": "2026-11-05T03:00:00Z", "cycleEnd": "2026-12-05T03:00:00Z",
  "posts":            { "limit": 20,  "used": 4,  "remaining": 16,  "reserved": null },
  "featured":         { "limit": 3,   "used": 1,  "remaining": 2,   "reserved": null },
  "interviewMinutes": { "limit": 300, "used": 45, "remaining": 165, "reserved": 90 }
}
```

- `limit: null` = **không giới hạn** (Siêu VIP) → hiện "Không giới hạn", không vẽ thanh tiến độ.
- `free: true` → gói Miễn phí: không có `subscriptionId`, `startsAt`, `endsAt`, `badgeLabel`; chu kỳ là tháng dương lịch.
- `cycleEnd` = lúc hạn mức được cấp lại ("Làm mới lúc …").
- Phút: `remaining = limit − used − reserved`; `reserved` = phút đang giữ cho các buổi ONLINE chưa diễn ra.

### 2.2 `GET /employer/subscription/plans` — bảng gói

```json
[
  { "id": 1, "code": "FREE", "name": "Miễn phí", "monthlyPrice": 0, "postQuota": 3, "featuredQuota": 0, "featuredDays": 7,
    "interviewMinutes": 30, "postVisibleDays": 15, "listingPriority": 0, "free": true, "current": false, "prices": [] },
  { "id": 2, "code": "VIP", "name": "VIP", "monthlyPrice": 299000, "postQuota": 20, "featuredQuota": 3, "featuredDays": 7,
    "interviewMinutes": 300, "postVisibleDays": 30, "listingPriority": 1, "badgeLabel": "Nhà tuyển dụng VIP",
    "free": false, "current": true, "purchaseType": "RENEW",
    "prices": [
      { "months": 1,  "discountPercent": 0,  "listAmount": 299000,  "discountAmount": 0,      "amount": 299000 },
      { "months": 3,  "discountPercent": 5,  "listAmount": 897000,  "discountAmount": 44850,  "amount": 852150 },
      { "months": 6,  "discountPercent": 10, "listAmount": 1794000, "discountAmount": 179400, "amount": 1614600 },
      { "months": 12, "discountPercent": 20, "listAmount": 3588000, "discountAmount": 717600, "amount": 2870400 } ] },
  { "id": 3, "code": "SUPER_VIP", "name": "Siêu VIP", "monthlyPrice": 699000, "postQuota": null, "featuredQuota": null,
    "interviewMinutes": null, "postVisibleDays": 60, "listingPriority": 2, "badgeLabel": "Nhà tuyển dụng Siêu VIP",
    "free": false, "current": false, "purchaseType": "UPGRADE", "prices": [ "…" ] }
]
```

| `purchaseType` | Nút | Ý nghĩa |
|---|---|---|
| `NEW` | "Mua" | Đang ở Miễn phí |
| `RENEW` | "Gia hạn" | Cùng gói đang dùng — thời gian mới **nối tiếp** ngày hết hạn hiện tại |
| `UPGRADE` | "Nâng cấp" | Gói cao hơn — chạy **ngay**, trừ giá trị còn lại của gói cũ |
| *(không có)* | ẩn nút / "Không hạ gói giữa kỳ" | Gói Miễn phí, hoặc gói thấp hơn gói đang dùng |

`prices[].amount` **chưa trừ bù trừ nâng cấp** — số chính xác lấy ở quote.

### 2.3 `GET /employer/subscription/quote?planCode=SUPER_VIP&months=1`

```json
{
  "planId": 3, "planCode": "SUPER_VIP", "planName": "Siêu VIP", "months": 1, "purchaseType": "UPGRADE",
  "monthlyPrice": 699000, "listAmount": 699000, "discountPercent": 0, "discountAmount": 0,
  "creditAmount": 199000, "amount": 500000,
  "startsAt": "2026-11-15T03:00:00Z", "endsAt": "2026-12-15T03:00:00Z",
  "currentPlanCode": "VIP", "currentSubscriptionId": 12, "currentEndsAt": "2026-12-05T03:00:00Z"
}
```

Hộp xác nhận: Giá niêm yết − Giảm giá − "Giá trị còn lại của gói VIP" = **Phải trả** `amount`; hiệu lực `startsAt → endsAt`.
Lỗi: `SUBSCRIPTION_DOWNGRADE_NOT_ALLOWED` (data `{currentPlanCode, currentEndsAt}`), `SUBSCRIPTION_PLAN_NOT_PURCHASABLE`
(FREE), `SUBSCRIPTION_PLAN_INACTIVE`, `SUBSCRIPTION_PERIOD_NOT_FOUND` (số tháng không bán).

### 2.4 `POST /employer/subscription/orders` — tạo đơn

```json
{ "planCode": "SUPER_VIP", "months": 1, "expectedAmount": 500000,
  "gateway": "VNPAY", "bankCode": "VNBANK",
  "returnContext": { "action": "PUBLISH_POST", "postId": 42 } }
```

| Field | Bắt buộc | Ghi chú |
|---|---|---|
| `planCode`, `months` | ✔ | |
| `expectedAmount` | ✔ | = `amount` của quote. Server tính lại; khác → `400 PAYMENT_PRICE_CHANGED`, `data` = **quote mới** → hiện lại hộp xác nhận với số mới |
| `gateway` | | `VNPAY` (mặc định) / `MOCK` (chỉ môi trường dev bật mock) |
| `bankCode` | | `VNBANK` / `VNPAYQR` / `INTCARD`; bỏ trống để chọn ở VNPay |
| `returnContext` | | Việc đang làm dở khi bị hết lượt (§4). `action`: `PUBLISH_POST` + `postId`, `FEATURE_POST` + `postId`, `SCHEDULE_INTERVIEW` + `applicationId`. Server kiểm id thuộc công ty, lưu và trả lại — **không tự thực hiện** |

Response: `PaymentOrderResponse` (§2.5) có `paymentUrl` → `window.location.href = paymentUrl`.
Lỗi khác: `PAYMENT_COMPANY_NOT_VERIFIED`, `PAYMENT_TOO_MANY_PENDING_ORDERS` (≥ 3 đơn chờ), `PAYMENT_TOO_MANY_ORDERS`
(≥ 10 đơn/giờ), `PAYMENT_GATEWAY_UNAVAILABLE`, `PAYMENT_RETURN_CONTEXT_INVALID`.

### 2.5 Đơn thanh toán

`GET /employer/payments/orders/{code}`, `POST /employer/payments/orders/search` (`{status?, gateway?, code?, from?, to?, page, size}`),
`POST /employer/payments/orders/{code}/cancel`.

```json
{
  "id": 9, "code": "SH261115100000ABCD",
  "planCode": "SUPER_VIP", "planName": "Siêu VIP", "months": 1, "purchaseType": "UPGRADE",
  "listAmount": 699000, "discountAmount": 0, "creditAmount": 199000, "amount": 500000,
  "subscriptionId": 13, "gateway": "VNPAY", "status": "SUCCESS",
  "paymentUrl": "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?…",
  "expiresAt": "…", "paidAt": "…", "bankCode": "NCB", "cardType": "ATM", "responseCode": "00",
  "returnContext": { "action": "PUBLISH_POST", "postId": 42 }, "createdAt": "…"
}
```

- `paymentUrl` chỉ có khi đơn `PENDING`, chưa yêu cầu huỷ, chưa hết hạn (15 phút) → nút "Thanh toán tiếp".
- Huỷ chỉ **ghi nhận yêu cầu**: đơn vẫn `PENDING` (ẩn `paymentUrl`); nếu khách đã trả ở VNPay thì gói vẫn được kích hoạt.
- Đơn cũ của mô hình ví (trước 28/10) không có `planCode` → hiện "Đơn nạp ví (cũ)".

### 2.6 `GET /employer/subscription/history`

```json
[ { "id": 13, "planCode": "SUPER_VIP", "planName": "Siêu VIP", "months": 1, "startsAt": "…", "endsAt": "…",
    "status": "ACTIVE", "amountPaid": 699000, "creditApplied": 199000, "lastPaymentOrderId": 9, "granted": false,
    "postQuota": null, "featuredQuota": null, "interviewMinutes": null, "postVisibleDays": 60, "listingPriority": 2 },
  { "id": 12, "planCode": "VIP", "status": "REPLACED", "replacedById": 13, "…": "…" } ]
```

`status`: `ACTIVE` (đang chạy) · `EXPIRED` (hết hạn) · `REPLACED` (đã nâng cấp lên gói khác). `granted: true` = admin tặng.
`amountPaid` là **giá trị gói** (sau giảm giá, trước bù trừ); tiền thực trả nằm ở đơn.

### 2.7 `POST /employer/posts/{id}/feature` — đẩy nổi bật

Không body. Tốn 1 lượt nổi bật; tin nổi bật `featuredDays` ngày (7), **nối tiếp** nếu đang nổi bật.

```json
{ "postId": 42, "planCode": "VIP", "startsAt": "…", "endsAt": "…", "paidUntil": "…", "featuredUntil": "…",
  "featuredLimit": 3, "featuredUsed": 2, "resetAt": "…" }
```

Lỗi: `FEATURED_POST_NOT_OPEN` (tin không ACTIVE / hết hạn hiển thị / bị ẩn),
`FEATURED_EXCEEDS_PUBLICATION` (data `{remainingPublicationDays, featuredDays}` — tin còn ít ngày hiển thị hơn 7),
`SUBSCRIPTION_QUOTA_EXCEEDED` (§4).

### 2.8 Tin đăng — contract không đổi, chỉ thêm field

`EmployerPostResponse` có thêm:

| Field | Ý nghĩa |
|---|---|
| `paidUntil` | Hết **thời hạn hiển thị** của lần đăng hiện tại (gói lúc đăng: 15 / 30 / 60 ngày) |
| `planCode` | Gói của công ty khi đăng: `FREE` / `VIP` / `SUPER_VIP` → hiện nhãn "VIP" / "Siêu VIP" trên thẻ tin |
| `listingPriority` | 0 / 1 / 2 — tìm kiếm đã sắp xếp sẵn theo trường này, FE không cần sắp |
| `featured`, `featuredUntil` | Như trước |

Khi chuyển tin sang `ACTIVE` (POST / PUT / PATCH):

| Tình huống | Kết quả |
|---|---|
| `paidUntil` còn ở tương lai (đóng rồi mở lại) | Mở lại, **không tốn lượt** |
| Tin nháp / `paidUntil` đã qua | Tốn **1 lượt đăng tin**; `paidUntil = now + postVisibleDays` |
| Hết lượt | `400 SUBSCRIPTION_QUOTA_EXCEEDED`, `feature = POST_PUBLISH` — tin **không** đổi trạng thái (POST tạo tin kèm `status: ACTIVE` thì tin cũng không được tạo) |

Gợi ý nút: `paidUntil > now` → "Mở lại"; ngược lại → "Đăng tin (dùng 1 lượt · còn N)" với N = `posts.remaining`.
Hạn nhận hồ sơ (`expireDate`) không được sau `paidUntil` → `EMPLOYER_POST_EXPIRE_DATE_EXCEEDS_PAID_PERIOD`.

### 2.9 Phỏng vấn online

API đặt / sửa / dời lịch không đổi. Buổi ONLINE giữ `durationMinutes` phút trong hạn mức chu kỳ ngay khi tạo; quyết toán theo
thời lượng gọi thật sau khi phòng đóng (dưới 60 giây không tính). Thiếu phút → `SUBSCRIPTION_QUOTA_EXCEEDED`,
`feature = INTERVIEW_MINUTES` → gợi ý "Nâng cấp gói" hoặc "Chuyển sang phỏng vấn trực tiếp".

---

## 3. Luồng mua gói

```mermaid
sequenceDiagram
    participant FE
    participant BE
    participant VNPay
    FE->>BE: GET /subscription/plans
    FE->>BE: GET /subscription/quote?planCode&months
    FE->>BE: POST /subscription/orders {expectedAmount = quote.amount}
    BE-->>FE: paymentUrl
    FE->>VNPay: redirect paymentUrl
    VNPay->>BE: IPN (server-to-server) → kích hoạt gói
    VNPay->>BE: Return URL
    BE-->>FE: 302 PAYMENT_RESULT_URL?code=SH…
    loop mỗi 2 giây, tối đa ~30 giây
      FE->>BE: GET /payments/orders/{code}
    end
    FE->>BE: GET /subscription (làm mới thẻ gói)
```

Trang kết quả (`?code=` — có thể thêm `&invalid=1` khi chữ ký Return sai: vẫn tin trạng thái từ server):

| `status` | Hiển thị |
|---|---|
| `PENDING` | "Đang xác nhận với VNPay…" — tiếp tục poll; hết 30 giây thì "Kết quả sẽ cập nhật trong vài phút" + link lịch sử đơn |
| `SUCCESS` + `subscriptionId` | "Đã kích hoạt {planName} {months} tháng" + nút **"Tiếp tục …"** nếu có `returnContext` |
| `SUCCESS` không có `subscriptionId` | Hiếm: đã trả tiền nhưng cần admin xử lý → "Liên hệ hỗ trợ, mã {code}" |
| `FAILED` | `responseCode = 24` → "Bạn đã huỷ giao dịch"; còn lại "Thanh toán không thành công" |
| `EXPIRED` | "Đơn đã hết hạn" |
| `REVIEW_REQUIRED` | "Giao dịch cần kiểm tra, liên hệ hỗ trợ với mã {code}" |

"Tiếp tục": `PUBLISH_POST` → gọi lại `PATCH /employer/posts/{postId}/status {status: ACTIVE}`;
`FEATURE_POST` → `POST /employer/posts/{postId}/feature`; `SCHEDULE_INTERVIEW` → mở lại form đặt lịch cho `applicationId`.

Sandbox: thẻ NCB `9704198526191432198`, `NGUYEN VAN A`, `07/15`, OTP `123456`.

---

## 4. Xử lý hết hạn mức (dùng chung)

```json
{
  "statusCode": 400, "success": false,
  "message": "Đã dùng hết hạn mức POST_PUBLISH của gói trong chu kỳ này. Nâng cấp gói hoặc chờ chu kỳ mới",
  "data": { "feature": "POST_PUBLISH", "planCode": "FREE", "limit": 3, "used": 3,
            "resetAt": "2026-11-30T17:00:00Z", "upgradeSuggested": true }
}
```

| `feature` | Tên hiển thị |
|---|---|
| `POST_PUBLISH` | tin đăng mới |
| `FEATURED` | lượt đẩy nổi bật |
| `INTERVIEW_MINUTES` | phút phỏng vấn online (`used` đã gồm phút đang giữ) |

Hộp thoại: "Gói {planCode} đã dùng {used}/{limit} {tên} trong chu kỳ này. Làm mới lúc {resetAt}."
`upgradeSuggested: true` → nút **"Nâng cấp gói"** mở trang gói và nhớ `returnContext` để gửi kèm `POST /subscription/orders`.
`false` (đang ở gói cao nhất) → chỉ nút "Đóng".

Bắt lỗi theo `data.feature` thay vì so `message` (message đổi theo ngôn ngữ `Accept-Language`).

---

## 5. Hiển thị nhãn & ưu tiên

- Thẻ tin (danh sách / chi tiết / nổi bật): `planCode = VIP` → nhãn "VIP"; `SUPER_VIP` → "Siêu VIP"; `FREE` → không nhãn.
- Header công ty / dashboard NTD: `badgeLabel` của `GET /employer/subscription`.
- `POST /posts/search` đã trả theo thứ tự `listingPriority` giảm dần rồi tin mới nhất — giữ nguyên thứ tự server.
- Hết hạn gói → tin đang hiển thị **vẫn chạy** đến `paidUntil` với nhãn cũ; tin đăng mới theo gói Miễn phí.

---

## 6. Email (BE tự gửi, FE chỉ cần có trang đích)

Trang tuyển dụng (`employer.phhjob.click`) cần thêm 2 route: `/payment/result` (trang kết quả §3) và `/subscription` (trang gói dịch vụ). `/posts/:id` đã có.

| Email | Khi | Link |
|---|---|---|
| Kích hoạt gói | Đơn SUCCESS | `PAYMENT_SUBSCRIPTION_URL` (server: `https://employer.phhjob.click/subscription`) |
| Gói sắp hết hạn | Trước 3 ngày | như trên |
| Gói đã hết hạn | Khi hết hạn | như trên |
| Tin sắp hết thời hạn hiển thị | Trước 3 ngày | `PAYMENT_POST_URL` (server: `https://employer.phhjob.click/posts/{id}`) |
| Hết nổi bật | Khi hết | `PAYMENT_POST_URL` |
| Phỏng vấn vượt hạn mức phút | Sau quyết toán | trang gói |

---

## 7. API admin (`/api/v1/admin`, quyền `payment_admin_*`)

| Method | Path | Quyền |
|---|---|---|
| GET | `/subscriptions/plans` | read |
| POST / PUT | `/subscriptions/plans`, `/subscriptions/plans/{id}` — body như `SubscriptionPlanRequest` (hạn mức để trống = không giới hạn; mã gói không đổi được) | catalog_manage |
| GET | `/subscriptions/periods` | read |
| POST / PUT | `/subscriptions/periods`, `/subscriptions/periods/{id}` — `{months, discountPercent, active}` | catalog_manage |
| POST | `/subscriptions/search` — `{companyId?, planCode?, status?, expiringWithinDays?, page, size}` | read |
| GET | `/subscriptions/companies/{companyId}` — gói hiện tại + hạn mức + lịch sử | read |
| POST | `/subscriptions/grant` — `{companyId, planCode, months, reason ≥ 10 ký tự}`; tặng / gia hạn / nâng, 0đ, có audit | wallet_adjust |
| POST / GET | `/payments/orders/search`, `/payments/orders/{code}` (kèm log VNPay) | read |
| POST | `/payments/orders/{code}/requery` | wallet_adjust |
| POST | `/payments/call-billings/search`, `/payments/call-billings/{interviewId}/settle` | read / wallet_adjust |
| GET | `/payments/stats?from&to` — doanh thu theo ngày / gói / loại mua, số công ty theo gói, lượt dùng hạn mức | read |
| GET | `/payments/reconciliation` — đơn SUCCESS chưa có gói, lượt dùng thiếu, gói quá hạn chưa xử lý; `clean: true` khi sạch | read |

Mutation admin cần header lý do như các API admin khác (`X-Admin-Reason`) và `APP_ADMIN_SUPER_ROLE_ID` đã cấu hình.

---

## 8. Test nhanh ở local

`tools/payment-test-ui` (xem README trong thư mục): trang HTML gọi thẳng BE local, đủ các luồng trên với VNPay sandbox
hoặc MOCK (`PAYMENT_MOCK_ENABLED=true`). Ở local VNPay không gọi được IPN → bật `VNPAY_CONFIRM_FROM_RETURN=true`.
