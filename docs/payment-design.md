# Thanh toán — Đề xuất thiết kế (v0.2, 2026-10-27)

> ⚠️ **Hướng kinh doanh đã đổi (2026-10-28): gói VIP theo tháng cho công ty — xem [`vip-subscription-design.md`](vip-subscription-design.md).** Ví nạp tiền, gói đăng tin từng lần, mua nổi bật và mua phút lẻ trong file này **không còn áp dụng**; chỉ phần hạ tầng VNPay (tạo đơn, ký, IPN, QueryDR, MOCK, trang kết quả) còn giá trị.

> Trạng thái: **đã chốt hướng** — xem [Phụ lục](#phụ-lục--quyết-định-đã-chốt). Kế hoạch để code theo: [`payment-implementation-plan-v2.md`](payment-implementation-plan-v2.md).
>
> ⚠️ File này là **đề xuất ban đầu** (lý do chọn cổng/mô hình). Phần kỹ thuật ở §6.2 (trạng thái `CANCELLED`), §6.3 (unique `(ref_type, ref_id, entry_type)`), §7 và §8 đã được thay bằng plan v2 — khi khác nhau, **v2 thắng**.
>
> Cơ sở:
> - `SmartHire_YTuong_SoBo.docx` — in-scope: *"Thanh toán phí đăng tin trực tuyến (chỉ mô phỏng)"*.
> - `SmartHire_Dac_ta_8_luong...docx` mục 4.5 / 13 — *Job Boost, Gói tin nổi bật, Credit/Billing* để "giai đoạn sau", chỉ làm khi 8 luồng lõi chạy ổn.
> - Mono (`C:\Users\ADMIN\Desktop\Flexinn\Mono`) — module `core/payment`, `mobile/payment`, `admin/payment`.

---

## 1. Bài toán cần giải

| Góc nhìn | Vấn đề | Thanh toán giải quyết thế nào |
|---|---|---|
| Kinh doanh | Nền tảng không có nguồn thu; đăng tin miễn phí → tin rác, tin ảo nhiều | Thu phí đăng tin, bán gói tin nổi bật → có doanh thu + tạo "rào cản" lọc tin kém chất lượng |
| Nhà tuyển dụng | Tin chìm giữa hàng trăm tin khác | Mua *tin nổi bật* → ưu tiên hiển thị, gắn badge |
| Vận hành | Admin cần biết ai trả bao nhiêu, cho gì, khi nào | Lịch sử giao dịch + sổ cái (ledger) + dashboard doanh thu |
| Đồ án | Chứng minh xử lý được nghiệp vụ tiền tệ "thật" | Tích hợp cổng sandbox: redirect → IPN có chữ ký → đối soát |

Các vấn đề **kỹ thuật** mà luồng phải xử lý đúng (đây là phần "ăn điểm" khi bảo vệ):

1. **Không tin số tiền client gửi** — server tự tính giá từ gói/bảng giá và *snapshot* vào đơn (Mono: `quotePointPurchase`, comment *"Số gửi OnePay là tổng server tự tính, không phải số client gửi"*).
2. **Xác thực chữ ký** — mọi callback từ cổng phải verify HMAC trước khi làm gì khác (Mono: `verifySecureHash`).
3. **IPN bị gửi lặp** — cổng retry IPN nhiều lần; không được cộng tiền 2 lần (Mono: chụp `originalStatus` trước khi cập nhật). SmartHire nên làm chặt hơn: `UPDATE ... WHERE status = 'PENDING'` nguyên tử + unique key trên ledger.
4. **Mất IPN / user đóng tab** — job đối soát định kỳ hỏi lại cổng (QueryDR) cho đơn `PENDING` quá hạn (Mono: `getTransactionResultFromOnePay`, `syncTransactionStatus`).
5. **Return URL không phải nguồn sự thật** — trang kết quả chỉ hiển thị; trạng thái chỉ đổi bởi IPN hoặc QueryDR.
6. **Trừ tiền đồng thời** — 2 request tiêu credit cùng lúc không được làm số dư âm → `UPDATE wallet SET balance = balance - :x WHERE id = :id AND balance >= :x` (hoặc `PESSIMISTIC_WRITE`).
7. **Truy vết được** — sổ cái append-only, không xoá/sửa; sai thì bù bằng bút toán điều chỉnh có lý do (Mono: `PointLedgerEntry`, "không có cột isDeleted").
8. **Đổi giá không ảnh hưởng đơn cũ** — đơn lưu snapshot giá/credit tại thời điểm tạo.
9. **Tiền là số nguyên VND** — `BigDecimal`/`long`, không `double` (Mono: `Vnd.isWhole`).

---

## 2. Mono đang làm gì (tóm tắt để tham khảo)

| Thành phần Mono | Ý nghĩa | Áp dụng cho SmartHire |
|---|---|---|
| `PaymentTransaction` (`t_payment_transactions`) | 1 lần nạp tiền qua cổng: `transactionCode`, `amount`, `status`, `thirdPartyTransactionId`, `walletId/walletType`, snapshot `pointPackageId/basePoint/bonusPoint` | ✅ Lấy gần nguyên → `payment_orders` |
| Cổng **OnePay** (pay-ecom, HMAC-SHA256, `vpc_*`) + QueryDR | Redirect, IPN, hỏi lại trạng thái | 🔁 Đổi sang **VNPay sandbox** (OnePay cần hợp đồng merchant). Cấu trúc code giữ nguyên |
| `PersonalWallet.point` + `PointLedgerEntry` | Ví điểm + sổ cái append-only có `pointBefore/After`, `entryType`, `reason`, `createdByUserId` | ✅ Lấy → `wallets` + `wallet_ledger` (bỏ tách paid/bonus, expiry nếu chưa cần) |
| `PointPackage`, `FeaturedPostPackage`, `InterviewMinutePackage` | Gói nạp điểm; gói tin nổi bật (`durationDays`, `amount`); gói phút phỏng vấn | ✅ Gói credit + gói tin nổi bật. Phút phỏng vấn VideoSDK: tuỳ chọn |
| `PointServiceRateVersion` | Bảng giá dịch vụ có hiệu lực theo thời gian | 🔽 Giản lược thành `service_prices` |
| `PointConservationCheckJob`, `LedgerDailyRollup` | Job kiểm tra tổng ledger = số dư ví; rollup cho dashboard | ✅ Kiểm tra bảo toàn (nhỏ, ấn tượng khi demo). Rollup: không cần |
| Viettel e-invoice, VAT, voucher, promotion, payout, settlement import | Hoá đơn điện tử, rút tiền, đối soát file ngân hàng | ❌ Ngoài phạm vi đồ án |

---

## 3. Chọn cổng thanh toán

Đề tài ghi rõ **"chỉ mô phỏng"** → ưu tiên cổng có sandbox, không cần tiền thật, không cần đăng ký kinh doanh.

| Cổng | Sandbox | Ký | Ưu | Nhược |
|---|---|---|---|---|
| **VNPay** ⭐ | Có, đăng ký online tại sandbox.vnpayment.vn, cấp `TmnCode` + `HashSecret` ngay | HMAC-SHA512 | Phổ biến nhất ở VN; có thẻ test (NCB), trang chọn ngân hàng/QR thật; có IPN + QueryDR + Refund API; tài liệu nhiều | Không có SDK Java chính thức (tự ký — ~100 dòng) |
| MoMo | Có (test env, cần app MoMo test để quét QR) | HMAC-SHA256 | Ví phổ biến | Luồng test trên điện thoại phiền khi demo |
| ZaloPay | Có (app_id sandbox công khai) | HMAC-SHA256 | Tài liệu tốt | Ít dùng hơn |
| PayOS (Casso) | **Không** — chạy tiền thật qua VietQR, tài khoản cá nhân được | HMAC-SHA256, SDK `vn.payos:payos-java` | Quét QR bằng app ngân hàng bất kỳ, chuyển 2.000đ là demo được | Tiền thật; không đúng tinh thần "mô phỏng" |
| OnePay (Mono) | Có môi trường test MTF nhưng cần merchant cấp | HMAC-SHA256 | Code Mono có sẵn | Khó xin credential cho đồ án |
| Stripe | Test mode tốt | — | Chuẩn quốc tế | Không hỗ trợ merchant VN, VND hiển thị lạ |

**Đề xuất:** VNPay sandbox là cổng chính + một cổng `MOCK` nội bộ (trang "Thanh toán giả lập" tự gọi IPN có chữ ký) để dev/test local không cần internet. Thiết kế qua interface `PaymentGatewayClient` để thêm MoMo/PayOS sau chỉ là thêm 1 class.

---

## 4. Mô hình kinh doanh: ví credit hay trả theo lần?

| | A. Trả trực tiếp mỗi lần (pay-per-post) | B. Ví credit (như Mono) ⭐ |
|---|---|---|
| Cách dùng | Bấm "Đăng tin" → nhảy sang VNPay → quay về → tin active | Nạp gói credit qua VNPay 1 lần → tiêu credit cho đăng tin, tin nổi bật… tức thì |
| Code | Ít hơn: không có ví/ledger | Thêm `wallets`, `wallet_ledger` |
| Mở rộng | Mỗi dịch vụ mới phải gắn luồng cổng riêng | Dịch vụ mới chỉ là 1 dòng giá + 1 lệnh `spend()` |
| Demo/bảo vệ | Đơn giản | Thể hiện được thiết kế sổ cái, idempotency, chống trừ âm, đối soát |
| Giống thực tế | Ít | TopCV, VietnamWorks, Mono đều bán gói/credit |

**Đề xuất B**, ví gắn với **Company** (Company có 1 `owner`; sau này thêm thành viên HR vẫn dùng chung ví). Quy đổi đơn giản: **1 credit = 1.000đ**.

---

## 5. Tính năng đề xuất theo giai đoạn

### Giai đoạn 1 — MVP (đủ cho mục "thanh toán phí đăng tin" trong đề tài)

**Nhà tuyển dụng**
1. Xem bảng gói credit (VD: 100k → 100 credit; 500k → 550 credit; 1tr → 1.200 credit).
2. Mua gói → tạo đơn → redirect VNPay sandbox → thanh toán thẻ test → quay về trang kết quả (FE poll trạng thái đơn).
3. Xem số dư ví + lịch sử giao dịch (nạp/tiêu/điều chỉnh) + lịch sử đơn thanh toán.
4. **Đăng tin tốn phí**: khi chuyển tin `DRAFT → ACTIVE`, trừ credit theo thời hạn (VD 30 ngày = 50 credit), đặt `activeDate/expireDate`. Thiếu credit → lỗi `WALLET_INSUFFICIENT_BALANCE` kèm số cần nạp.
5. Huỷ đơn đang chờ.
6. (Khuyến nghị) **Hạn mức miễn phí**: mỗi công ty N tin miễn phí đầu tiên — để demo luồng tuyển dụng lõi không bị chặn bởi thanh toán.

**Hệ thống**
7. IPN VNPay: verify chữ ký → kiểm số tiền → cập nhật đơn nguyên tử → cộng ví + ghi ledger trong cùng transaction → trả `RspCode` đúng chuẩn VNPay.
8. Job đối soát mỗi 5 phút: đơn `PENDING` > 15 phút → QueryDR; quá `expires_at` → `EXPIRED`.
9. Email/notification "Thanh toán thành công" (đã có module mail + template).
10. Lưu log IPN thô (`payment_webhook_logs`) để debug và show khi bảo vệ.

**Admin**
11. CRUD gói credit, bảng giá dịch vụ (bật/tắt, thứ tự, gói "khuyên dùng").
12. Danh sách đơn thanh toán (lọc theo trạng thái, công ty, thời gian), chi tiết + nút "Kiểm tra lại với VNPay".
13. Xem ví + ledger của một công ty; **điều chỉnh credit thủ công** (bắt buộc lý do, ghi `AdminAuditEvent` — module audit đã có).
14. Thống kê doanh thu: tổng theo ngày/tháng, theo gói, số đơn thành công/thất bại.

### Giai đoạn 2 — Tăng trưởng (nếu còn thời gian)

15. **Tin nổi bật / Job Boost**: mua gói 3/7/14 ngày bằng credit → `employer_posts.featured_until`; tìm kiếm public sắp `featured_until > now` lên đầu + badge "Nổi bật"; evict cache `publicPostSearch`. Mua tiếp thì cộng dồn từ `max(now, featured_until)`.
16. **Quota AI screening**: mỗi tin có X lượt chấm AI miễn phí, vượt thì tốn credit (gắn với lý do thật: gọi LLM tốn chi phí).
17. **Phút phỏng vấn online VideoSDK** tính credit (Mono: `InterviewMinutePackage`, `CONSUMPTION_INTERVIEW`) — VideoSDK tính phí theo phút nên có căn cứ.
18. **Biên nhận PDF** gửi email (không phải hoá đơn điện tử).
19. **Kiểm tra bảo toàn** (job đêm): `wallets.balance == SUM(wallet_ledger.amount)` cho mọi ví; lệch → cảnh báo admin (Mono: `PointConservationCheckJob`).
20. Hoàn credit khi admin gỡ tin vi phạm trong N giờ đầu (bút toán `REFUND`).

### Không làm
Hoá đơn điện tử Viettel, VAT, voucher/promotion, rút tiền (payout), subscription tự gia hạn, hoàn tiền thật về thẻ, đối soát file ngân hàng.

---

## 6. Luồng chính

### 6.1 Nạp credit qua VNPay

```mermaid
sequenceDiagram
    autonumber
    participant FE as Web (HR)
    participant API as SmartHire API
    participant DB as PostgreSQL
    participant VNP as VNPay sandbox

    FE->>API: POST /payment/orders {packageId}
    API->>DB: Lấy gói (giá, credit) → INSERT payment_orders(PENDING, snapshot, expires_at=+15')
    API-->>FE: {orderCode, paymentUrl}
    FE->>VNP: redirect paymentUrl (đã ký HMAC-SHA512)
    Note over FE,VNP: HR nhập thẻ test NCB, OTP
    par Server-to-server
        VNP->>API: GET /payment/vnpay/ipn?vnp_...&vnp_SecureHash
        API->>API: verify chữ ký, kiểm amount
        API->>DB: UPDATE payment_orders SET status=SUCCESS WHERE code=? AND status='PENDING'
        alt 1 dòng được cập nhật
            API->>DB: UPDATE wallets balance += credits; INSERT wallet_ledger(TOPUP)
        else 0 dòng (IPN lặp)
            API->>API: bỏ qua, không cộng lần 2
        end
        API-->>VNP: {"RspCode":"00","Message":"Confirm Success"}
    and Trình duyệt
        VNP->>API: GET /payment/vnpay/return?vnp_...
        API-->>FE: 302 → /payment/result?code=...
        FE->>API: GET /payment/orders/{code} (poll 2s, tối đa ~30s)
    end
    Note over API,VNP: Mất IPN → job đối soát gọi QueryDR (vnp_Command=querydr)
```

### 6.2 Trạng thái đơn

```
PENDING ──IPN/QueryDR thành công──▶ SUCCESS
   │ ──IPN/QueryDR thất bại (vnp_ResponseCode≠00, 24 = user huỷ)──▶ FAILED
   │ ──HR huỷ──▶ CANCELLED
   └ ──quá expires_at, QueryDR không thấy giao dịch──▶ EXPIRED
```
Chỉ `PENDING` được chuyển trạng thái; mọi trạng thái khác là cuối.

### 6.3 Tiêu credit (đăng tin / tin nổi bật)

Một `@Transactional`:
1. Lấy giá từ `service_prices` (server, không nhận từ client).
2. `UPDATE wallets SET balance = balance - :cost, version = version + 1 WHERE company_id = :c AND balance >= :cost` → 0 dòng = không đủ credit.
3. `INSERT wallet_ledger(SPEND, -cost, balance_after, ref_type='POST_PUBLISH', ref_id=postId)`.
4. Cập nhật tin (`status=ACTIVE`, `expireDate` / `featured_until`).

Unique `(ref_type, ref_id, entry_type)` trên ledger chặn double-submit cho cùng một hành động.

### 6.4 Bảng mã trả về IPN VNPay

| Tình huống | RspCode |
|---|---|
| Thành công / đã xử lý thành công | `00` |
| Không tìm thấy đơn | `01` |
| Đơn đã ở trạng thái cuối (IPN lặp) | `02` |
| Số tiền không khớp | `04` |
| Sai chữ ký | `97` |
| Lỗi khác | `99` |

---

## 7. Mô hình dữ liệu (Liquibase)

```text
payment_packages     id, code (uniq), name, price_vnd, credits, bonus_credits, description,
                     sort_order, recommended, active, + audit/soft-delete

service_prices       id, service_type (POST_PUBLISH | POST_FEATURED | AI_SCREENING | INTERVIEW_MINUTE),
                     code (uniq, VD POST_PUBLISH_30D), duration_days, credits, active

wallets              id, company_id (uniq), balance (bigint ≥ 0, CHECK), version, created_at, updated_at

payment_orders       id, code (uniq, VD SH20261025XXXXXX), company_id, created_by_user_id,
                     package_id, package_snapshot (jsonb: tên/giá/credit lúc mua),
                     amount_vnd, credits, gateway (VNPAY|MOCK), status,
                     gateway_txn_no, bank_code, card_type, response_code, pay_date,
                     expires_at, paid_at, last_queried_at, note, created_at, updated_at

wallet_ledger        id, wallet_id, entry_type (TOPUP|SPEND|REFUND|ADJUST_PLUS|ADJUST_MINUS|BONUS),
                     amount (± credit), balance_after, ref_type, ref_id, reason,
                     created_by_user_id, created_at
                     -- append-only: không soft-delete, không update
                     -- UNIQUE (ref_type, ref_id, entry_type)

payment_webhook_logs id, gateway, order_code, query_string/raw_payload, signature_valid,
                     result_code, processed_at

employer_posts       + featured_until (timestamptz, null)    -- giai đoạn 2
```

Package Java đề xuất (theo cấu trúc hiện tại `org.backend.<module>`):
`org.backend.payment` → `controller`, `dto`, `entity`, `enums`, `repository`, `service`, `gateway` (`PaymentGatewayClient`, `VnPayClient`, `MockGatewayClient`, `VnPayProperties`), `job` (`PaymentReconcileJob`), `permissions`.

---

## 8. API đề xuất

**Nhà tuyển dụng** (`/api/v1/employer/...`, cần company đã VERIFIED)

| Method | Path | Mô tả |
|---|---|---|
| GET | `/payment/packages` | Gói credit đang bán |
| GET | `/payment/service-prices` | Giá đăng tin / nổi bật |
| POST | `/payment/orders` | `{packageId, gateway?, bankCode?}` → `{orderCode, paymentUrl, expiresAt}` |
| GET | `/payment/orders` | Lịch sử đơn (phân trang, lọc trạng thái) |
| GET | `/payment/orders/{code}` | Chi tiết — FE poll ở trang kết quả |
| POST | `/payment/orders/{code}/cancel` | Huỷ đơn PENDING |
| GET | `/wallet` | Số dư |
| GET | `/wallet/ledger` | Lịch sử biến động |
| POST | `/posts/{id}/publish` *(hoặc gộp vào cập nhật status hiện có)* | Trừ credit + active tin |
| POST | `/posts/{id}/feature` | `{priceCode}` — GĐ2 |

**Cổng thanh toán** (public, permitAll trong SecurityConfig)

| Method | Path | Mô tả |
|---|---|---|
| GET | `/api/v1/payment/vnpay/ipn` | VNPay gọi server-to-server |
| GET | `/api/v1/payment/vnpay/return` | Redirect 302 về FE `/payment/result?code=` |
| POST | `/api/v1/payment/mock/{code}/complete` | Chỉ bật ở profile dev |

**Admin** (`/api/v1/admin/...`, permission `PAYMENT_*`)

CRUD `payment-packages`, `service-prices`; `GET payment-orders` (lọc), `POST payment-orders/{code}/requery`; `GET wallets`, `GET wallets/{companyId}/ledger`, `POST wallets/{companyId}/adjust {amount, reason}` (audit); `GET payment-stats?from&to&groupBy=day|package`.

---

## 9. Công nghệ & thư viện

| Nhu cầu | Dùng | Ghi chú |
|---|---|---|
| Ký / verify VNPay | `javax.crypto.Mac` (`HmacSHA512`) + `URLEncoder` (US-ASCII), sort tham số `TreeMap` | Không cần thư viện; Mono tự ký OnePay cùng cách. Viết unit test với vector mẫu từ tài liệu VNPay |
| Gọi QueryDR / Refund | Spring `RestClient` (có sẵn Boot 3.5) | Timeout 10s |
| Cấu hình | `@ConfigurationProperties("app.payment.vnpay")`: `tmn-code`, `hash-secret`, `pay-url`, `api-url`, `return-url`, `ipn-url`, `expire-minutes` | Secret qua `.env` như JWT |
| Bảng & migration | Liquibase (đã có) | `CHECK (balance >= 0)` ở DB làm chốt chặn cuối |
| Chống trừ âm | Atomic conditional UPDATE / `@Lock(PESSIMISTIC_WRITE)` | Không cần Redis lock |
| Job đối soát | `@Scheduled` (đã `@EnableScheduling`, có `InterviewScheduler` làm mẫu) | Nếu chạy nhiều instance: thêm `net.javacrumbs.shedlock` |
| Email | `spring-boot-starter-mail` + `templates/mail` (đã có) | |
| Biên nhận PDF (GĐ2) | `com.openhtmltopdf:openhtmltopdf-pdfbox` | HTML → PDF |
| Test IPN khi chạy local | `cloudflared tunnel` / `ngrok`, hoặc deploy lên `web.phhjob.click` | VNPay cần URL public để gọi IPN; khai báo IPN URL trong merchant portal sandbox |
| Test | JUnit + Mockito; test ký/verify, IPN lặp, IPN sai tiền, trừ đồng thời (2 thread) | |
| (Tuỳ chọn) PayOS | `vn.payos:payos-java` | Nếu muốn thêm QR thật |

---

## 10. Câu hỏi cần chốt

1. **Cổng**: VNPay sandbox (+ MOCK) — hay thêm PayOS để demo QR thật?
2. **Mô hình**: ví credit (B) — hay trả trực tiếp mỗi tin (A)?
3. **Phạm vi GĐ1**: chỉ phí đăng tin — hay làm luôn tin nổi bật?
4. **Miễn phí**: cho mỗi công ty N tin miễn phí? N = ?
5. **Đơn giá** credit / gói / giá đăng tin 30 ngày (để seed dữ liệu).
6. Luồng duyệt tin: spec có `PENDING_APPROVAL → PUBLISHED`, code hiện chỉ có `DRAFT/ACTIVE/CLOSED/EXPIRED`. Nếu thêm duyệt thì trừ credit lúc gửi duyệt và hoàn khi bị từ chối?

## Phụ lục — Quyết định đã chốt

2026-10-27 — người dùng chốt làm theo đề xuất. Kế hoạch triển khai: [`payment-implementation-plan.md`](payment-implementation-plan.md).

| # | Câu hỏi (mục 10) | Chốt |
|---|---|---|
| 1 | Cổng | VNPay sandbox + cổng MOCK nội bộ (dev / dự phòng demo). PayOS để GĐ2 nếu cần |
| 2 | Mô hình | Ví credit gắn Company, 1 credit = 1.000đ |
| 3 | Phạm vi GĐ1 | Nạp credit + phí đăng tin. Tin nổi bật → GĐ2 |
| 4 | Miễn phí | 2 lượt đăng tin miễn phí / công ty (gói 30 ngày), cấu hình được |
| 5 | Đơn giá (seed) | Gói 100k→100 · 500k→500+50 · 1tr→1.000+200; đăng tin 15/30/60 ngày = 30/50/90 credit |
| 6 | Duyệt tin | Không thêm bước duyệt trước. Thu phí khi tin chuyển `ACTIVE` mà hết thời gian đã trả (`paid_until`); hoàn credit khi admin `REJECTED` → GĐ2 |

*Mục 4–6 là giá trị mặc định do Claude đề xuất trong plan, đổi được qua config/admin.*

**Cập nhật 2026-10-27 (plan v2.2) — thay mục 2, 4, 5:** bỏ đơn vị credit; **ví tính bằng tiền đồng** + **gói đăng tin ưu đãi** chọn lúc đăng (Dùng thử 0đ ×2/công ty, 15 ngày 30.000đ, 30 ngày 50.000đ mặc định, 60 ngày 90.000đ; có giá gốc gạch ngang và ưu đãi có thời hạn). Gói nạp có thể tặng tiền (ghi `TOPUP_BONUS`, không tính doanh thu). Chi tiết: plan v2 §2.5.
