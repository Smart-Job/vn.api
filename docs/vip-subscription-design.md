# Gói VIP cho công ty — Thiết kế (v1.0, 2026-10-28 — đã triển khai)

> **Thay thế hướng cũ** (ví nạp tiền + mua gói đăng tin từng lần + mua nổi bật + mua phút lẻ) trong
> `payment-design.md`, `payment-implementation-plan(-v2).md`, `payment-feature-flows.md`, `payment-api.md` (`payment-fe-integration.md` đã viết lại cho gói VIP ngày 2026-10-31).
> Những file đó chỉ còn giá trị tham khảo cho phần **hạ tầng VNPay** (tạo đơn, ký, IPN, QueryDR, MOCK, trang kết quả) — phần này giữ nguyên.
>
> **Trạng thái:** đã code xong theo bản chốt (FREE 30 phút PV/tháng, không tặng thử VIP, giảm 0/5/10/20%, Siêu VIP không
> giới hạn tin / nổi bật / phút). Tích hợp FE: [`payment-fe-integration.md`](payment-fe-integration.md). Migration `0036-vip-subscriptions.yaml`.
>
> Quyết định của nhóm (2026-10-28):
> 1. Hạn mức "bao nhiêu bài / tháng" = **số lượt đăng tin mới trong mỗi chu kỳ tháng**; đóng/mở lại tin đang chạy không tốn lượt.
> 2. Công ty **trả thẳng gói qua VNPay**, chọn số tháng; **bỏ ví nạp tiền**.
> 3. Nâng cấp giữa kỳ: **bù trừ giá trị phần còn lại** của gói cũ vào giá gói mới; gói mới bắt đầu ngay.
> 4. Gói mở khoá: **tin nổi bật / tháng**, **phút phỏng vấn online / tháng**, **thời hạn hiển thị tin dài hơn**, **nhãn & ưu tiên hiển thị**.

---

## 1. Các gói (dữ liệu seed — admin sửa được)

| | **Miễn phí** (`FREE`) | **VIP** (`VIP`) | **Siêu VIP** (`SUPER_VIP`) |
|---|---|---|---|
| Giá / tháng | 0đ | **299.000đ** | **699.000đ** |
| Tin đăng mới / chu kỳ | 3 | 20 | **Không giới hạn** |
| Thời hạn hiển thị mỗi tin | 15 ngày | 30 ngày | 60 ngày |
| Lượt đẩy nổi bật / chu kỳ (mỗi lượt 7 ngày) | 0 | 3 | **Không giới hạn** |
| Phút phỏng vấn online / chu kỳ | 30 | 300 | **Không giới hạn** |
| Nhãn trên công ty & tin | — | "Nhà tuyển dụng VIP" | "Nhà tuyển dụng Siêu VIP" |
| Ưu tiên trong danh sách tìm kiếm | thường | ưu tiên | ưu tiên cao nhất |

**Mua nhiều tháng giảm giá:** 1 tháng 0% · 3 tháng 5% · 6 tháng 10% · 12 tháng 20%.
Ví dụ VIP 6 tháng = 299.000 × 6 × 0,9 = **1.614.600đ**.

> Số liệu trên đã chốt. Mọi con số nằm trong bảng `subscription_plans` / `billing_periods`, đổi bằng màn admin, không sửa code.
> "Không giới hạn" lưu là `NULL`.

---

## 2. Khái niệm

| Khái niệm | Ý nghĩa |
|---|---|
| **Gói đang dùng** | Mỗi công ty luôn có đúng 1 gói hiệu lực. Không mua gì / hết hạn → `FREE` |
| **Đăng ký (subscription)** | Một lần mua gói trả phí: gói, số tháng, `startsAt` → `endsAt`, số tiền đã trả |
| **Chu kỳ** | Khoảng 1 tháng dùng để đếm hạn mức. Gói trả phí: tính từ `startsAt` của đăng ký (01/11 → 01/12 → 01/01…). `FREE`: theo tháng dương lịch (giờ Việt Nam) |
| **Lượt dùng** | Mỗi lần dùng quyền lợi ghi 1 dòng: đăng tin mới (1 lượt), đẩy nổi bật (1 lượt), phút gọi (N phút). Đã dùng trong chu kỳ = tổng các dòng có thời điểm nằm trong chu kỳ |

---

## 3. Luồng nghiệp vụ

### 3.1 Mua / gia hạn / nâng cấp gói

```mermaid
flowchart TD
    A[NTD mở trang "Gói dịch vụ"] --> B[Chọn gói + số tháng]
    B --> C{Đang có gói trả phí?}
    C -- Không / FREE --> D[Giá = giá tháng × số tháng × (1 - giảm giá)]
    C -- Cùng gói --> E[Gia hạn: kỳ mới nối tiếp từ endsAt hiện tại, giá như D]
    C -- Gói cao hơn --> F[Nâng cấp: giá D trừ giá trị còn lại của gói cũ, bắt đầu ngay]
    C -- Gói thấp hơn --> G[Không cho mua giữa kỳ — chờ hết hạn rồi mua]
    D & E & F --> H[Tạo đơn VNPay → thanh toán]
    H --> I[IPN / QueryDR / Return* xác nhận SUCCESS]
    I --> J[Kích hoạt đăng ký: chu kỳ mới, hạn mức mới]
```

\* Return chỉ khi bật `VNPAY_CONFIRM_FROM_RETURN` (local).

**Giá trị còn lại khi nâng cấp** (tính theo số tiền thực đã trả, không theo giá niêm yết):

```
creditRemaining = amountPaid × (endsAt − now) / (endsAt − startsAt)      (làm tròn xuống 1.000đ)
giá phải trả    = max(giá gói mới cho số tháng đã chọn − creditRemaining, 10.000đ)
```

Ví dụ: đã trả VIP 1 tháng 299.000đ, dùng 10/30 ngày, nâng lên Siêu VIP 1 tháng 699.000đ →
còn lại 299.000 × 20/30 = 199.333 → **199.000đ**; trả **500.000đ**; Siêu VIP chạy 30 ngày kể từ lúc thanh toán; đăng ký VIP cũ chuyển `REPLACED`.

**Giá chốt ở server lúc tạo đơn** (snapshot vào đơn: gói, số tháng, giá niêm yết, giảm giá, bù trừ, số phải trả). Thanh toán xong mà gói hiện tại đã đổi (VD vừa có đơn khác kích hoạt) → vẫn kích hoạt theo snapshot, phần bù trừ không tính lại; ghi chú cho admin.

### 3.2 Hết hạn

- Không tự gia hạn (VNPay sandbox không có thanh toán định kỳ). Job gửi email **trước 3 ngày** và **khi hết hạn**.
- Hết hạn → về `FREE`. Tin đang hiển thị **vẫn chạy tới hết thời hạn hiển thị của nó**; tin đăng mới tính theo hạn mức `FREE`.

### 3.3 Đăng tin (dùng hạn mức)

| Thao tác | Tốn lượt? |
|---|---|
| Nháp → đang đăng (lần đầu hoặc sau khi hết thời hạn hiển thị) | **1 lượt** tin mới; tin hiển thị đúng `postVisibleDays` của gói hiện tại |
| Đóng rồi mở lại khi còn thời hạn hiển thị | Không |
| Sửa nội dung tin đang đăng | Không |
| "Đăng lại" tin đã hết thời hạn hiển thị | 1 lượt (như đăng mới) |
| Hết lượt | `400 SUBSCRIPTION_QUOTA_EXCEEDED`, `data = { feature: "POST_PUBLISH", limit, used, resetAt, upgradeSuggested }` → FE hiện "Nâng cấp gói" |

Giữ nguyên contract POST/PUT/PATCH tin như đã làm. Bỏ `postPackageCode` / `expectedPrice` (không còn gói đăng tin).

### 3.4 Đẩy nổi bật

- `POST /employer/posts/{id}/feature` (không body): tốn **1 lượt nổi bật**, tin nổi bật **7 ngày** (`featuredDays` của gói), không vượt thời hạn hiển thị của tin.
- Khối "Việc làm nổi bật", nhãn "Nổi bật", xoay vòng theo giờ, thống kê hiệu quả: **giữ nguyên** như đã làm.

### 3.5 Phỏng vấn online

- Cơ chế giữ phút khi đặt lịch ONLINE và quyết toán theo thời lượng gọi thật **giữ nguyên**, chỉ đổi nguồn phút: thay vì số dư phút trong ví, dùng **hạn mức phút của chu kỳ**.
- Khả dụng = hạn mức chu kỳ − phút đã dùng trong chu kỳ − phút đang giữ cho các buổi chưa quyết toán. Gói không giới hạn → không chặn, vẫn ghi lượt dùng để thống kê.
- Thiếu phút → `400 SUBSCRIPTION_QUOTA_EXCEEDED` với `feature: "INTERVIEW_MINUTES"` → "Nâng cấp gói" hoặc chuyển phỏng vấn trực tiếp.

### 3.6 Nhãn & ưu tiên hiển thị

- `EmployerPostResponse` và thông tin công ty thêm `planCode`, `planBadge` (gói tại thời điểm đăng tin cho tin; gói hiện tại cho công ty).
- Mỗi tin lưu `listing_priority` lúc đăng (FREE 0 · VIP 1 · Siêu VIP 2). `POST /api/v1/posts/search` sắp xếp **`listing_priority` giảm dần rồi `activeDate` giảm dần** — contract không đổi, chỉ đổi thứ tự.

---

## 4. Dữ liệu

### 4.1 Bảng mới

| Bảng | Cột chính |
|---|---|
| `subscription_plans` | `code` (uniq), `name`, `monthly_price`, `post_quota`, `featured_quota`, `featured_days`, `interview_minutes`, `post_visible_days`, `listing_priority`, `badge_label`, `sort_order`, `active` — `NULL` ở các cột quota = không giới hạn. Seed `FREE`, `VIP`, `SUPER_VIP` |
| `billing_periods` | `months` (uniq: 1/3/6/12), `discount_percent`, `active` |
| `company_subscriptions` | `company_id`, `plan_id`, snapshot (`plan_code`, `plan_name`, các quota, `post_visible_days`, `listing_priority`), `months`, `starts_at`, `ends_at`, `status` (`ACTIVE` / `EXPIRED` / `REPLACED`), `payment_order_id`, `amount_paid`, `credit_applied`, `replaced_by_id`, `expiring_notified_at` — unique **1 `ACTIVE`/công ty** |
| `subscription_usages` | `company_id`, `subscription_id` (null với FREE), `feature` (`POST_PUBLISH` / `FEATURED` / `INTERVIEW_MINUTES`), `quantity`, `ref_type`, `ref_id`, `used_at` — append-only; unique `(feature, ref_type, ref_id)` cho đăng tin / nổi bật để không trừ 2 lần |

### 4.2 Sửa bảng đã có (migration `0036`, vì `0034`/`0035` đã chạy trên DB)

| Bảng | Thay đổi |
|---|---|
| `payment_orders` | Thêm `plan_id`, `plan_code`, `plan_name`, `months`, `list_amount`, `discount_amount`, `credit_amount`, `purchase_type` (`NEW` / `RENEW` / `UPGRADE`), `replaces_subscription_id`. `amount_vnd` = số phải trả. Bỏ `wallet_id`, `bonus_amount`, `topup_package_*` |
| `employer_posts` | Thêm `listing_priority`, `plan_code`. Giữ `paid_until` (đổi nghĩa: hết thời hạn hiển thị), `featured_until` |
| `interview_call_billings` | Bỏ `wallet_id`; quyết toán ghi `subscription_usages` |
| `post_featured_periods` | Bỏ `wallet_id`, `package_*`, `charged_price`; thêm `usage_id` |
| `post_package_usages` | **Đổi thành** lịch sử kỳ hiển thị của tin: bỏ giá/gói/ví, thêm `plan_code`, `usage_id` (hoặc drop và tạo `post_publications`) |

### 4.3 Bỏ hẳn

`wallets`, `wallet_ledger_entries`, `call_minute_ledger_entries`, `topup_packages`, `post_packages`, `call_minute_packages`, `call_minute_purchases`, cùng code: `WalletService`, `WalletQueryService`, `CallMinuteService`, `TopupBonus`, `PackagePricing` (giá ưu đãi chuyển thành `billing_periods`), API `/wallet`, `/payments/topup-*`, `/post-packages`, `/call-minutes/*`, `renew` theo gói, `publish-quote` dạng gói.

### 4.4 Giữ nguyên

VNPay (`VnPayClient`, `VnPaySigner`, `VnPayResultInterpreter`, `VnPayTrust`), `PaymentResultProcessor` (đổi hành động khi `SUCCESS`: kích hoạt đăng ký thay vì cộng ví), `PaymentReconcileService` + job, `GatewayLogService`, IPN / Return / `confirm-from-return`, MOCK, trang kết quả FE, khối nổi bật công khai, thống kê hiệu quả tin, giữ / quyết toán phút phỏng vấn.

---

## 5. API

### NTD (`/api/v1/employer`, `hasRole('EMPLOYER')`)

| Method | Path | Ghi chú |
|---|---|---|
| GET | `/subscription/plans` | Các gói + giá theo từng số tháng (đã trừ giảm giá) + gói nào là hiện tại |
| GET | `/subscription` | Gói hiện tại, `startsAt`/`endsAt`, chu kỳ hiện tại, hạn mức đã dùng / còn lại từng tính năng |
| GET | `/subscription/quote?planCode=VIP&months=6` | Báo giá: loại mua (`NEW`/`RENEW`/`UPGRADE`), giá niêm yết, giảm giá, bù trừ, phải trả, `startsAt`/`endsAt` dự kiến |
| POST | `/subscription/orders` | `{planCode, months, expectedAmount, gateway?, bankCode?, returnContext?}` → đơn + `paymentUrl` |
| GET / POST | `/payments/orders/{code}`, `/payments/orders/search`, `/payments/orders/{code}/cancel` | Giữ như cũ |
| GET | `/subscription/history` | Các lần mua gói |
| POST | `/posts/{id}/feature` | Dùng 1 lượt nổi bật |
| GET | `/posts/{id}/stats` | Giữ |

### Public

`POST /api/v1/posts/search` (thêm sắp xếp ưu tiên), `POST /api/v1/posts/featured/search` (giữ).

### Admin (`/api/v1/admin/subscriptions`)

CRUD gói & `billing_periods`; danh sách đăng ký (lọc gói / trạng thái / sắp hết hạn); tặng / gia hạn tay có lý do + audit; đơn thanh toán + log VNPay + requery (giữ); thống kê doanh thu theo gói, số công ty theo gói, tỉ lệ dùng hạn mức.

---

## 6. Ví dụ: Công ty ABC

| Ngày | Việc | Gói | Tin đăng (dùng/hạn mức) | Nổi bật | Phút PV |
|---|---|---|---|---|---|
| 01/11 | Xác minh công ty | FREE | 0/3 | 0/0 | 0/30 |
| 02/11 | Đăng 3 tin | FREE | 3/3 | — | — |
| 05/11 | Đăng tin thứ 4 → hết lượt → **mua VIP 1 tháng** 299.000đ | VIP 05/11→05/12 | 0/20 → 1/20 | 0/3 | 0/300 |
| 06/11 | Đẩy nổi bật tin "Java Dev" | VIP | 1/20 | 1/3 | — |
| 10/11 | 2 buổi PV online 45 phút | VIP | — | — | giữ 90 |
| 15/11 | **Nâng Siêu VIP 1 tháng**: còn lại 299.000 × 20/30 = 199.000 → trả 500.000đ | Siêu VIP 15/11→15/12 | ∞ | ∞ | ∞ |
| 12/12 | Email "Gói sắp hết hạn" | Siêu VIP | | | |
| 15/12 | Hết hạn, không gia hạn | FREE (chu kỳ tháng 12) | 0/3 | 0/0 | 0/30 |

---

## 7. Kế hoạch làm (sau khi chốt bảng gói)

| Bước | Việc | Ước lượng |
|---|---|---|
| 1 | Migration `0036`: bảng mới, sửa / bỏ bảng cũ, seed gói + kỳ hạn | 0,5 ngày |
| 2 | `SubscriptionService`: gói hiện tại, chu kỳ, hạn mức, báo giá (mới / gia hạn / nâng cấp + bù trừ), kích hoạt khi thanh toán thành công | 1 ngày |
| 3 | Nối hạn mức vào đăng tin, nổi bật, phút phỏng vấn; `listing_priority` + nhãn; sắp xếp tìm kiếm | 1 ngày |
| 4 | Đơn thanh toán theo gói (giữ VNPay / MOCK / IPN / QueryDR), xoá code ví & gói cũ | 0,5 ngày |
| 5 | Admin gói / đăng ký / thống kê; email sắp hết hạn | 1 ngày |
| 6 | Test (báo giá nâng cấp, chu kỳ, hạn mức, đồng thời), E2E, cập nhật trang test + tài liệu FE | 1 ngày |

**Tổng ~5 ngày công.** Tài liệu cũ sẽ được đánh dấu "đã thay thế".

---

## 8. Đã chốt (2026-10-28)

1. Giá và hạn mức như bảng §1; Siêu VIP không giới hạn tin, nổi bật và phút phỏng vấn.
2. FREE có 30 phút phỏng vấn online / tháng.
3. Giảm giá theo số tháng: 1 tháng 0% · 3 tháng 5% · 6 tháng 10% · 12 tháng 20%.
4. Không tặng thử VIP cho công ty mới (admin vẫn tặng tay được qua `/admin/subscriptions/grant`).

### Ghi chú triển khai

- Lên gói cao hơn (mua hoặc admin tặng): các tin **đang hiển thị** được nâng `listing_priority` / `plan_code` theo gói mới ngay;
  hết hạn / hạ gói không bao giờ hạ nhãn của tin đang chạy.
- Gói Miễn phí chỉ đếm lượt dùng lúc đang ở Miễn phí (`subscription_id IS NULL`) trong tháng dương lịch; lượt dùng của gói trả
  phí không trừ vào hạn mức Miễn phí, nhưng lượt Miễn phí đã dùng trước khi mua trong cùng tháng vẫn được tính khi quay về Miễn phí.
- Đơn trả xong mà công ty đang có gói **cao hơn** gói trong đơn (hai đơn song song) → đơn vẫn SUCCESS nhưng không kích hoạt,
  đánh dấu `review_required` để admin tặng tay / hoàn tiền; đối soát liệt kê ở `successOrdersWithoutSubscription`.
- Đơn cũ của mô hình ví vẫn nằm trong `payment_orders` (không có `plan_id`); nếu đơn PENDING cũ được VNPay xác nhận sau
  này thì cũng chỉ đánh dấu cần xem xét.
