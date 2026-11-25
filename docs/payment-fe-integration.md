# Thanh toán & gói VIP — Tài liệu tích hợp (cập nhật 2026-10-31)

Tài liệu duy nhất để FE (trang tuyển dụng, trang ứng viên, trang admin) tích hợp phần thanh toán. Nghiệp vụ chi tiết:
[`vip-subscription-design.md`](vip-subscription-design.md). Các file `payment-api.md`, `payment-feature-flows.md`,
`payment-design.md`, `payment-implementation-plan*.md` là của mô hình ví cũ — **không dùng nữa**.

| | |
|---|---|
| API | `https://api.phhjob.click/api/v1` (Swagger: `https://api.phhjob.click/swagger-ui.html`) |
| Trang tuyển dụng | `https://employer.phhjob.click` — cần thêm 2 trang: **`/subscription`**, **`/payment/result`** |
| Cổng thanh toán | VNPay **sandbox** (doanh thu mô phỏng, không trừ tiền thật) |
| Bruno | `Employer - Subscription`, `Employer - Payments`, `Webhooks - VNPay`, `BackendAdmin/Admin - Subscriptions`, `BackendAdmin/Admin - Payments` |

Quy ước chung:

- Mọi response bọc `{ success, statusCode, message, data }`; lỗi có thể kèm `data` (xem §6). Trường `null` có thể bị bỏ.
- Tiền là số nguyên **VND**. Thời gian là ISO-8601 **UTC** → hiển thị theo giờ Việt Nam.
- Trang phân trang trả `PageResponse { items, page, size, totalItems, totalPages, first, last }`.
- API NTD cần token của tài khoản **EMPLOYER** đã có hồ sơ công ty (`PAYMENT_COMPANY_REQUIRED`). Mua gói và đẩy nổi bật cần công ty **đã xác minh** (`PAYMENT_COMPANY_NOT_VERIFIED`).
- `message` đã dịch theo `Accept-Language`; FE **bắt lỗi theo `data` / mã lỗi**, không so chuỗi message.

---

## 1. Nghiệp vụ trong 1 phút

Mỗi công ty luôn có **đúng 1 gói hiệu lực**. Không mua gì hoặc gói hết hạn → **Miễn phí**.

| | Miễn phí `FREE` | VIP `VIP` | Siêu VIP `SUPER_VIP` |
|---|---|---|---|
| Giá / tháng | 0đ | 299.000đ | 699.000đ |
| Tin đăng mới / chu kỳ | 3 | 20 | không giới hạn |
| Mỗi tin hiển thị | 15 ngày | 30 ngày | 60 ngày |
| Lượt đẩy nổi bật / chu kỳ (7 ngày / lượt) | 0 | 3 | không giới hạn |
| Phút phỏng vấn online / chu kỳ | 30 | 300 | không giới hạn |
| Nhãn | — | "Nhà tuyển dụng VIP" | "Nhà tuyển dụng Siêu VIP" |
| Ưu tiên tìm kiếm (`listingPriority`) | 0 | 1 | 2 |

Số liệu trên là dữ liệu seed — admin sửa được, **FE luôn đọc từ API**, không hard-code.

- **Mua nhiều tháng giảm giá**: 1 tháng 0% · 3 tháng 5% · 6 tháng 10% · 12 tháng 20%.
- **Chu kỳ**: gói trả phí tính từ ngày mua (05/11 → 05/12 → 05/01…); Miễn phí theo tháng dương lịch. Hết chu kỳ hạn mức được cấp lại.
- **Gia hạn** cùng gói: thời gian mới nối tiếp ngày hết hạn hiện tại.
- **Nâng cấp** lên gói cao hơn: chạy **ngay**, trừ giá trị còn lại của gói cũ (`creditAmount`), gói cũ chuyển `REPLACED`. Tin đang hiển thị được đẩy ưu tiên theo gói mới ngay.
- **Không hạ gói giữa kỳ** — chờ hết hạn rồi mua gói thấp hơn.
- **Hết hạn** → về Miễn phí; tin đang hiển thị **vẫn chạy** tới hết thời hạn của từng tin.
- Không tự động gia hạn (VNPay sandbox không có thanh toán định kỳ) — BE gửi email + thông báo trước 3 ngày và khi hết hạn.

---

## 2. Màn hình ↔ API

| Màn hình (trang tuyển dụng) | API |
|---|---|
| Thẻ "Gói của bạn" (header / dashboard) | `GET /employer/subscription` |
| **`/subscription`** — bảng gói, mua / gia hạn / nâng cấp | `GET /employer/subscription/plans` → `GET /employer/subscription/quote` → `POST /employer/subscription/orders` → chuyển tới `paymentUrl` |
| **`/payment/result?code=…`** — kết quả thanh toán | gọi lặp `GET /employer/payments/orders/{code}` |
| Lịch sử mua gói / đơn | `GET /employer/subscription/history`, `POST /employer/payments/orders/search` |
| Đăng / mở lại tin (`/create-post`, `/posts/:id`) | **không đổi**: `POST /employer/posts`, `PUT /employer/posts/{id}`, `PATCH /employer/posts/{id}/status` — thêm xử lý hết lượt (§6) |
| Nút "Đẩy nổi bật" (`/posts/:id`) | `POST /employer/posts/{id}/feature` |
| "Hiệu quả tin" (`/posts/:id`) | `GET /employer/posts/{id}/stats` |
| Đặt / sửa lịch phỏng vấn online (`/applications/:id`, `/interviews/:id`) | **không đổi** — thêm xử lý hết phút (§6) |
| Chuông thông báo | SSE `/notifications/stream` (xem [`notification-fe-integration.md`](notification-fe-integration.md)) — có 6 loại của gói VIP (§8) |

| Màn hình (trang ứng viên) | API |
|---|---|
| Tìm việc, trang chủ | `POST /posts/search` (mặc định đã xếp tin gói cao lên trước), `POST /posts/featured/search` |
| Thẻ tin | hiện nhãn theo `planCode`, "Nổi bật" theo `featured` (§7) |

---

## 3. API nhà tuyển dụng — gói

### 3.1 `GET /employer/subscription` — gói hiện tại & hạn mức

```json
{
  "companyId": 1, "companyName": "FlexTech Vietnam",
  "subscriptionId": 12, "planCode": "VIP", "planName": "VIP", "free": false,
  "badgeLabel": "Nhà tuyển dụng VIP", "listingPriority": 1, "postVisibleDays": 30, "featuredDays": 7,
  "startsAt": "2026-11-05T03:00:00Z", "endsAt": "2026-12-05T03:00:00Z",
  "cycleStart": "2026-11-05T03:00:00Z", "cycleEnd": "2026-12-05T03:00:00Z",
  "posts":            { "limit": 20,  "used": 4,  "remaining": 16,  "reserved": null },
  "featured":         { "limit": 3,   "used": 1,  "remaining": 2,   "reserved": null },
  "interviewMinutes": { "limit": 300, "used": 45, "remaining": 165, "reserved": 90 }
}
```

| Trường | Ý nghĩa / cách hiển thị |
|---|---|
| `free = true` | Gói Miễn phí: không có `subscriptionId`, `startsAt`, `endsAt`, `badgeLabel` |
| `endsAt` | "Hết hạn {endsAt}" — gần hết hạn (≤ 3 ngày) nên hiện nút "Gia hạn" |
| `cycleEnd` | "Hạn mức làm mới lúc {cycleEnd}" |
| `limit = null` | **Không giới hạn** → hiện "Không giới hạn", không vẽ thanh tiến độ; `remaining` cũng `null` |
| `reserved` (chỉ ở phút) | Phút đang giữ cho các buổi online chưa diễn ra. `remaining = limit − used − reserved` |

### 3.2 `GET /employer/subscription/plans` — bảng gói

```json
[
  { "id": 1, "code": "FREE", "name": "Miễn phí", "monthlyPrice": 0, "postQuota": 3, "featuredQuota": 0, "featuredDays": 7,
    "interviewMinutes": 30, "postVisibleDays": 15, "listingPriority": 0, "free": true, "sortOrder": 0, "current": false, "prices": [] },
  { "id": 2, "code": "VIP", "name": "VIP", "description": "…", "monthlyPrice": 299000, "postQuota": 20, "featuredQuota": 3,
    "featuredDays": 7, "interviewMinutes": 300, "postVisibleDays": 30, "listingPriority": 1, "badgeLabel": "Nhà tuyển dụng VIP",
    "free": false, "sortOrder": 1, "current": true, "purchaseType": "RENEW",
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

| `purchaseType` | Nút | Ghi chú |
|---|---|---|
| `NEW` | "Mua" | Công ty đang ở Miễn phí |
| `RENEW` | "Gia hạn" | Gói đang dùng — thời gian mới nối tiếp ngày hết hạn |
| `UPGRADE` | "Nâng cấp" | Gói cao hơn — chạy ngay, trừ giá trị còn lại của gói cũ |
| *(không có)* | ẩn nút / "Không hạ gói giữa kỳ" | Gói Miễn phí, hoặc gói thấp hơn gói đang dùng |

`current = true` → gắn "Đang dùng". `prices[].amount` **chưa trừ bù trừ nâng cấp** — số chính xác lấy ở quote (§3.3).

### 3.3 `GET /employer/subscription/quote?planCode=SUPER_VIP&months=1` — báo giá

```json
{
  "planId": 3, "planCode": "SUPER_VIP", "planName": "Siêu VIP", "months": 1, "purchaseType": "UPGRADE",
  "monthlyPrice": 699000, "listAmount": 699000, "discountPercent": 0, "discountAmount": 0,
  "creditAmount": 199000, "amount": 500000,
  "startsAt": "2026-11-15T03:00:00Z", "endsAt": "2026-12-15T03:00:00Z",
  "currentPlanCode": "VIP", "currentSubscriptionId": 12, "currentEndsAt": "2026-12-05T03:00:00Z"
}
```

Hộp xác nhận trước khi thanh toán:

```
Siêu VIP · 1 tháng                         (Nâng cấp — chạy ngay)
Giá niêm yết                                      699.000đ   listAmount
Giảm 0%                                                −0đ   discountAmount  (ẩn khi 0)
Giá trị còn lại của gói VIP                      −199.000đ   creditAmount    (chỉ khi UPGRADE)
Phải trả                                          500.000đ   amount
Hiệu lực 15/11/2026 → 15/12/2026                             startsAt → endsAt
```

- `creditAmount = giá trị đã trả của gói hiện tại × thời gian còn lại / tổng thời gian`, làm tròn xuống 1.000đ.
- `amount = listAmount − discountAmount − creditAmount`, **tối thiểu 10.000đ** (mức tối thiểu của VNPay).
- `RENEW`: `startsAt` = ngày hết hạn hiện tại.
- Lỗi: `SUBSCRIPTION_DOWNGRADE_NOT_ALLOWED` (data `{currentPlanCode, currentEndsAt}`), `SUBSCRIPTION_PLAN_NOT_PURCHASABLE` (FREE), `SUBSCRIPTION_PLAN_INACTIVE`, `SUBSCRIPTION_PERIOD_NOT_FOUND` (số tháng không bán), 404 `SUBSCRIPTION_PLAN_NOT_FOUND`.

### 3.4 `POST /employer/subscription/orders` — tạo đơn

```json
{
  "planCode": "SUPER_VIP",
  "months": 1,
  "expectedAmount": 500000,
  "gateway": "VNPAY",
  "bankCode": "",
  "returnContext": { "action": "PUBLISH_POST", "postId": 42 }
}
```

| Field | Bắt buộc | Ghi chú |
|---|---|---|
| `planCode`, `months` | ✔ | Như quote |
| `expectedAmount` | ✔ | = `amount` của quote. Server tính lại; lệch → `400 PAYMENT_PRICE_CHANGED`, **`data` là quote mới** → hiện lại hộp xác nhận với số mới |
| `gateway` | | `VNPAY` (mặc định). `MOCK` chỉ có ở môi trường dev bật giả lập |
| `bankCode` | | Rỗng = chọn ở trang VNPay; hoặc `VNBANK` (thẻ ATM), `VNPAYQR`, `INTCARD` (thẻ quốc tế) |
| `returnContext` | | Việc NTD đang làm dở khi bị hết lượt (§6.2). BE kiểm id thuộc công ty, lưu và trả lại; **không tự thực hiện** |

`returnContext.action`: `PUBLISH_POST` + `postId` · `FEATURE_POST` + `postId` · `SCHEDULE_INTERVIEW` + `applicationId`.

Response `data` là đơn (§4.1) với `status = PENDING` và `paymentUrl` → **`window.location.href = data.paymentUrl`**.

Lỗi khác: `PAYMENT_COMPANY_NOT_VERIFIED`, `PAYMENT_TOO_MANY_PENDING_ORDERS` (đã có 3 đơn chờ chưa huỷ), `PAYMENT_TOO_MANY_ORDERS` (10 đơn / giờ), `PAYMENT_GATEWAY_UNAVAILABLE`, `PAYMENT_GATEWAY_NOT_SUPPORTED`, `PAYMENT_RETURN_CONTEXT_INVALID`, và các lỗi của quote.

### 3.5 `GET /employer/subscription/history` — lịch sử gói

```json
[
  { "id": 13, "companyId": 1, "planCode": "SUPER_VIP", "planName": "Siêu VIP", "months": 1,
    "startsAt": "…", "endsAt": "…", "status": "ACTIVE", "amountPaid": 699000, "creditApplied": 199000,
    "lastPaymentOrderId": 9, "granted": false, "postQuota": null, "featuredQuota": null, "interviewMinutes": null,
    "postVisibleDays": 60, "listingPriority": 2, "badgeLabel": "Nhà tuyển dụng Siêu VIP", "createdAt": "…" },
  { "id": 12, "planCode": "VIP", "status": "REPLACED", "replacedById": 13, "…": "…" }
]
```

| `status` | Hiển thị |
|---|---|
| `ACTIVE` | Đang dùng |
| `EXPIRED` | Hết hạn |
| `REPLACED` | Đã nâng cấp (sang `replacedById`) |

`granted = true` → "Được tặng". `amountPaid` là **giá trị gói** (sau giảm giá, trước bù trừ); tiền thực trả nằm ở đơn. Gia hạn cùng gói kéo dài chính dòng `ACTIVE` (cộng dồn `months`, `amountPaid`), không thêm dòng.

---

## 4. API nhà tuyển dụng — đơn thanh toán

### 4.1 `GET /employer/payments/orders/{code}`

```json
{
  "id": 9, "code": "SH261115100000ABCD",
  "planCode": "SUPER_VIP", "planName": "Siêu VIP", "months": 1, "purchaseType": "UPGRADE",
  "listAmount": 699000, "discountAmount": 0, "creditAmount": 199000, "amount": 500000,
  "subscriptionId": 13, "gateway": "VNPAY", "status": "SUCCESS",
  "paymentUrl": "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?…",
  "expiresAt": "…", "cancelRequestedAt": null, "paidAt": "…", "finishedAt": "…",
  "bankCode": "NCB", "cardType": "ATM", "responseCode": "00", "transactionStatus": "00",
  "returnContext": { "action": "PUBLISH_POST", "postId": 42 }, "createdAt": "…"
}
```

| `status` | Ý nghĩa |
|---|---|
| `PENDING` | Chờ thanh toán / chờ VNPay xác nhận |
| `SUCCESS` | Đã thanh toán. Có `subscriptionId` = gói đã kích hoạt. **Không có `subscriptionId`** (hiếm) = đã trả tiền nhưng cần admin xử lý |
| `FAILED` | Thất bại; `responseCode = "24"` là khách tự huỷ ở VNPay |
| `EXPIRED` | Quá hạn thanh toán và VNPay xác nhận (QueryDR, 2 lần) không có giao dịch |
| `REVIEW_REQUIRED` | Kết quả bất thường, admin kiểm tra |

- `paymentUrl` **chỉ có** khi đơn `PENDING`, chưa yêu cầu huỷ và chưa quá `expiresAt` (15 phút sau khi tạo) → nút "Thanh toán tiếp".
- `PENDING` mà đã quá `expiresAt` (không còn `paymentUrl`) → hiện **"Hết thời gian thanh toán"**. Đơn chỉ chuyển `EXPIRED` sau khi VNPay xác nhận không có giao dịch; QueryDR của VNPay **sandbox** hiện luôn trả lỗi nên trên sandbox đơn bỏ dở sẽ nằm ở `PENDING` — FE không chờ `EXPIRED`.
- Đơn của công ty khác → `PAYMENT_ORDER_NOT_FOUND`.
- Đơn cũ của mô hình ví (trước 28/10/2026) không có `planCode` → hiện "Đơn nạp ví (cũ)".

### 4.2 `POST /employer/payments/orders/search`

```json
{ "status": null, "gateway": null, "code": null, "from": null, "to": null, "page": 0, "size": 20 }
```

Chỉ đơn của công ty mình, mới nhất trước. `from` / `to` (ISO-8601) lọc theo thời gian tạo. Trả `PageResponse` của đơn §4.1.

### 4.3 `POST /employer/payments/orders/{code}/cancel`

Không body. Chỉ **ghi nhận yêu cầu huỷ**: đơn vẫn `PENDING`, có `cancelRequestedAt`, không trả `paymentUrl` nữa, không tính vào giới hạn 3 đơn chờ.
Nếu khách đã trả tiền ở VNPay trước đó thì đơn vẫn `SUCCESS` và gói vẫn được kích hoạt. Lỗi: `PAYMENT_ORDER_NOT_PENDING`.

### 4.4 `POST /employer/payments/mock/{code}/complete?success=true` (chỉ môi trường dev)

Chỉ có khi BE bật `PAYMENT_MOCK_ENABLED=true` (server **tắt** → 404). Đơn phải tạo với `gateway: "MOCK"`; `paymentUrl` của đơn MOCK trỏ tới trang giả lập `PAYMENT_MOCK_PAGE_URL?code=…` có 2 nút Thành công / Thất bại gọi API này. Kết quả đi qua đúng bộ xử lý như VNPay.

---

## 5. Luồng thanh toán & trang `/payment/result`

```mermaid
sequenceDiagram
    participant FE as Trang tuyển dụng
    participant BE as API
    participant V as VNPay
    FE->>BE: GET /employer/subscription/quote?planCode&months
    FE->>BE: POST /employer/subscription/orders {expectedAmount = quote.amount}
    BE-->>FE: data.paymentUrl
    FE->>V: window.location.href = paymentUrl
    V->>BE: IPN (server ↔ server) → đơn SUCCESS, kích hoạt gói
    V->>BE: Return URL (trình duyệt khách)
    BE-->>FE: 302 https://employer.phhjob.click/payment/result?code=SH…
    loop mỗi 2 giây, tối đa ~30 giây
      FE->>BE: GET /employer/payments/orders/{code}
    end
    FE->>BE: GET /employer/subscription (làm mới thẻ gói)
```

Trang `/payment/result` nhận `?code=` (có thể thêm `&invalid=1` khi chữ ký trên Return URL sai — vẫn **tin trạng thái từ server**, không tin tham số trên URL):

| Kết quả `GET /employer/payments/orders/{code}` | Hiển thị |
|---|---|
| `PENDING` | "Đang xác nhận với VNPay…" và tiếp tục gọi lặp. Hết ~30 giây vẫn PENDING: "Kết quả sẽ cập nhật trong vài phút" + link lịch sử đơn. Đã quá `expiresAt` và `responseCode` trống: "Hết thời gian thanh toán" + nút "Mua lại" |
| `SUCCESS` + `subscriptionId` | "Đã kích hoạt {planName} {months} tháng" + nút **"Tiếp tục …"** nếu có `returnContext` + nút "Xem gói" |
| `SUCCESS` không có `subscriptionId` | "Đã nhận thanh toán, đang chờ xử lý — liên hệ hỗ trợ với mã {code}" |
| `FAILED` | `responseCode = "24"` → "Bạn đã huỷ giao dịch"; còn lại "Thanh toán không thành công" + nút "Thử lại" |
| `EXPIRED` | "Đơn đã hết hạn" + nút "Mua lại" |
| `REVIEW_REQUIRED` | "Giao dịch cần kiểm tra, liên hệ hỗ trợ với mã {code}" |

Nút "Tiếp tục" theo `returnContext.action`:

| action | FE làm |
|---|---|
| `PUBLISH_POST` | Gọi lại `PATCH /employer/posts/{postId}/status` `{ "status": "ACTIVE" }` (hoặc mở lại form tin) |
| `FEATURE_POST` | Gọi lại `POST /employer/posts/{postId}/feature` |
| `SCHEDULE_INTERVIEW` | Mở lại form đặt lịch cho `applicationId` |

Ngoài ra khi gói kích hoạt, BE gửi email + thông báo `SUBSCRIPTION_ACTIVATED` (§8); FE đang nghe SSE có thể làm mới thẻ gói ngay.

**Thẻ test VNPay sandbox** (chọn "Thẻ nội địa" → NCB): số thẻ `9704198526191432198`, tên `NGUYEN VAN A`, ngày phát hành `07/15`, OTP `123456`.

---

## 6. Xử lý lỗi

### 6.1 Hết hạn mức — lỗi dùng chung

Mọi chỗ dùng hạn mức (đăng tin, đẩy nổi bật, đặt / sửa lịch phỏng vấn online) trả cùng một lỗi:

```json
{
  "success": false, "statusCode": 400,
  "message": "Đã dùng hết hạn mức POST_PUBLISH của gói trong chu kỳ này. Nâng cấp gói hoặc chờ chu kỳ mới",
  "data": { "feature": "POST_PUBLISH", "planCode": "FREE", "limit": 3, "used": 3,
            "resetAt": "2026-11-30T17:00:00Z", "upgradeSuggested": true }
}
```

| `feature` | Tên hiển thị | Xảy ra ở |
|---|---|---|
| `POST_PUBLISH` | tin đăng mới | `POST /employer/posts` (status ACTIVE), `PUT /employer/posts/{id}`, `PATCH /employer/posts/{id}/status` |
| `FEATURED` | lượt đẩy nổi bật | `POST /employer/posts/{id}/feature` |
| `INTERVIEW_MINUTES` | phút phỏng vấn online (`used` đã gồm phút đang giữ) | tạo / sửa / dời lịch phỏng vấn ONLINE |

Hộp thoại gợi ý: *"Gói {planCode} đã dùng {used}/{limit} {tên} trong chu kỳ này. Làm mới lúc {resetAt}."*

- `upgradeSuggested = true` → nút **"Nâng cấp gói"**: mở `/subscription`, nhớ `returnContext` (§6.2) để gửi kèm khi tạo đơn.
- `upgradeSuggested = false` (đang ở gói cao nhất) → chỉ nút "Đóng".
- Phỏng vấn: thêm lựa chọn "Chuyển sang phỏng vấn trực tiếp".

### 6.2 Giữ việc đang làm khi đi mua gói

```ts
// ví dụ khi đăng tin bị hết lượt
catch (e) {
  if (e.data?.feature) {
    openUpgradeDialog(e.data, { action: 'PUBLISH_POST', postId });
  }
}
// trang /subscription gửi returnContext đã nhớ vào POST /employer/subscription/orders
// trang /payment/result đọc order.returnContext để hiện nút "Tiếp tục"
```

### 6.3 Bảng mã lỗi

| HTTP | Mã | Khi nào | `data` |
|---|---|---|---|
| 400 | `SUBSCRIPTION_QUOTA_EXCEEDED` | Hết hạn mức | §6.1 |
| 400 | `PAYMENT_PRICE_CHANGED` | `expectedAmount` khác số phải trả | quote mới |
| 400 | `SUBSCRIPTION_DOWNGRADE_NOT_ALLOWED` | Mua gói thấp hơn gói đang chạy | `{currentPlanCode, currentEndsAt}` |
| 400 | `SUBSCRIPTION_PLAN_NOT_PURCHASABLE` | Mua gói Miễn phí | |
| 400 | `SUBSCRIPTION_PLAN_INACTIVE` | Gói đã ngừng bán | |
| 400 | `SUBSCRIPTION_PERIOD_NOT_FOUND` | Số tháng không bán | |
| 404 | `SUBSCRIPTION_PLAN_NOT_FOUND` | Sai `planCode` | |
| 400 | `PAYMENT_COMPANY_REQUIRED` | Chưa có hồ sơ công ty | |
| 400 | `PAYMENT_COMPANY_NOT_VERIFIED` | Công ty chưa xác minh (mua gói, đẩy nổi bật) | |
| 400 | `PAYMENT_TOO_MANY_PENDING_ORDERS` | ≥ 3 đơn chờ chưa huỷ | |
| 400 | `PAYMENT_TOO_MANY_ORDERS` | ≥ 10 đơn trong 1 giờ | |
| 400 | `PAYMENT_GATEWAY_UNAVAILABLE` / `PAYMENT_GATEWAY_NOT_SUPPORTED` | Cổng chưa cấu hình / không hỗ trợ | |
| 400 | `PAYMENT_RETURN_CONTEXT_INVALID` | `returnContext` sai action hoặc id không thuộc công ty | |
| 400 | `PAYMENT_ORDER_NOT_PENDING` | Huỷ đơn đã kết thúc | |
| 403 / 404 | `PAYMENT_ORDER_NOT_FOUND` | Sai mã đơn / đơn công ty khác | |
| 400 | `FEATURED_POST_NOT_OPEN` | Đẩy nổi bật tin không đang hiển thị | |
| 400 | `FEATURED_EXCEEDS_PUBLICATION` | Tin còn ít ngày hiển thị hơn 7 ngày nổi bật | `{remainingPublicationDays, featuredDays}` |
| 400 | `EMPLOYER_POST_EXPIRE_DATE_EXCEEDS_PAID_PERIOD` | `expireDate` sau `paidUntil` | |
| 400 | `EMPLOYER_POST_MODERATION_BLOCKED` | Tin bị admin ẩn / từ chối | |

---

## 7. Thay đổi ở các màn hình có sẵn

### 7.1 Tin đăng (NTD) — contract request **không đổi**

`EmployerPostResponse` thêm:

| Field | Ý nghĩa |
|---|---|
| `paidUntil` | Hết **thời hạn hiển thị** của lần đăng hiện tại (15 / 30 / 60 ngày theo gói lúc đăng) |
| `planCode` | Gói của công ty khi đăng: `FREE` / `VIP` / `SUPER_VIP` (tin đăng trước khi có gói VIP có thể `null`) |
| `listingPriority` | 0 / 1 / 2 |
| `featured`, `featuredUntil` | Đang nổi bật và đến khi nào |

Chuyển tin sang `ACTIVE` (tạo kèm `status: ACTIVE`, sửa tin, đổi trạng thái):

| Tình huống | Kết quả |
|---|---|
| `paidUntil` còn ở tương lai (đóng rồi mở lại) | Mở lại, **không tốn lượt** |
| Tin nháp / `paidUntil` đã qua | Tốn **1 lượt đăng tin**; `paidUntil = lúc đăng + postVisibleDays` |
| Hết lượt | `SUBSCRIPTION_QUOTA_EXCEEDED` (`POST_PUBLISH`); tin không đổi trạng thái — tạo tin kèm ACTIVE thì tin **không được tạo** |
| Sửa tin đang ACTIVE | Không tốn lượt |

Gợi ý nút: `paidUntil > now` → "Mở lại"; ngược lại → "Đăng tin (dùng 1 lượt · còn {posts.remaining})".
`expireDate` (hạn nhận hồ sơ) không được sau `paidUntil`; để trống thì BE lấy `paidUntil`.

### 7.2 `POST /employer/posts/{id}/feature` — đẩy nổi bật

Không body. Tốn 1 lượt nổi bật; tin nổi bật `featuredDays` (7) ngày, **nối tiếp** nếu đang nổi bật; không vượt `paidUntil`.

```json
{ "postId": 42, "planCode": "VIP", "startsAt": "…", "endsAt": "…", "paidUntil": "…", "featuredUntil": "…",
  "featuredLimit": 3, "featuredUsed": 2, "resetAt": "…" }
```

Gợi ý chỉ bật nút khi tin `ACTIVE` và `paidUntil` còn ít nhất `featuredDays` ngày sau thời điểm bắt đầu nổi bật; `featuredLimit = null` = không giới hạn.

### 7.3 `GET /employer/posts/{id}/stats` — hiệu quả tin

```json
{ "postId": 42, "featuredUntil": "…",
  "days": [ { "date": "2026-11-06", "featuredImpressions": 120, "detailViews": 35, "applications": 4, "featured": true } ],
  "featuredAverage": { "days": 7, "featuredImpressions": 110.3, "detailViews": 30.1, "applications": 3.4 },
  "normalAverage":   { "days": 5, "featuredImpressions": 0, "detailViews": 8.2, "applications": 0.6 } }
```

So sánh "khi nổi bật / ngày" với "bình thường / ngày" để NTD thấy hiệu quả. Average `null` = chưa có ngày nào thuộc nhóm đó.

### 7.4 Phỏng vấn online

API không đổi. Buổi ONLINE **giữ** `durationMinutes` phút ngay khi tạo; quyết toán theo thời lượng gọi thật sau khi phòng đóng (dưới 60 giây không tính, còn lại làm tròn lên). Thiếu phút → `SUBSCRIPTION_QUOTA_EXCEEDED` (`INTERVIEW_MINUTES`). Gọi lố hạn mức không bị thu thêm, BE gửi thông báo `CALL_MINUTES_SHORTFALL`.

### 7.5 Trang ứng viên — tìm kiếm & nhãn

- `POST /posts/search` với `sort` bỏ trống / `DEFAULT`: **tin gói cao lên trước** (`listingPriority` giảm dần) rồi mới nhất. `NEWEST`: chỉ theo mới nhất. `EXPIRING_SOON`: sắp hết hạn nhận hồ sơ trước. Giữ nguyên thứ tự server trả.
- `featuredOnly: true` chỉ lấy tin đang nổi bật. Khối "Việc làm nổi bật": `POST /posts/featured/search` (trả mảng theo thứ tự sắp xếp của bộ lọc; trang chủ `?limit=8`, trang tìm việc mặc định 3).
- Nhãn trên thẻ tin: `planCode = VIP` → "VIP", `SUPER_VIP` → "Siêu VIP", `FREE` / `null` → không nhãn; `featured = true` → "Nổi bật".
- Mỗi lần xem chi tiết `GET /posts/{id}` và mỗi lần tin xuất hiện ở khối nổi bật được cộng vào thống kê §7.3.

---

## 8. Thông báo (BE tự gửi)

Mỗi sự kiện có **email** và **thông báo trong ứng dụng** (SSE, [`notification-fe-integration.md`](notification-fe-integration.md)). FE chỉ cần trang đích và xử lý bấm thông báo theo `link` hoặc `targetType` + `targetId`.

| `type` (in-app) | Khi | `targetType` / `targetId` | `link` (server) |
|---|---|---|---|
| `SUBSCRIPTION_ACTIVATED` | Đơn SUCCESS kích hoạt gói | SUBSCRIPTION / id đăng ký | `https://employer.phhjob.click/subscription` |
| `SUBSCRIPTION_EXPIRING` | Trước 3 ngày hết hạn | SUBSCRIPTION / id đăng ký | như trên |
| `SUBSCRIPTION_EXPIRED` | Khi hết hạn (về Miễn phí) | SUBSCRIPTION / id đăng ký | như trên |
| `CALL_MINUTES_SHORTFALL` | Buổi gọi vượt hạn mức phút | SUBSCRIPTION / `null` | như trên |
| `POST_EXPIRING` | Trước 3 ngày tin hết thời hạn hiển thị | POST / id tin | `https://employer.phhjob.click/posts/{id}` |
| `FEATURED_ENDED` | Tin hết nổi bật | POST / id tin | như trên |

Khi nhận `SUBSCRIPTION_ACTIVATED` / `SUBSCRIPTION_EXPIRED` qua SSE nên gọi lại `GET /employer/subscription` để cập nhật thẻ gói.

---

## 9. API admin (`/api/v1/admin`, trang admin)

Quyền: `payment_admin_read` (đọc), `payment_admin_catalog_manage` (gói, kỳ mua), `payment_admin_wallet_adjust` (tặng gói, requery, quyết toán phút tay) — role `Super Admin` được gán cả 3 bằng migration `admin/0006-admin-payment-grants.yaml`; role khác cần gán thủ công. Thao tác ghi cần BE cấu hình `APP_ADMIN_SUPER_ROLE_ID`, có ghi audit; header `X-Admin-Reason` (tuỳ chọn) được lưu vào audit.

| Method | Path | Quyền | Ghi chú |
|---|---|---|---|
| GET | `/subscriptions/plans` | `payment_admin_read` | Mọi gói kể cả đã tắt (`active`), kèm `prices` |
| POST / PUT | `/subscriptions/plans`, `/subscriptions/plans/{id}` | `payment_admin_catalog_manage` | Body đầy đủ: `code` (không đổi được sau khi tạo), `name`, `description`, `monthlyPrice` (gói trả phí ≥ 10.000đ), `postQuota` / `featuredQuota` / `interviewMinutes` (null = không giới hạn), `featuredDays`, `postVisibleDays`, `listingPriority`, `badgeLabel`, `sortOrder`, `active`. Sửa gói không ảnh hưởng đăng ký đang chạy |
| GET | `/subscriptions/periods` | `payment_admin_read` | Kỳ mua: `months`, `discountPercent`, `active` |
| POST / PUT | `/subscriptions/periods`, `/subscriptions/periods/{id}` | `payment_admin_catalog_manage` | `{months 1–36, discountPercent 0–90, active}` |
| POST | `/subscriptions/search` | `payment_admin_read` | `{companyId?, planCode?, status?, expiringWithinDays?, page, size}` — có `companyName`, `note` |
| GET | `/subscriptions/companies/{companyId}` | `payment_admin_read` | `{current: gói + hạn mức như §3.1, history: [...]}` |
| POST | `/subscriptions/grant` | `payment_admin_wallet_adjust` | `{companyId, planCode, months, reason ≥ 10 ký tự}` — tặng 0đ: mới / gia hạn / nâng cấp, không hạ gói |
| POST | `/payments/orders/search` | `payment_admin_read` | Thêm lọc `companyId`, `reviewRequired`; đơn có `companyName`, `gatewayTxnNo`, `completedBy`, `reviewReason`, `note` |
| GET | `/payments/orders/{code}` | `payment_admin_read` | Kèm `gatewayLogs` (IPN / RETURN / QUERYDR gốc) |
| POST | `/payments/orders/{code}/requery` | `payment_admin_wallet_adjust` | Hỏi lại VNPay ngay cho đơn PENDING (sandbox hiện trả 99 → giữ PENDING) |
| POST | `/payments/call-billings/search` | `payment_admin_read` | Phút phỏng vấn theo buổi; `shortfallOnly` |
| POST | `/payments/call-billings/{interviewId}/settle` | `payment_admin_wallet_adjust` | Quyết toán tay khi đồng bộ VideoSDK lỗi lâu |
| GET | `/payments/stats?from&to` | `payment_admin_read` | `revenueByDay`, `revenueByPlan`, `ordersByStatus`, `companiesByPlan`, `usageByFeature`, `current {paidCompanies, expiringIn7Days, reservedMinutes, featuredPosts, overQuotaInterviews}` |
| GET | `/payments/reconciliation` | `payment_admin_read` | Danh sách lệch + `clean` |

Gợi ý màn admin: bảng gói (sửa giá / hạn mức / bật tắt), bảng kỳ mua, danh sách đăng ký (lọc sắp hết hạn), chi tiết công ty + nút "Tặng gói", danh sách đơn + chi tiết log VNPay + "Kiểm tra lại", dashboard doanh thu theo gói.

---

## 10. Môi trường & cách test

| Biến (`.env` BE) | Server | Local |
|---|---|---|
| `VNPAY_RETURN_URL` | `https://api.phhjob.click/api/v1/payments/vnpay/return` | `http://localhost:8081/api/v1/payments/vnpay/return` |
| `VNPAY_CONFIRM_FROM_RETURN` | `false` (chỉ IPN xác nhận) | `true` (VNPay không gọi được IPN về localhost) |
| `PAYMENT_RESULT_URL` | `https://employer.phhjob.click/payment/result` | `http://localhost:5500/index.html` (trang test) |
| `PAYMENT_SUBSCRIPTION_URL` | `https://employer.phhjob.click/subscription` | |
| `PAYMENT_POST_URL` | `https://employer.phhjob.click/posts/{id}` | |
| `PAYMENT_MOCK_ENABLED` | `false` | `true` khi test không qua VNPay |

- **IPN URL** đăng ký với VNPay: `https://api.phhjob.click/api/v1/webhooks/vnpay/ipn`. Chưa đăng ký thì khách trả tiền xong đơn vẫn PENDING.
- Return URL BE luôn chuyển hướng về `PAYMENT_RESULT_URL?code=…` — FE local muốn nhận redirect thì BE local phải trỏ `PAYMENT_RESULT_URL` về trang FE local.
- **Bruno**: environment `Payment Local`; chạy `Get Subscription Quote` → `Create Subscription Order` → mở `paymentUrl` (hoặc `Complete Mock Payment` / `Webhooks - VNPay/Simulate VNPay IPN`).
- **Trang test tạm** của BE: `tools/payment-test-ui` (README trong thư mục) — tham khảo luồng UI khi FE làm thật.

---

## 11. Checklist FE

Trang tuyển dụng:

- [ ] Thẻ "Gói của bạn" (§3.1): tên gói, nhãn, ngày hết hạn, 3 thanh hạn mức, nút Gia hạn / Nâng cấp
- [ ] Trang `/subscription` (§3.2–3.4): bảng gói, chọn số tháng, hộp xác nhận theo quote, xử lý `PAYMENT_PRICE_CHANGED`, chuyển tới VNPay
- [ ] Trang `/payment/result` (§5): gọi lặp, 6 trạng thái, nút "Tiếp tục" theo `returnContext`
- [ ] Lịch sử gói và đơn (§3.5, §4.2), huỷ đơn chờ (§4.3)
- [ ] Hộp "Hết hạn mức" dùng chung (§6.1) ở đăng tin, đẩy nổi bật, đặt lịch online
- [ ] Trang tin: `paidUntil`, nút "Đẩy nổi bật" (§7.2), "Hiệu quả tin" (§7.3), nhãn VIP
- [ ] Bấm thông báo của gói VIP (§8)

Trang ứng viên:

- [ ] Nhãn VIP / Siêu VIP / Nổi bật trên thẻ tin; giữ thứ tự server; khối "Việc làm nổi bật" (§7.5)

Trang admin:

- [ ] Các màn §9
