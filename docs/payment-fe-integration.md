# Thanh toán — Hướng dẫn tích hợp FE (2026-10-28)

> ⚠️ **Hướng kinh doanh đã đổi (2026-10-28): gói VIP theo tháng cho công ty — xem [`vip-subscription-design.md`](vip-subscription-design.md), tích hợp FE mới ở [`vip-fe-integration.md`](vip-fe-integration.md).** Ví nạp tiền, gói đăng tin từng lần, mua nổi bật và mua phút lẻ trong file này **không còn áp dụng**; chỉ phần hạ tầng VNPay (tạo đơn, ký, IPN, QueryDR, MOCK, trang kết quả) còn giá trị.

> Đọc kèm: [`payment-feature-flows.md`](payment-feature-flows.md) (nghiệp vụ, màn hình), [`payment-api.md`](payment-api.md) (bảng API rút gọn).
> File này đi theo **từng màn hình**: gọi API nào, theo thứ tự nào, request/response mẫu, xử lý lỗi ra sao.

---

## Mục lục

1. [Quy ước chung](#1-quy-ước-chung)
2. [Kiểu dữ liệu (TypeScript)](#2-kiểu-dữ-liệu-typescript)
3. [Xử lý lỗi — cách nhận biết từng lỗi](#3-xử-lý-lỗi--cách-nhận-biết-từng-lỗi)
4. [Màn hình "Ví & dịch vụ"](#4-màn-hình-ví--dịch-vụ)
5. [Luồng nạp tiền (VNPay / MOCK)](#5-luồng-nạp-tiền-vnpay--mock)
6. [Trang kết quả thanh toán](#6-trang-kết-quả-thanh-toán)
7. [Quay lại việc đang làm dở (`returnContext`)](#7-quay-lại-việc-đang-làm-dở-returncontext)
8. [Đăng tin theo gói](#8-đăng-tin-theo-gói)
9. [Gia hạn tin](#9-gia-hạn-tin)
10. [Tin nổi bật (NTD mua)](#10-tin-nổi-bật-ntd-mua)
11. [Tin nổi bật (trang công khai)](#11-tin-nổi-bật-trang-công-khai)
12. [Hiệu quả tin](#12-hiệu-quả-tin)
13. [Phỏng vấn online & phút gọi](#13-phỏng-vấn-online--phút-gọi)
14. [Lịch sử ví / lịch sử phút](#14-lịch-sử-ví--lịch-sử-phút)
15. [Admin](#15-admin)
16. [Nhãn hiển thị (enum → tiếng Việt)](#16-nhãn-hiển-thị-enum--tiếng-việt)
17. [Checklist cho FE](#17-checklist-cho-fe)

---

## 1. Quy ước chung

| Mục | Quy ước |
|---|---|
| Base URL | `{API}/api/v1` |
| Auth | `Authorization: Bearer <accessToken>` như các API khác. API NTD cần tài khoản `EMPLOYER`, admin cần `ADMIN` + quyền `payment_admin_*` |
| Ngôn ngữ | `Accept-Language: vi` hoặc `en` — `message` trả về đã dịch sẵn |
| Bọc response | Mọi API (trừ IPN VNPay) trả `{ data, message, statusCode, success }`; trường `null` bị bỏ khỏi JSON |
| Tiền | Số nguyên **VND** (`50000` = 50.000đ). Hiển thị: `new Intl.NumberFormat('vi-VN').format(v) + 'đ'` |
| Phút | Số nguyên phút |
| Thời gian | ISO-8601 UTC (`2026-11-27T05:54:31.195620Z`). Hiển thị theo `Asia/Ho_Chi_Minh` |
| Phân trang | Các API `.../search` trả `PageResponse`: `{ items, page, size, totalItems, totalPages, first, last }`; body gửi `{ page, size }` (page bắt đầu từ 0, size tối đa 100) |
| Giá | Luôn hiển thị `price` server trả (giá **đang áp dụng**). Khi xác nhận mua, gửi lại đúng số đó làm `expectedPrice` |

> **Không bao giờ tự tính tiền ở FE.** FE chỉ hiển thị và gửi `packageCode` + `expectedPrice`; server tự tính và từ chối nếu giá đã đổi.

---

## 2. Kiểu dữ liệu (TypeScript)

```ts
type Money = number;          // VND
type ISODate = string;

interface ApiResponse<T> {
  data?: T;
  message: string;            // đã dịch theo Accept-Language
  statusCode: number;
  success: boolean;
  errors?: string[];          // lỗi validation
}

interface PageResponse<T> {
  items: T[]; page: number; size: number;
  totalItems: number; totalPages: number; first: boolean; last: boolean;
}

interface Wallet {
  walletId?: number;          // chưa có khi công ty chưa phát sinh giao dịch nào
  companyId: number;
  balance: Money;
  callMinutesBalance: number;
  callMinutesReserved: number;   // đang giữ cho các buổi phỏng vấn online đã đặt
  callMinutesAvailable: number;  // = balance - reserved, dùng được để đặt lịch mới
  trialUsesLeft?: number;        // lượt Dùng thử còn lại
  pendingOrders?: number;        // đơn nạp đang chờ (chưa yêu cầu huỷ)
}

interface PackageOption {
  id: number;
  code: string;                  // gửi lên khi mua
  name: string;
  description?: string;
  serviceType?: 'POST_PUBLISH' | 'POST_FEATURED';
  durationDays?: number;         // gói đăng tin / nổi bật
  callMinutesGrant?: number;     // gói đăng tin: số phút gọi tặng kèm
  minutes?: number;              // gói phút
  bonusMinutes?: number;
  amount?: Money;                // gói nạp: số tiền trả qua VNPay
  bonusAmount?: Money;           // gói nạp: tiền tặng
  price: Money;                  // GIÁ ĐANG ÁP DỤNG → gửi lại làm expectedPrice
  originalPrice?: Money;         // chỉ có khi đang ưu đãi → hiển thị gạch ngang
  promoLabel?: string;           // VD "Tiết kiệm 17%"
  promoTo?: ISODate;             // ưu đãi có hạn → "Ưu đãi đến 31/12"
  maxUsesPerCompany?: number;
  usesLeft?: number;             // gói giới hạn lượt (Dùng thử)
  defaultPackage?: boolean;      // gói chọn sẵn
  recommended?: boolean;         // gắn "Khuyên dùng"
  affordable?: boolean;          // đủ tiền (và còn lượt) → false thì làm mờ + nút "Nạp thêm"
  sortOrder?: number;
}

type ReturnAction = 'PUBLISH_POST' | 'FEATURE_POST' | 'BUY_CALL_MINUTES' | 'SCHEDULE_INTERVIEW';
interface ReturnContext {
  action: ReturnAction;
  postId?: number;               // PUBLISH_POST, FEATURE_POST
  applicationId?: number;        // SCHEDULE_INTERVIEW
  packageCode?: string;
}

type OrderStatus = 'PENDING' | 'SUCCESS' | 'FAILED' | 'EXPIRED' | 'REVIEW_REQUIRED';
interface PaymentOrder {
  id: number;
  code: string;                  // VD "SH2610281254302KSA"
  topupPackageCode: string;
  topupPackageName: string;
  amount: Money;
  bonusAmount: Money;
  gateway: 'VNPAY' | 'MOCK';
  status: OrderStatus;
  paymentUrl?: string;           // chỉ có khi còn thanh toán được
  expiresAt: ISODate;            // tạo đơn + 15 phút
  cancelRequestedAt?: ISODate;
  paidAt?: ISODate;
  finishedAt?: ISODate;
  bankCode?: string;
  cardType?: string;
  responseCode?: string;
  transactionStatus?: string;
  returnContext?: ReturnContext;
  createdAt: ISODate;
}

interface PostPaymentQuote {
  postId: number;
  balance: Money;
  availableCallMinutes?: number;
  paidUntil?: ISODate;           // hết thời gian đăng đã trả
  featuredUntil?: ISODate;
  needsPayment?: boolean;        // publish-quote: false = tin còn hạn, mở lại miễn phí
  suggestedPackageCode?: string; // publish-quote: gói chọn sẵn
  renewStartsAt?: ISODate;       // publish-quote: gia hạn bắt đầu từ đây
  open?: boolean;                // feature-quote: tin có đang hiển thị không
  remainingPublicationDays?: number;
  featuredStartsAt?: ISODate;    // feature-quote: mua thêm bắt đầu từ đây
  options: PackageOption[];
}

interface PostPaymentResult {
  postId: number;
  packageCode: string;
  chargedPrice: Money;
  callMinutesGranted?: number;
  startsAt: ISODate;
  endsAt: ISODate;
  paidUntil?: ISODate;
  featuredUntil?: ISODate;
  balance: Money;
}

interface LedgerEntry {
  id: number;
  entryType: string;             // xem §16
  amount: number;                // có dấu: VND (lịch sử ví) hoặc phút (lịch sử phút)
  balanceAfter: number;
  reservedAfter?: number;        // lịch sử phút
  refType?: string;
  refId?: number;
  description?: string;          // VD "Tin 30 ngày: Java Dev"
  reason?: string;               // điều chỉnh admin
  createdAt: ISODate;
}

// Bổ sung vào kiểu tin hiện có
interface EmployerPost /* ...các trường cũ... */ {
  paidUntil?: ISODate;
  featured: boolean;
  featuredUntil?: ISODate;
}
```

---

## 3. Xử lý lỗi — cách nhận biết từng lỗi

`message` đã là câu tiếng Việt/Anh hiển thị được ngay. Muốn xử lý riêng (mở hộp "Nạp thêm", hỏi lại giá…) thì **dựa vào HTTP status + trường trong `data`**, không dựa vào nội dung `message`:

| Nhận biết | Ý nghĩa | FE làm gì |
|---|---|---|
| `400` và `data.missing` | Ví không đủ tiền. `data = { required, balance, missing }` | Hộp "Thiếu {missing}đ" + nút **Nạp thêm** (kèm `returnContext`, §7) |
| `409` và `data.price` | Giá gói đã đổi (VD ưu đãi vừa hết). `data = { price }` | Cập nhật giá hiển thị = `data.price`, hỏi lại "Giá mới là …, tiếp tục?" rồi gửi lại với `expectedPrice = data.price` |
| `400` và `data.requiredMinutes` | Không đủ phút gọi khi đặt/sửa lịch online. `data = { requiredMinutes, availableMinutes }` | Hộp 3 lựa chọn (§13.3) |
| `400` và `data.remainingPublicationDays` | Gói nổi bật vượt thời gian đăng còn lại | "Tin chỉ còn N ngày" + nút **Gia hạn tin** / chọn gói ngắn hơn |
| `400` khác | Lỗi nghiệp vụ (gói ngừng bán, hết lượt Dùng thử, tin bị admin ẩn, công ty chưa xác minh…) | Toast `message` |
| `403` / `404` | Không có quyền / không tìm thấy | Toast `message` |

```ts
function handlePaymentError(res: ApiResponse<any>, ctx: { retry(expectedPrice: number): void; returnContext?: ReturnContext }) {
  const d = res.data ?? {};
  if (res.statusCode === 400 && d.missing !== undefined) return openTopupDialog({ missing: d.missing, returnContext: ctx.returnContext });
  if (res.statusCode === 409 && d.price !== undefined) return confirmNewPrice(d.price).then(ok => ok && ctx.retry(d.price));
  if (res.statusCode === 400 && d.requiredMinutes !== undefined) return openNotEnoughMinutesDialog(d);
  if (res.statusCode === 400 && d.remainingPublicationDays !== undefined) return openFeatureTooLongDialog(d.remainingPublicationDays);
  toast.error(res.message);
}
```

---

## 4. Màn hình "Ví & dịch vụ"

Route gợi ý: `/employer/wallet`. Gọi song song:

| API | Dùng để |
|---|---|
| `GET /employer/wallet` | Số dư, phút, lượt Dùng thử |
| `GET /employer/payments/topup-options` | Giới hạn số tiền, nút gợi ý, mốc tặng tiền |
| `GET /employer/call-minutes/packages` | Gói mua thêm phút (phương án phụ, đặt ở dưới) |
| `POST /employer/payments/orders/search` `{ "page": 0, "size": 10 }` | Tab "Đơn nạp tiền" |
| `POST /employer/wallet/ledger/search` | Tab "Lịch sử ví" |
| `POST /employer/call-minutes/ledger/search` | Tab "Lịch sử phút" |
| `POST /employer/posts/search` (API cũ) | Tạo mục "Cần chú ý" từ `paidUntil`, `featuredUntil` |

**`GET /employer/wallet`** →

```json
{
  "data": {
    "walletId": 1, "companyId": 1,
    "balance": 360000,
    "callMinutesBalance": 300, "callMinutesReserved": 45, "callMinutesAvailable": 255,
    "trialUsesLeft": 0, "pendingOrders": 0
  },
  "message": "Lấy thông tin ví thành công", "statusCode": 200, "success": true
}
```

**Mục "Cần chú ý"** (FE tự tính từ danh sách tin của NTD):

| Điều kiện | Dòng hiển thị | Nút |
|---|---|---|
| `status = ACTIVE` và `paidUntil` trong 3 ngày tới | "Tin X hết hạn sau N ngày" | Gia hạn (§9) |
| `featured = true` và `featuredUntil` trong 1 ngày tới | "Tin X hết nổi bật sau N giờ" | Gia hạn nổi bật (§10) |
| `callMinutesAvailable < 30` | "Phút gọi sắp hết" | Mua thêm phút (§13.4) |
| `pendingOrders > 0` | "Có N đơn nạp đang chờ" | Mở tab Đơn nạp |

---

## 5. Luồng nạp tiền (VNPay / MOCK)

### 5.1 Ô nhập số tiền

NTD **tự nhập số tiền**. Các gói nạp do admin cấu hình chỉ còn là **nút gợi ý** và **mốc tặng tiền**: nạp từ mốc trở lên được tặng theo mốc cao nhất đã đạt (nhập tay hay bấm nút cùng số tiền thì tặng như nhau).

`GET /employer/payments/topup-options` →

```json
{ "data": {
  "minAmount": 10000, "maxAmount": 50000000, "step": 1000,
  "suggestions": [100000, 200000, 500000],
  "bonusTiers": [ { "fromAmount": 500000, "bonusAmount": 50000, "label": "Nạp từ 500.000đ tặng 50.000đ" } ]
} }
```

```
┌────────────────────────────────────────────┐
│ Số tiền nạp  [ 300000            ] đ       │
│ [100.000đ] [200.000đ] [500.000đ]           │
│ Trả 300.000đ · nhận 300.000đ               │
│ Nạp thêm 200.000đ để được tặng 50.000đ.    │
│                              [ Nạp tiền ]  │
└────────────────────────────────────────────┘
```

- Kiểm ngay ở FE: `minAmount ≤ amount ≤ maxAmount` và `amount % step === 0` (server kiểm lại).
- Tiền tặng xem trước = `bonusAmount` lớn nhất trong các mốc có `fromAmount ≤ amount`.
- Mở từ lỗi thiếu tiền (§3): điền sẵn số tiền = `data.missing` làm tròn lên theo `step` (và ≥ `minAmount`).

### 5.2 Tạo đơn và chuyển sang cổng

`POST /employer/payments/orders`

```json
{
  "amount": 300000,
  "gateway": "VNPAY",
  "bankCode": "VNBANK",
  "returnContext": { "action": "PUBLISH_POST", "postId": 2, "packageCode": "POST_30D" }
}
```

| Trường | Bắt buộc | Ghi chú |
|---|---|---|
| `amount` | ✓ | VND. Sai giới hạn → `400`, `data = { minAmount, maxAmount, step }`. Tiền tặng do server tự tính theo mốc |
| `topupPackageId` | | Chỉ để tương thích client cũ (gửi gói thì lấy số tiền của gói); FE mới không cần |
| `gateway` | | Mặc định `VNPAY`. `MOCK` chỉ chạy ở môi trường dev/demo |
| `bankCode` | | `VNBANK` (ATM nội địa), `VNPAYQR` (QR), `INTCARD` (thẻ quốc tế). Bỏ trống → chọn ở trang VNPay |
| `returnContext` | | Chỉ gửi khi đang nạp **giữa chừng** một hành động (§7) |

→ `200`

```json
{ "data": {
  "id": 12, "code": "SH261028125434A8D3",
  "topupPackageCode": "TOPUP_500K", "topupPackageName": "Nạp 500.000đ tặng 50.000đ",
  "amount": 500000, "bonusAmount": 50000, "gateway": "VNPAY", "status": "PENDING",
  "paymentUrl": "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?vnp_Amount=50000000&...&vnp_SecureHash=...",
  "expiresAt": "2026-10-28T06:09:34Z",
  "returnContext": { "action": "PUBLISH_POST", "postId": 2, "packageCode": "POST_30D" },
  "createdAt": "2026-10-28T05:54:34Z"
} }
```

FE: lưu `code` vào `sessionStorage` (phòng khi người dùng mở lại tab), rồi `window.location.href = data.paymentUrl`.

**Lỗi có thể gặp khi tạo đơn:**

| Tình huống | Hiển thị |
|---|---|
| Đang có ≥ 3 đơn chờ chưa huỷ | `message` + gợi ý mở tab Đơn nạp để huỷ bớt |
| > 10 đơn trong 1 giờ | `message` |
| Công ty chưa xác minh | `message` + link tới hồ sơ công ty |
| Cổng tạm không dùng được | `message` |
| `returnContext` sai (tin của công ty khác…) | `message` — FE kiểm lại code |

### 5.3 Thẻ test VNPay sandbox (cho QA)

Ngân hàng **NCB** · Số thẻ `9704198526191432198` · Tên `NGUYEN VAN A` · Ngày phát hành `07/15` · OTP `123456`. Bấm "Huỷ" trên VNPay để thử ca khách huỷ.

### 5.4 Huỷ đơn

`POST /employer/payments/orders/{code}/cancel` → đơn **vẫn `PENDING`**, có `cancelRequestedAt`, không còn `paymentUrl`.

UI sau khi huỷ: *"Đã ghi nhận yêu cầu huỷ. Nếu bạn đã thanh toán ở tab VNPay, tiền vẫn được cộng vào ví sau khi xác nhận."* Đơn đã yêu cầu huỷ không chặn tạo đơn mới.

### 5.5 Cổng MOCK (môi trường dev / demo)

Khi tạo đơn với `"gateway": "MOCK"`, `paymentUrl` = `{FE}/employer/payment/mock?code=SH...`. FE làm trang này:

```
┌───────────────────────────────────────────┐
│  Thanh toán giả lập — Đơn SH2610...       │
│  Số tiền: 500.000đ                        │
│  [ Thanh toán thành công ] [ Thất bại ]   │
└───────────────────────────────────────────┘
```

- `GET /employer/payments/orders/{code}` để hiện số tiền.
- Nút: `POST /employer/payments/mock/{code}/complete?success=true` (hoặc `false`) → rồi chuyển tới trang kết quả `/employer/payment/result?code=...`.
- Endpoint này **không tồn tại** ở môi trường thật (trả 404) — trang chỉ cần có ở bản dev/demo.

---

## 6. Trang kết quả thanh toán

Route bắt buộc: **`/employer/payment/result?code={code}`** (backend redirect về đây sau VNPay; có thể kèm `&invalid=1`).

```ts
async function pollOrder(code: string) {
  const deadline = Date.now() + 30_000;
  while (Date.now() < deadline) {
    const res = await api.get<PaymentOrder>(`/employer/payments/orders/${code}`);
    if (res.data!.status !== 'PENDING') return res.data!;
    await sleep(2000);
  }
  return (await api.get<PaymentOrder>(`/employer/payments/orders/${code}`)).data!; // vẫn PENDING
}
```

| `status` | Hiển thị | Nút |
|---|---|---|
| `SUCCESS` | ✅ "Nạp thành công {amount}đ (+{bonusAmount}đ tặng)" + số dư mới (`GET /employer/wallet`) | "Tiếp tục …" nếu có `returnContext` (§7), "Về Ví & dịch vụ" |
| `PENDING` (hết 30 giây) | ⏳ "Đang xác nhận với VNPay, kết quả sẽ cập nhật trong vài phút" | "Kiểm tra lại", "Về Ví" |
| `FAILED` | ❌ "Thanh toán không thành công" (`responseCode = 24` → "Bạn đã huỷ giao dịch") | "Thử lại" (tạo đơn mới) |
| `EXPIRED` | ⌛ "Đơn đã hết hạn" | "Tạo đơn mới" |
| `REVIEW_REQUIRED` | ⚠️ "Giao dịch cần được kiểm tra, vui lòng liên hệ hỗ trợ kèm mã {code}" | "Liên hệ hỗ trợ" |

> `invalid=1` chỉ có nghĩa chữ ký trên URL trả về không khớp — **vẫn poll đơn bình thường**, không kết luận thất bại. Trạng thái thật chỉ đến từ server.

---

## 7. Quay lại việc đang làm dở (`returnContext`)

Khi người dùng bấm "Nạp thêm" từ giữa một hành động, gửi `returnContext` lúc tạo đơn. Sau khi đơn `SUCCESS`, trang kết quả đọc lại `order.returnContext`:

| `action` | Nút trên trang kết quả | Bấm vào thì |
|---|---|---|
| `PUBLISH_POST` | "Tiếp tục đăng tin" | Mở lại hộp chọn gói của tin `postId`, chọn sẵn `packageCode` (§8) |
| `FEATURE_POST` | "Tiếp tục đẩy nổi bật" | Mở hộp nổi bật của `postId`, chọn sẵn `packageCode` (§10) |
| `BUY_CALL_MINUTES` | "Tiếp tục mua phút" | Mở hộp mua phút, chọn sẵn `packageCode` (§13.4) |
| `SCHEDULE_INTERVIEW` | "Quay lại đặt lịch phỏng vấn" | Mở form đặt lịch của `applicationId`; dữ liệu form FE tự lưu tạm (sessionStorage) |

**Server không tự thực hiện hành động** — người dùng vẫn phải bấm xác nhận lần nữa, và giá được báo lại (quote mới).

---

## 8. Đăng tin theo gói

### 8.1 Khi nào cần hỏi gói

Người dùng bấm "Đăng tin" (tin `DRAFT`/`CLOSED`, hoặc tạo mới với trạng thái `ACTIVE`):

1. Tin đã có (có `id`): gọi `GET /employer/posts/{id}/publish-quote`.
   - `needsPayment = false` → tin còn hạn đã trả: **không cần hộp chọn gói**, gọi luôn `PATCH .../status { "status": "ACTIVE" }`.
   - `needsPayment = true` → mở hộp chọn gói (§8.2).
2. Tạo tin mới và đăng ngay: chưa có id để quote → lấy danh sách gói bằng `GET /employer/post-packages?serviceType=POST_PUBLISH` + `GET /employer/wallet`, rồi gửi gói đã chọn trong `POST /employer/posts`.

### 8.2 Hộp chọn gói

`GET /employer/posts/2/publish-quote` →

```json
{ "data": {
  "postId": 2, "balance": 40000, "availableCallMinutes": 60,
  "needsPayment": true, "suggestedPackageCode": "POST_30D",
  "renewStartsAt": "2026-10-28T05:54:31Z",
  "options": [
    { "code": "POST_15D", "name": "Tin 15 ngày", "durationDays": 15, "price": 30000, "originalPrice": 35000,
      "callMinutesGrant": 60, "affordable": true },
    { "code": "POST_30D", "name": "Tin 30 ngày", "durationDays": 30, "price": 50000, "originalPrice": 60000,
      "promoLabel": "Tiết kiệm 17%", "callMinutesGrant": 120, "defaultPackage": true, "affordable": false },
    { "code": "POST_60D", "name": "Tin 60 ngày", "durationDays": 60, "price": 90000, "originalPrice": 120000,
      "promoLabel": "Ưu đãi tin dài ngày", "promoTo": "2026-12-31T17:00:00Z", "callMinutesGrant": 240, "affordable": false }
  ]
} }
```

Gói Dùng thử (`TRIAL_30D`, `price = 0`, có `usesLeft`) chỉ có trong `options` khi còn lượt.

```
┌───────────────────────────────────────────────────────────────┐
│ Đăng tin "Java Dev"                         Số dư: 40.000đ    │
├───────────────────────────────────────────────────────────────┤
│ ( ) Tin 15 ngày   ~~35.000đ~~ 30.000đ   + 60 phút gọi         │
│ (•) Tin 30 ngày ⭐ ~~60.000đ~~ 50.000đ   + 120 phút gọi        │
│     Tiết kiệm 17%                       Thiếu 10.000đ [Nạp thêm]│
│ ( ) Tin 60 ngày   ~~120.000đ~~ 90.000đ  + 240 phút gọi        │
│     Ưu đãi đến 31/12                    Thiếu 50.000đ          │
├───────────────────────────────────────────────────────────────┤
│ Tin hiển thị 30 ngày, đến 27/11/2026.                         │
│                                   [ Huỷ ]  [ Đăng tin 50.000đ ]│
└───────────────────────────────────────────────────────────────┘
```

Quy tắc hiển thị:

- Chọn sẵn gói có `code === suggestedPackageCode`.
- `originalPrice` có → gạch ngang; `promoLabel` → nhãn; `promoTo` → "Ưu đãi đến dd/MM".
- `affordable === false` → hiện "Thiếu {price - balance}đ" + nút **Nạp thêm**; nút xác nhận đổi thành "Nạp thêm để đăng".
- Luôn hiện "+ N phút gọi" (`callMinutesGrant`) — đây là điểm nối với phỏng vấn online.

### 8.3 Xác nhận đăng

Tin đã có:

```http
PATCH /api/v1/employer/posts/2/status
{ "status": "ACTIVE", "postPackageCode": "POST_30D", "expectedPrice": 50000 }
```

Tạo mới và đăng ngay (body cũ + 2 trường):

```http
POST /api/v1/employer/posts
{ ...các trường tin như cũ..., "status": "ACTIVE", "postPackageCode": "POST_30D", "expectedPrice": 50000 }
```

- `200` → tin trả về có `paidUntil`. Toast: "Đã đăng tin · +120 phút phỏng vấn online". Gọi lại `GET /employer/wallet` để cập nhật số dư.
- Lỗi → `handlePaymentError` (§3). Thiếu tiền khi tạo mới: **tin chưa được tạo** (rollback) — giữ nguyên form, mở hộp nạp tiền.

Không gửi `postPackageCode` (FE cũ): server tự dùng Dùng thử nếu còn lượt, hết thì `POST_30D`.

### 8.4 Những thao tác KHÔNG tốn tiền

| Thao tác | Gọi | Ghi chú |
|---|---|---|
| Đóng tin | `PATCH status CLOSED` | Thời gian đã trả vẫn trôi |
| Mở lại tin còn hạn | `PATCH status ACTIVE` (không cần gói) | `needsPayment = false` |
| Sửa nội dung tin đang đăng | `PUT /employer/posts/{id}` như cũ | Không bao giờ trừ tiền |
| Đổi hạn nhận hồ sơ | `PUT` với `expireDate` | Không được vượt `paidUntil` → `400` |

### 8.5 Hiển thị trên danh sách "Tin của tôi"

| Trường | Hiển thị |
|---|---|
| `paidUntil` | "Hiển thị đến 27/11" — đỏ khi còn ≤ 3 ngày, kèm nút **Gia hạn** |
| `featured` | Nhãn "Nổi bật đến {featuredUntil}" |
| `status = ACTIVE` nhưng `paidUntil` đã qua | "Hết hạn" + nút **Gia hạn** |

---

## 9. Gia hạn tin

Mở từ nút "Gia hạn" (danh sách tin, email nhắc, mục "Cần chú ý").

1. `GET /employer/posts/{id}/publish-quote` → dùng `options` như §8.2, và `renewStartsAt`:
   - Tin còn hạn: `renewStartsAt = paidUntil` → "Kỳ mới từ 27/11 đến 27/12 (không mất ngày nào)".
   - Tin đã hết hạn: `renewStartsAt = now` → "Kỳ mới từ hôm nay đến …".
2. Xác nhận:

```http
POST /api/v1/employer/posts/2/renew
{ "packageCode": "POST_30D", "expectedPrice": 50000 }
```

→ `200`

```json
{ "data": {
  "postId": 2, "packageCode": "POST_30D", "chargedPrice": 50000, "callMinutesGranted": 120,
  "startsAt": "2026-11-27T05:54:31Z", "endsAt": "2026-12-27T05:54:31Z",
  "paidUntil": "2026-12-27T05:54:31Z", "balance": 290000
} }
```

Ghi chú: gia hạn tin `CLOSED` sẽ mở lại tin. Tin `DRAFT` chưa từng đăng → `400`, dùng "Đăng tin" thay vì gia hạn.

---

## 10. Tin nổi bật (NTD mua)

Nút "Đẩy nổi bật" trên tin `ACTIVE` còn hạn.

1. `GET /employer/posts/{id}/feature-quote`

```json
{ "data": {
  "postId": 2, "balance": 410000, "open": true,
  "paidUntil": "2026-11-27T05:54:31Z", "featuredUntil": "2026-11-11T05:54:31Z",
  "featuredStartsAt": "2026-11-11T05:54:31Z", "remainingPublicationDays": 29,
  "options": [
    { "code": "FEATURED_7D", "name": "Nổi bật 7 ngày", "durationDays": 7, "price": 50000, "originalPrice": 70000, "affordable": true },
    { "code": "FEATURED_14D", "name": "Nổi bật 14 ngày", "durationDays": 14, "price": 90000, "originalPrice": 130000, "affordable": true }
  ]
} }
```

- `open = false` → ẩn nút mua, ghi "Chỉ đẩy nổi bật được tin đang hiển thị".
- Hiển thị: "Nổi bật từ {featuredStartsAt} đến {featuredStartsAt + durationDays}".
- Gói có `durationDays` vượt phần còn lại (`featuredStartsAt + durationDays > paidUntil`) → làm mờ, ghi "Tin chỉ còn {remainingPublicationDays} ngày — [Gia hạn tin]".
- Ghi chú dưới hộp: *"Nếu tin bị đóng hoặc hết hạn trong thời gian nổi bật, thời gian nổi bật vẫn tiếp tục trôi."*

2. Xác nhận:

```http
POST /api/v1/employer/posts/2/feature
{ "packageCode": "FEATURED_7D", "expectedPrice": 50000 }
```

→ `200` `{ postId, packageCode, chargedPrice, startsAt, endsAt, featuredUntil, paidUntil, balance }`.

---

## 11. Tin nổi bật (trang công khai)

**Không đổi** `POST /api/v1/posts/search`. Thêm một lời gọi riêng cho khối nổi bật:

```http
POST /api/v1/posts/featured/search?limit=3
{ ...cùng body bộ lọc đang dùng cho /posts/search... }
```

→ `data` là **mảng** tin (không phân trang), mỗi tin có `featured: true`.

| Chỗ | Gọi | Hiển thị |
|---|---|---|
| Trang tìm kiếm, **chỉ trang 1** | `featured/search` (không `limit` → 3 tin), cùng bộ lọc | Khối "Việc làm nổi bật" phía trên danh sách. Không có tin → ẩn khối |
| Trang chủ | `featured/search?limit=8` với body `{}` | Mục "Việc làm nổi bật" |
| Mọi thẻ tin (tìm kiếm, trang chủ, chi tiết, trang công ty) | — | `featured === true` → nhãn **"Nổi bật"**, viền/nền nhấn |

Gợi ý: gọi `posts/search` và `featured/search` song song. Một tin nổi bật có thể xuất hiện cả trong khối nổi bật và trong danh sách thường — chấp nhận được (danh sách thường giữ nguyên thứ tự).

Thứ tự trong khối nổi bật xoay vòng mỗi giờ; không cần FE xử lý gì.

---

## 12. Hiệu quả tin

`GET /employer/posts/{id}/stats`

```json
{ "data": {
  "postId": 2, "featuredUntil": "2026-11-13T05:54:31Z",
  "days": [
    { "date": "2026-11-05", "featuredImpressions": 0,  "detailViews": 18, "applications": 1, "featured": false },
    { "date": "2026-11-06", "featuredImpressions": 240, "detailViews": 55, "applications": 2, "featured": true }
  ],
  "featuredAverage": { "days": 7, "featuredImpressions": 210.4, "detailViews": 52.1, "applications": 2.1 },
  "normalAverage":   { "days": 5, "featuredImpressions": 0.0,   "detailViews": 18.0, "applications": 0.5 }
} }
```

Hiển thị trong chi tiết tin (tab "Hiệu quả"):

- Biểu đồ cột theo ngày (`detailViews`, `applications`), tô nền các ngày `featured = true`.
- Hai thẻ so sánh: "Khi nổi bật: 52 lượt xem/ngày · 2,1 hồ sơ/ngày" vs "Bình thường: 18 · 0,5". `featuredAverage = null` → "Tin chưa từng nổi bật" + nút **Đẩy nổi bật**.

---

## 13. Phỏng vấn online & phút gọi

### 13.1 Phút đến từ đâu

Phút gọi **tặng kèm mỗi gói đăng tin** (Dùng thử 30 · 15 ngày 60 · 30 ngày 120 · 60 ngày 240). Mua thêm chỉ là phương án phụ. Công ty có sẵn trước khi bật tính năng được tặng 60 phút.

### 13.2 Form đặt lịch phỏng vấn (API cũ, không đổi)

Khi `type = ONLINE`, hiển thị dưới ô thời lượng:

```
Phút gọi khả dụng: 255 phút · Buổi này sẽ giữ 45 phút
```

(lấy `callMinutesAvailable` từ `GET /employer/wallet`). Phút được **giữ ngay khi tạo lịch** và trừ theo thời lượng gọi thật sau buổi.

### 13.3 Không đủ phút

`POST /employer/applications/{applicationId}/interviews` hoặc `PUT /employer/interviews/{id}` → `400`, `data = { requiredMinutes, availableMinutes }`.

> Khi **sửa** lịch tăng thời lượng, `requiredMinutes` là **phần cần giữ thêm** (VD đang giữ 45, đổi lên 60 → `requiredMinutes = 15`).

```
┌────────────────────────────────────────────────────┐
│ Không đủ phút gọi                                  │
│ Cần 45 phút, bạn còn 30 phút.                      │
│                                                    │
│ [ Mua thêm phút ]  [ Chuyển sang phỏng vấn trực tiếp ]│
│ Hoặc đăng / gia hạn tin để nhận thêm phút gọi.     │
└────────────────────────────────────────────────────┘
```

- "Mua thêm phút" → hộp mua phút (§13.4). Nếu ví không đủ tiền → nạp với `returnContext = { action: 'SCHEDULE_INTERVIEW', applicationId }`.
- "Chuyển sang trực tiếp" → đổi `type = ONSITE` trong form (cần địa điểm).

### 13.4 Mua thêm phút

```http
GET  /api/v1/employer/call-minutes/packages
POST /api/v1/employer/call-minutes/purchases   { "packageCode": "CALL_60M", "expectedPrice": 30000 }
```

→ `200`, `data` là `Wallet` mới. Lỗi thiếu tiền / đổi giá xử lý theo §3.

### 13.5 Trong phòng & sau buổi

- Ứng viên **không bao giờ** thấy gì về phút.
- Trong phòng, NTD có thể hiện "Còn khoảng {durationMinutes - phút đã gọi} phút đã giữ" (chỉ thông tin, không chặn).
- Sau buổi, xem phút đã trừ ở "Lịch sử phút": dòng `USAGE` có `description = "Buổi phỏng vấn #31: 43 phút"`, kèm `RELEASE` cho phần giữ dư.

---

## 14. Lịch sử ví / lịch sử phút

```http
POST /api/v1/employer/wallet/ledger/search        { "entryType": "SPEND", "from": "...", "to": "...", "page": 0, "size": 20 }
POST /api/v1/employer/call-minutes/ledger/search  { "page": 0, "size": 20 }
```

Mọi trường lọc tùy chọn. Ví dụ một trang lịch sử ví:

```json
{ "data": { "items": [
  { "id": 8, "entryType": "TOPUP", "amount": 100000, "balanceAfter": 360000, "refType": "PAYMENT_ORDER", "refId": 12,
    "description": "Nạp tiền đơn SH261028125434A8D3", "createdAt": "2026-10-28T05:54:35Z" },
  { "id": 7, "entryType": "SPEND", "amount": -30000, "balanceAfter": 260000, "refType": "CALL_MINUTE_PURCHASE", "refId": 1,
    "description": "Mua 60 phút gọi", "createdAt": "2026-10-28T05:54:33Z" }
], "page": 0, "size": 20, "totalItems": 8, "totalPages": 1, "first": true, "last": true } }
```

Bảng hiển thị: Thời gian · Loại (§16) · Nội dung (`description`) · Số tiền/phút (xanh nếu dương, đỏ nếu âm) · Số dư sau.

Lịch sử phút: dòng `RESERVE`/`RELEASE` chỉ đổi phút **đang giữ** (cột `reservedAfter`), không đổi số dư phút — hiển thị màu xám, "Giữ 45 phút cho buổi #31".

---

## 15. Admin

Tất cả dưới `/api/v1/admin/payments`. Cần quyền `payment_admin_read`; thao tác ghi cần thêm `payment_admin_catalog_manage` hoặc `payment_admin_wallet_adjust`. Có thể gửi header `X-Admin-Reason` như các API admin khác (ghi vào audit).

| Màn hình | API |
|---|---|
| **Gói** (3 tab: Nạp tiền · Đăng tin & nổi bật · Phút gọi) | `GET /packages` → `{ topup: [...], post: [...], callMinute: [...] }` (giá gốc cấu hình, không phải giá đang áp dụng) |
| Tạo / sửa gói nạp | `POST /packages/topup`, `PUT /packages/topup/{id}` `{ code, name, amount, bonusAmount, sortOrder, recommended, active }` |
| Tạo / sửa gói đăng tin, nổi bật | `POST /packages/post`, `PUT /packages/post/{id}` `{ code, name, serviceType, durationDays, originalPrice, price, promoLabel, promoFrom, promoTo, callMinutesGrant, maxUsesPerCompany, defaultPackage, sortOrder, active }` |
| Tạo / sửa gói phút | `POST /packages/call-minute`, `PUT /packages/call-minute/{id}` `{ code, name, minutes, bonusMinutes, originalPrice, price, promoLabel, promoFrom, promoTo, recommended, sortOrder, active }` |
| **Đơn nạp tiền** | `POST /orders/search` `{ status, gateway, code, companyId, from, to, reviewRequired }`; `GET /orders/{code}` (kèm `gatewayLogs` — hiển thị bảng log IPN/Return/QueryDR); nút "Kiểm tra lại với VNPay" → `POST /orders/{code}/requery` |
| **Ví công ty** | `POST /wallets/search` `{ companyId }`; `GET /wallets/{companyId}`; `POST /wallets/{companyId}/ledger/search`; `POST /wallets/{companyId}/call-minute-ledger/search` |
| Điều chỉnh ví | `POST /wallets/{companyId}/adjust` `{ amount: -20000, minutes: 30, reason: "Bù tin bị ẩn nhầm ngày 12/11" }` (lý do ≥ 10 ký tự, số có dấu) |
| **Phỏng vấn online** | `POST /call-billings/search` `{ status, companyId, shortfallOnly }`; nút "Quyết toán tay" → `POST /call-billings/{interviewId}/settle` |
| **Thống kê** | `GET /stats?from=...&to=...` — gắn nhãn **"Doanh thu sandbox mô phỏng"** |
| **Đối soát** | `GET /reconciliation` → `clean: true` thì hiện ✅, có mảng không rỗng thì liệt kê để kiểm tra |

Form gói — ràng buộc FE nên kiểm trước khi gửi:

- `price ≥ 0`; `originalPrice` để trống hoặc `≥ price`.
- `promoFrom` / `promoTo` phải cùng có hoặc cùng trống, `promoFrom < promoTo`.
- Gói đăng tin `defaultPackage = true` phải đang bán, có giá > 0, không giới hạn lượt. Mỗi loại (`POST_PUBLISH`, `POST_FEATURED`) có đúng 1 gói mặc định.
- Gói nổi bật: `callMinutesGrant = 0`.
- Gói nạp: `amount ≥ 10.000`.

---

## 16. Nhãn hiển thị (enum → tiếng Việt)

**Trạng thái đơn nạp (`status`)**

| Giá trị | Nhãn | Màu |
|---|---|---|
| `PENDING` | Đang chờ thanh toán (có `cancelRequestedAt` → "Đã yêu cầu huỷ") | vàng |
| `SUCCESS` | Thành công | xanh |
| `FAILED` | Thất bại | đỏ |
| `EXPIRED` | Hết hạn | xám |
| `REVIEW_REQUIRED` | Cần kiểm tra | cam |

**Lịch sử ví (`entryType`)**

| Giá trị | Nhãn |
|---|---|
| `TOPUP` | Nạp tiền |
| `TOPUP_BONUS` | Tiền tặng khi nạp |
| `SPEND` | Thanh toán dịch vụ (xem `refType`) |
| `REFUND` | Hoàn tiền |
| `ADJUST_PLUS` / `ADJUST_MINUS` | Điều chỉnh bởi quản trị viên (+/−) |

**Lịch sử phút (`entryType`)**

| Giá trị | Nhãn |
|---|---|
| `PACKAGE_GRANT` | Tặng kèm gói đăng tin |
| `GRANT` | Tặng |
| `PURCHASE` | Mua thêm phút |
| `RESERVE` | Giữ cho buổi phỏng vấn |
| `RELEASE` | Nhả phút đã giữ |
| `USAGE` | Đã dùng cho buổi phỏng vấn |
| `ADJUST_PLUS` / `ADJUST_MINUS` | Điều chỉnh bởi quản trị viên |

**`refType`** (gợi ý link): `PAYMENT_ORDER` → đơn nạp · `POST_PACKAGE_USAGE` → đăng/gia hạn tin · `POST_FEATURED_PERIOD` → nổi bật · `CALL_MINUTE_PURCHASE` → mua phút · `INTERVIEW_CALL_BILLING` → buổi phỏng vấn · `ADMIN` → quản trị viên.

**Trạng thái phút của buổi phỏng vấn (admin, `status`)**: `RESERVED` Đang giữ · `PENDING_SETTLEMENT` Chờ quyết toán · `SETTLED` Đã quyết toán · `RELEASED` Đã nhả (không gọi).

---

## 17. Checklist cho FE

**Route mới**
- [ ] `/employer/wallet` — Ví & dịch vụ (§4)
- [ ] `/employer/payment/result` — trang kết quả, poll đơn (§6) — **bắt buộc**, backend redirect về đây
- [ ] `/employer/payment/mock` — chỉ build dev/demo (§5.5)
- [ ] Admin: Gói, Đơn nạp, Ví công ty, Phỏng vấn online, Thống kê, Đối soát (§15)

**Sửa màn hình cũ**
- [ ] Nút "Đăng tin" → `publish-quote` → hộp chọn gói → gửi `postPackageCode` + `expectedPrice` (§8)
- [ ] Danh sách "Tin của tôi": hiện `paidUntil`, nhãn nổi bật, nút Gia hạn / Đẩy nổi bật (§8.5)
- [ ] Chi tiết tin NTD: tab "Hiệu quả" (§12)
- [ ] Form đặt lịch phỏng vấn ONLINE: hiện phút khả dụng, xử lý `requiredMinutes` (§13)
- [ ] Trang tìm kiếm (trang 1) + trang chủ: khối "Việc làm nổi bật" (§11)
- [ ] Mọi thẻ tin: nhãn "Nổi bật" khi `featured = true`

**Xử lý chung**
- [ ] Một hàm `handlePaymentError` dùng cho mọi nút mua (§3)
- [ ] Mọi nút mua gửi `expectedPrice` = `price` vừa hiển thị
- [ ] Nạp thêm từ giữa hành động luôn kèm `returnContext` (§7)
- [ ] Sau mỗi giao dịch thành công gọi lại `GET /employer/wallet`
- [ ] Định dạng tiền `vi-VN`, thời gian theo `Asia/Ho_Chi_Minh`
