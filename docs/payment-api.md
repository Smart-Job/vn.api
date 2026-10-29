# Thanh toán — API cho FE (2026-10-28)

> ⚠️ **Hướng kinh doanh đã đổi (2026-10-28): gói VIP theo tháng cho công ty — xem [`vip-subscription-design.md`](vip-subscription-design.md).** Ví nạp tiền, gói đăng tin từng lần, mua nổi bật và mua phút lẻ trong file này **không còn áp dụng**; chỉ phần hạ tầng VNPay (tạo đơn, ký, IPN, QueryDR, MOCK, trang kết quả) còn giá trị.

> Nghiệp vụ & màn hình: [`payment-feature-flows.md`](payment-feature-flows.md). Kỹ thuật: [`payment-implementation-plan-v2.md`](payment-implementation-plan-v2.md).
> Mọi API trả `ApiResponse` (`data`, `message`, `statusCode`, `success`) trừ IPN VNPay. Tiền là **số nguyên VND**, phút là số nguyên.

## 1. Không đổi contract cũ

`POST /api/v1/employer/posts`, `PUT /api/v1/employer/posts/{id}`, `PATCH /api/v1/employer/posts/{id}/status` giữ nguyên. Chỉ thêm hai trường **tùy chọn** khi chuyển sang `ACTIVE`:

| Trường | Ý nghĩa |
|---|---|
| `postPackageCode` | Gói đăng tin. Bỏ trống → Dùng thử nếu còn lượt, hết lượt → gói mặc định `POST_30D` |
| `expectedPrice` | Giá đã hiển thị ở `publish-quote`; khác giá lúc đăng → `409` |

`EmployerPostResponse` thêm `paidUntil`, `featured`, `featuredUntil`. Tin còn hạn đã trả thì đóng/mở lại không mất tiền; sửa nội dung không bao giờ trừ tiền.

**Lỗi mới khi đăng tin:**

| HTTP | message key | `data` |
|---|---|---|
| 400 | `WALLET_INSUFFICIENT_BALANCE` | `{required, balance, missing}` → hiện nút "Nạp thêm" |
| 409 | `PAYMENT_PRICE_CHANGED` | `{price}` → hiện giá mới, hỏi lại |
| 400 | `PAYMENT_PACKAGE_USAGE_LIMIT_REACHED` | — |
| 400 | `EMPLOYER_POST_MODERATION_BLOCKED` | — |
| 400 | `EMPLOYER_POST_EXPIRE_DATE_EXCEEDS_PAID_PERIOD` | — |

## 2. Ví & nạp tiền (NTD, `hasRole('EMPLOYER')`)

| Method | Path | Body / Query | `data` |
|---|---|---|---|
| GET | `/api/v1/employer/wallet` | — | `{balance, callMinutesBalance, callMinutesReserved, callMinutesAvailable, trialUsesLeft, pendingOrders}` |
| POST | `/api/v1/employer/wallet/ledger/search` | `{entryType?, from?, to?, page, size}` | trang `LedgerEntryResponse` (`amount` có dấu) |
| GET | `/api/v1/employer/payments/topup-options` | — | `{minAmount, maxAmount, step, suggestions[], bonusTiers[{fromAmount, bonusAmount, label}]}` — NTD tự nhập số tiền |
| POST | `/api/v1/employer/payments/orders` | `{amount, gateway?: "VNPAY"\|"MOCK", bankCode?, returnContext?}` — tiền tặng server tự tính theo mốc | `PaymentOrderResponse` có `paymentUrl` → `window.location = paymentUrl` |
| GET | `/api/v1/employer/payments/orders/{code}` | — | trạng thái đơn; trang kết quả poll 2 giây/lần, tối đa ~30 giây |
| POST | `/api/v1/employer/payments/orders/search` | `{status?, from?, to?, page, size}` | trang đơn |
| POST | `/api/v1/employer/payments/orders/{code}/cancel` | — | đơn vẫn `PENDING`, có `cancelRequestedAt`, không còn `paymentUrl` |

`returnContext` (tùy chọn, server chỉ lưu và trả lại):

```json
{"action": "PUBLISH_POST", "postId": 2, "packageCode": "POST_30D"}
{"action": "FEATURE_POST", "postId": 2, "packageCode": "FEATURED_7D"}
{"action": "BUY_CALL_MINUTES", "packageCode": "CALL_60M"}
{"action": "SCHEDULE_INTERVIEW", "applicationId": 15}
```

**Trang kết quả** `/employer/payment/result?code=...` (Return URL VNPay chuyển về đây, `&invalid=1` nếu chữ ký sai): gọi `GET orders/{code}`.

| `status` | Hiển thị |
|---|---|
| `SUCCESS` | "Nạp thành công" + nút "Tiếp tục …" theo `returnContext` |
| `PENDING` | "Đang xác nhận, kết quả sẽ cập nhật trong vài phút" |
| `FAILED` / `EXPIRED` | "Thanh toán không thành công" + nút thử lại |
| `REVIEW_REQUIRED` | "Giao dịch cần kiểm tra, vui lòng liên hệ hỗ trợ" |

**Cổng MOCK** (chỉ khi `PAYMENT_MOCK_ENABLED=true`, dùng cho dev / demo với DB riêng): `paymentUrl` trỏ tới trang FE `/employer/payment/mock?code=`; trang có 2 nút gọi `POST /api/v1/employer/payments/mock/{code}/complete?success=true|false`.

## 3. Gói đăng tin, gia hạn, nổi bật, hiệu quả tin

| Method | Path | Body | Ghi chú |
|---|---|---|---|
| GET | `/api/v1/employer/post-packages?serviceType=POST_PUBLISH\|POST_FEATURED` | — | `price` = giá đang áp dụng; `originalPrice` + `promoLabel` + `promoTo` chỉ có khi đang ưu đãi; `callMinutesGrant`; `usesLeft`; `affordable` |
| GET | `/api/v1/employer/posts/{id}/publish-quote` | — | `{needsPayment, suggestedPackageCode, paidUntil, renewStartsAt, balance, options[]}` |
| POST | `/api/v1/employer/posts/{id}/renew` | `{packageCode?, expectedPrice?}` | Kỳ mới từ `max(now, paidUntil)`; tin `CLOSED` được mở lại |
| GET | `/api/v1/employer/posts/{id}/feature-quote` | — | `{open, remainingPublicationDays, featuredStartsAt, options[]}` |
| POST | `/api/v1/employer/posts/{id}/feature` | `{packageCode, expectedPrice?}` | Lỗi `FEATURED_POST_NOT_OPEN`, `FEATURED_EXCEEDS_PUBLICATION` (`data.remainingPublicationDays`) |
| GET | `/api/v1/employer/posts/{id}/stats` | — | `days[{date, featuredImpressions, detailViews, applications, featured}]`, `featuredAverage`, `normalAverage` |

**Public:** `POST /api/v1/posts/featured/search?limit=` — cùng body bộ lọc với `/api/v1/posts/search`. Trang 1 tìm kiếm gọi không `limit` (3 tin), trang chủ gọi `limit=8`. Danh sách thường không đổi; tin có `featured: true` thì gắn nhãn "Nổi bật".

## 4. Phút gọi phỏng vấn online

| Method | Path | Body |
|---|---|---|
| GET | `/api/v1/employer/call-minutes` | — (giống `wallet`) |
| GET | `/api/v1/employer/call-minutes/packages` | — gói **mua thêm** |
| POST | `/api/v1/employer/call-minutes/purchases` | `{packageCode, expectedPrice?}` |
| POST | `/api/v1/employer/call-minutes/ledger/search` | `{entryType?, from?, to?}` — `PACKAGE_GRANT`, `PURCHASE`, `RESERVE`, `RELEASE`, `USAGE`, … |

API phỏng vấn **không đổi**. Tạo / sửa buổi `ONLINE` giữ `durationMinutes` phút; thiếu → `400 CALL_MINUTES_INSUFFICIENT`, `data = {requiredMinutes, availableMinutes}` → hiện 3 lựa chọn: Mua thêm phút / Chuyển sang trực tiếp / Đăng-gia hạn tin. Ứng viên không bao giờ bị chặn vào phòng vì phút.

## 5. VNPay (server-to-server, public)

| Method | Path | Ghi chú |
|---|---|---|
| GET | `/api/v1/webhooks/vnpay/ipn` | Khai báo với VNPay làm IPN URL. Trả `{"RspCode","Message"}`: `00` thành công, `02` đã xử lý, `01` không thấy đơn, `04` sai số tiền, `97` sai chữ ký, `99` lỗi khác |
| GET | `/api/v1/payments/vnpay/return` | Đặt làm `VNPAY_RETURN_URL`; 302 về `PAYMENT_RESULT_URL?code=`. Chỉ khi `VNPAY_CONFIRM_FROM_RETURN=true` (local) mới xác nhận đơn từ tham số đã ký, như IPN |

## 6. Admin (`/api/v1/admin/payments`, quyền `payment_admin_*`)

| Method | Path | Quyền |
|---|---|---|
| GET | `/packages` | read |
| POST / PUT | `/packages/topup[/{id}]`, `/packages/post[/{id}]`, `/packages/call-minute[/{id}]` | catalog_manage |
| POST | `/orders/search`, GET `/orders/{code}` (kèm log IPN/Return/QueryDR) | read |
| POST | `/orders/{code}/requery` | wallet_adjust |
| POST | `/wallets/search`, GET `/wallets/{companyId}`, POST `/wallets/{companyId}/ledger/search`, `/wallets/{companyId}/call-minute-ledger/search` | read |
| POST | `/wallets/{companyId}/adjust` `{amount?, minutes?, reason}` | wallet_adjust |
| POST | `/call-billings/search` `{status?, companyId?, shortfallOnly?}`, `/call-billings/{interviewId}/settle` | read / wallet_adjust |
| GET | `/stats?from&to` | read — nhãn "Doanh thu sandbox mô phỏng" |
| GET | `/reconciliation` | read — `clean: true` khi không lệch |

Quyền được seed nhưng **không** tự gán cho vai trò nào; gán qua màn hình quản lý vai trò.
