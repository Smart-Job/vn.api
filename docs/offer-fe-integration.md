# Đề nghị làm việc (Offer) — tích hợp FE

Cập nhật 2026-11-01, nhánh `feature/20261101_Offer`. Áp dụng cho web nhà tuyển dụng (NTD) và web ứng viên. Chi tiết đầy đủ của API ứng tuyển vẫn nằm ở `docs/application-api.md` (mục 2.2, 5.8, 6.8); file này chỉ gom những gì FE cần sửa và ghép.

## 1. Thay đổi phá vỡ (sửa trước)

| # | Trước | Bây giờ | FE cần làm |
|---|---|---|---|
| 1 | NTD tự bấm "Trúng tuyển" (`PATCH /employer/applications/{id}/status` với `toStatus = HIRED`) | Luôn trả `400`. Đơn chỉ `HIRED` khi **ứng viên chấp nhận offer** | Bỏ nút "Trúng tuyển" phía NTD |
| 2 | Đơn `OFFER` có `allowedNextStatuses = ["HIRED","REJECTED"]` | `["REJECTED"]` | Không cần sửa nếu FE đã vẽ nút theo `allowedNextStatuses` |
| 3 | Đơn `INTERVIEW` luôn có `OFFER` trong `allowedNextStatuses`, bấm xong mới báo lỗi khi còn lịch mở | `OFFER` chỉ có khi đủ điều kiện (mục 2) | Vẽ nút theo `allowedNextStatuses` / `canSendOffer`, **không** tự suy luận từ `status` |
| 4 | "Gửi đề nghị" = đổi trạng thái sang `OFFER`, không có nội dung | Có API gửi offer với nội dung (vị trí, lương, ngày bắt đầu, ghi chú, hạn phản hồi) | Nút "Gửi đề nghị" mở form và gọi `PUT /employer/applications/{id}/offer` (mục 4.1) thay cho `PATCH .../status` |

## 2. Luồng nghiệp vụ

```
INTERVIEW ──(buổi COMPLETED gần nhất được đánh giá PASS, không còn buổi mở)──► NTD gửi offer
                                                                                  │
                                                     đơn OFFER, offer SENT ◄──────┘
                                                        │        │        │
                       ứng viên chấp nhận (trước hạn) ──┘        │        └── NTD từ chối đơn / ứng viên rút hồ sơ
                                │                ứng viên từ chối                       │
                                ▼                        ▼                              ▼
                     đơn HIRED, offer ACCEPTED   đơn REJECTED, offer DECLINED    offer CANCELLED
                                                 (lý do CANDIDATE_DECLINED_OFFER)
```

Điều kiện để đơn sang `OFFER` (chuyển tay, gửi offer, hoặc đánh giá phỏng vấn `nextStep = OFFER`):

1. Không còn buổi phỏng vấn đang mở (`SCHEDULED`, `CONFIRMED`, `RESCHEDULE_REQUESTED`).
2. Buổi `COMPLETED` **gần nhất** có đánh giá `result = PASS`. Buổi bị hủy, ứng viên từ chối lịch, vắng mặt không tính. Buổi hoàn thành nhưng chưa đánh giá cũng không tính.

Ví dụ: đặt lịch (đơn sang `INTERVIEW`) → hủy lịch → đơn vẫn `INTERVIEW` nhưng **không** gửi offer được.

## 3. Thay đổi trong `ApplicationResponse`

### 3.1. Kiểu `ApplicationOfferResponse`

```json
{
  "id": 1,
  "position": "Backend Developer",
  "salary": 20000000,
  "startDate": "2026-12-01",
  "note": "Thử việc 2 tháng, hưởng 100% lương.",
  "expiresAt": "2026-11-10T10:00:00Z",
  "status": "SENT",
  "expired": false,
  "sentAt": "2026-11-01T09:30:00Z",
  "respondedAt": "2026-11-02T03:00:00Z",
  "declineReason": "Đã nhận việc ở nơi khác.",
  "version": 1
}
```

| Field | Kiểu | Ý nghĩa |
|---|---|---|
| `salary` | number | VND / tháng (gross). FE tự format, ví dụ `20.000.000 ₫` |
| `startDate` | `yyyy-MM-dd` | Ngày bắt đầu dự kiến, **không có giờ / múi giờ** |
| `expiresAt` | ISO-8601 UTC | Hạn ứng viên phản hồi. Hiển thị theo giờ Việt Nam |
| `status` | `SENT` \| `ACCEPTED` \| `DECLINED` \| `CANCELLED` | `CANCELLED`: đơn rời `OFFER` trước khi ứng viên phản hồi (NTD từ chối đơn hoặc ứng viên rút hồ sơ) |
| `expired` | boolean | `true` khi `status = SENT` và đã quá `expiresAt`. Ứng viên không chấp nhận được nữa, vẫn từ chối được; NTD gửi lại với hạn mới |
| `respondedAt` | ISO-8601 | Có khi `ACCEPTED` / `DECLINED` |
| `declineReason` | string | Có khi ứng viên từ chối kèm lý do |
| `version` | number | Ứng viên gửi lại trong `offerVersion` khi chấp nhận / từ chối (mục 5) |

Field `null` không được trả (giống các response khác).

### 3.2. Field mới

| Field | Ai thấy | Ý nghĩa |
|---|---|---|
| `offer` | Cả hai | `ApplicationOfferResponse`, vắng mặt khi NTD chưa gửi offer |
| `canSendOffer` | NTD | `true` khi đơn `INTERVIEW` đủ điều kiện (mục 2), hoặc đơn `OFFER` mà ứng viên chưa phản hồi (để sửa / gửi lại) |
| `allowedNextStatuses` | NTD | Như cũ nhưng đã bỏ `OFFER` khi chưa đủ điều kiện, và không còn `HIRED` |
| `canRespondOffer` | Ứng viên | `true` khi đơn `OFFER`, offer `SENT` và chưa hết hạn |

Các field trên chỉ có ở **API chi tiết** (`GET /employer/applications/{id}`, `GET /applications/{id}`) và response của các API thao tác. API danh sách (`.../search`) không trả.

## 4. API nhà tuyển dụng

### 4.1. `PUT /employer/applications/{id}/offer` — gửi / gửi lại offer

```json
{
  "position": "Backend Developer",
  "salary": 20000000,
  "startDate": "2026-12-01",
  "note": "Thử việc 2 tháng, hưởng 100% lương.",
  "expiresAt": "2026-11-10T10:00:00Z",
  "version": 4
}
```

| Field | Bắt buộc | Luật |
|---|---|---|
| `position` | ✓ | ≤ 200 ký tự. Gợi ý điền sẵn `postTitle` |
| `salary` | ✓ | Số nguyên > 0, VND / tháng |
| `startDate` | ✓ | `yyyy-MM-dd`, không trước hôm nay (giờ Việt Nam) |
| `expiresAt` | ✓ | ISO-8601 (ví dụ `date.toISOString()`), sau thời điểm hiện tại và **không muộn hơn 23:59 ngày `startDate`** giờ Việt Nam |
| `note` | | ≤ 2000 ký tự |
| `version` | ✓ | `version` của **đơn** (không phải của offer) |

Hành vi:

- Đơn `INTERVIEW`: kiểm tra điều kiện mục 2, chuyển đơn sang `OFFER` và tạo offer trong một lần gọi. Lịch sử đơn có 2 dòng: `STATUS_CHANGED INTERVIEW → OFFER` và `OFFER_SENT`.
- Đơn `OFFER`, ứng viên chưa phản hồi: ghi đè offer (sửa lương, đổi ngày, gia hạn khi `expired = true`). `offer.version` tăng, `sentAt` đổi sang lúc gửi lại, ứng viên nhận lại thông báo.
- Response: `ApplicationResponse` chi tiết có `offer`. Sau khi gọi, cập nhật `version` của đơn từ response.

Gợi ý UI form:

- Ngày bắt đầu: date picker, `min` = hôm nay.
- Hạn phản hồi: date-time picker, `min` = bây giờ, `max` = cuối ngày bắt đầu. Mặc định gợi ý +3 ngày.
- Khi `offer` đã có và `status = SENT`: mở form với dữ liệu cũ, nút đổi thành "Cập nhật đề nghị". Nếu `expired = true` hiện cảnh báo "Đề nghị đã hết hạn, hãy chọn hạn mới".

### 4.2. `PATCH /employer/applications/{id}/status` — thay đổi

- `toStatus = OFFER` vẫn dùng được nhưng **không khuyến khích** (ứng viên chỉ thấy trạng thái, không có nội dung). Dùng 4.1.
- `toStatus = HIRED`: luôn `400`.
- `toStatus = REJECTED` khi đơn `OFFER`: offer đang chờ chuyển `CANCELLED`.

### 4.3. Đơn sang `OFFER` qua đánh giá phỏng vấn

Đánh giá buổi phỏng vấn với `result = PASS`, `nextStep = OFFER` (`docs/interview-api.md`) vẫn đẩy đơn sang `OFFER` như cũ nhưng **chưa có offer**. Khi response đánh giá có `applicationUpdated = true` và `applicationStatus = OFFER`, FE nên mở luôn form gửi offer (4.1). Ở trang chi tiết đơn, nếu `status = OFFER` mà không có `offer` thì hiện banner "Chưa gửi nội dung đề nghị" kèm nút gửi.

## 5. API ứng viên

### 5.1. `POST /applications/{id}/offer/accept`

```json
{ "offerVersion": 1 }
```

Kết quả: đơn `HIRED`, offer `ACCEPTED`. Response là `ApplicationResponse` chi tiết.

### 5.2. `POST /applications/{id}/offer/decline`

```json
{ "offerVersion": 1, "reason": "Đã nhận việc ở nơi khác." }
```

- `reason` tùy chọn, ≤ 500 ký tự.
- Kết quả: đơn `REJECTED` với `rejectionReasonCode = CANDIDATE_DECLINED_OFFER`, `rejectionNote = reason`; offer `DECLINED`. Ứng viên **không** nhận email "hồ sơ chưa phù hợp".
- Từ chối được cả khi offer đã hết hạn.
- Như mọi đơn `REJECTED`, ứng viên chỉ nộp lại tin này sau 14 ngày (`reapplyAvailableAt`).

`offerVersion` lấy từ `offer.version` ở lần tải chi tiết gần nhất. Nếu NTD vừa sửa offer thì API trả `409` → FE tải lại đơn và cho ứng viên xem nội dung mới trước khi bấm lại.

Gợi ý UI:

- Hiện thẻ "Đề nghị làm việc" khi có `offer`: vị trí, lương, ngày bắt đầu, ghi chú, hạn phản hồi (đếm ngược nếu còn < 24h).
- Nút "Chấp nhận" / "Từ chối" chỉ hiện khi `canRespondOffer = true`. Chấp nhận nên có hộp xác nhận; từ chối mở hộp nhập lý do (không bắt buộc).
- `offer.expired = true`: ẩn "Chấp nhận", hiện "Đề nghị đã hết hạn phản hồi, vui lòng liên hệ nhà tuyển dụng"; nút "Từ chối" vẫn có thể giữ.
- `status = OFFER` nhưng không có `offer`: hiện "Nhà tuyển dụng đang chuẩn bị đề nghị".
- Nút "Rút hồ sơ" khi đang `OFFER` vẫn hoạt động (offer → `CANCELLED`), nhưng nên ưu tiên hiện "Từ chối đề nghị".

## 6. Hiện nút theo trạng thái

### 6.1. NTD (trang chi tiết đơn)

| Điều kiện | Nút |
|---|---|
| `canSendOffer = true` và chưa có `offer` | "Gửi đề nghị" → form 4.1 |
| `canSendOffer = true` và `offer.status = SENT` | "Sửa / gửi lại đề nghị" → form 4.1 |
| `status = INTERVIEW`, `canSendOffer = false` | Không hiện "Gửi đề nghị". Có thể hiện gợi ý: còn lịch mở (`interviewSummary.openInterviewId` khác null) → "Hoàn thành và đánh giá buổi phỏng vấn trước"; ngược lại → "Cần một buổi phỏng vấn hoàn thành được đánh giá Đạt" |
| `allowedNextStatuses` có `REJECTED` | "Từ chối" (như cũ) |
| `offer.status = ACCEPTED` / `DECLINED` | Chỉ hiển thị kết quả, kèm `respondedAt`, `declineReason` |

### 6.2. Ứng viên

| Điều kiện | Hiển thị |
|---|---|
| `canRespondOffer = true` | Thẻ offer + "Chấp nhận" / "Từ chối" |
| `offer.expired = true` | Thẻ offer + thông báo hết hạn |
| `offer.status = ACCEPTED` | "Bạn đã nhận lời đề nghị" (đơn `HIRED`) |
| `offer.status = DECLINED` | "Bạn đã từ chối đề nghị" |
| `offer.status = CANCELLED` | "Đề nghị đã bị hủy" |

## 7. Thông báo và email

| Type (in-app) / template (email) | Người nhận | Khi nào | Nội dung (vi) |
|---|---|---|---|
| `OFFER_SENT` | Ứng viên | NTD gửi hoặc gửi lại offer | "{Công ty} gửi bạn đề nghị làm việc vị trí {vị trí}. Hạn phản hồi: 10:00 10/11/2026 (giờ Việt Nam)." |
| `OFFER_ACCEPTED` | NTD | Ứng viên chấp nhận | "{Ứng viên} đã chấp nhận đề nghị làm việc cho tin {tin}." |
| `OFFER_DECLINED` | NTD | Ứng viên từ chối | "{Ứng viên} đã từ chối đề nghị làm việc cho tin {tin}." (email có thêm lý do) |

- Cả 3 có `targetType = APPLICATION`, `targetId` = id đơn, `link` = `APP_APPLICATION_CANDIDATE_URL/{id}` hoặc `APP_APPLICATION_EMPLOYER_URL/{id}` (giống các thông báo đơn khác, xem `docs/notification-fe-integration.md`).
- **Tự cập nhật trang**: khi nhận SSE `notification` có `type` bắt đầu bằng `OFFER_` (hoặc `APPLICATION_`) và `targetId` trùng đơn đang mở thì gọi lại API chi tiết đơn. Nhờ vậy NTD thấy ngay ứng viên đã chấp nhận / từ chối, ứng viên thấy offer mới mà không cần F5.
- Gửi offer từ đơn `INTERVIEW` chỉ tạo **một** thông báo `OFFER_SENT`, không kèm `APPLICATION_STATUS_CHANGED`.

Thêm icon / màu cho 3 type mới trong danh sách thông báo nếu FE đang map theo `type`.

## 8. Lỗi

Response lỗi chỉ có `message` (đã dịch theo ngôn ngữ người dùng) và `statusCode`, không trả mã lỗi. FE hiện `message`; riêng `409` thì tải lại đơn.

| HTTP | Mã (để tra cứu) | Message (vi) | Khi nào |
|---|---|---|---|
| 400 | `APPLICATION_OFFER_REQUIRES_PASSED_INTERVIEW` | Chỉ gửi được đề nghị khi buổi phỏng vấn hoàn thành gần nhất có đánh giá Đạt | Gửi offer / chuyển `OFFER` khi chưa đủ điều kiện |
| 409 | `APPLICATION_HAS_OPEN_INTERVIEW` | Đơn còn buổi phỏng vấn đang mở, hãy hoàn thành và đánh giá trước | Như trên, còn lịch mở |
| 400 | `APPLICATION_OFFER_NOT_ALLOWED` | Đơn ở trạng thái này không thể gửi đề nghị làm việc | Gửi offer khi đơn không ở `INTERVIEW` / `OFFER` |
| 400 | `APPLICATION_OFFER_START_DATE_INVALID` | Ngày bắt đầu không được trước hôm nay | |
| 400 | `APPLICATION_OFFER_EXPIRES_AT_INVALID` | Hạn phản hồi phải sau thời điểm hiện tại và không muộn hơn ngày bắt đầu | |
| 409 | `APPLICATION_MODIFIED` | Đơn vừa được cập nhật, vui lòng tải lại | `version` của đơn cũ |
| 404 | `APPLICATION_OFFER_NOT_FOUND` | Đơn chưa có đề nghị làm việc | Ứng viên phản hồi khi chưa có offer |
| 400 | `APPLICATION_OFFER_NOT_PENDING` | Đề nghị làm việc không còn chờ phản hồi | Đã phản hồi rồi, hoặc đơn không còn `OFFER` |
| 400 | `APPLICATION_OFFER_EXPIRED` | Đề nghị làm việc đã hết hạn phản hồi | Chấp nhận sau `expiresAt` |
| 409 | `APPLICATION_OFFER_MODIFIED` | Đề nghị làm việc vừa được cập nhật, vui lòng tải lại | `offerVersion` cũ |
| 400 | `APPLICATION_INVALID_STATUS_TRANSITION` | Không thể chuyển từ OFFER sang HIRED | NTD gọi `PATCH status` với `HIRED` |

Lỗi validation của body (thiếu field, quá độ dài, lương ≤ 0) trả `400` với message tương ứng, ví dụ "Mức lương đề nghị phải lớn hơn 0".

## 9. Checklist ghép

**Web NTD**

- [ ] Bỏ nút "Trúng tuyển"; vẽ nút trạng thái hoàn toàn theo `allowedNextStatuses`.
- [ ] Nút "Gửi đề nghị" theo `canSendOffer`, mở form và gọi `PUT /employer/applications/{id}/offer`.
- [ ] Form có validate ngày bắt đầu / hạn phản hồi như mục 4.1.
- [ ] Hiển thị thẻ offer (trạng thái, hạn, `expired`, kết quả phản hồi, lý do từ chối).
- [ ] Sau đánh giá `nextStep = OFFER` mở form gửi offer; banner khi `status = OFFER` mà chưa có `offer`.
- [ ] Lịch sử đơn: hiển thị action mới `OFFER_SENT` ("Đã gửi đề nghị làm việc"); dòng `STATUS_CHANGED` có `actorType = CANDIDATE` là ứng viên tự chấp nhận / từ chối.
- [ ] SSE `OFFER_ACCEPTED` / `OFFER_DECLINED` → tải lại đơn đang mở.

**Web ứng viên**

- [ ] Thẻ offer ở trang chi tiết đơn; nút theo `canRespondOffer`.
- [ ] Gọi accept / decline kèm `offerVersion`; `409` → tải lại.
- [ ] Trạng thái hết hạn, đã hủy, chưa có offer (mục 6.2).
- [ ] SSE `OFFER_SENT` → tải lại đơn đang mở; thêm icon cho type mới.

## 10. Bruno

Collection `D:\Do_an_tot_nghiep\Bruno`:

| Folder | Request | Ghi chú |
|---|---|---|
| `Employer - Interviews` (mới) | `Create Interview`, `Get Interview`, `Cancel Interview`, `Complete Interview`, `Save Feedback` | Đủ để đi tới bước offer. `Create Interview` tự đặt giờ = bây giờ + `interviewLeadMinutes` (mặc định 16) phút; script lưu `interviewId` |
| `Employer - Applications` | `Send Offer` (mới), `Get Application`, `Update Status`, `Reject Application` (cập nhật docs) | `Send Offer` tự tính `startDate` (+`offerStartDays`, mặc định 30 ngày) và `expiresAt` (+`offerExpiresDays`, mặc định 3 ngày) |
| `Job Seeker - Applications` | `Accept Offer`, `Decline Offer` (mới), `Get My Application`, `Withdraw Application` (cập nhật docs) | `offerVersion` được `Get My Application` / `Get Application` / `Send Offer` tự lưu |

Chạy local nhanh: khởi động API với `APP_INTERVIEW_MIN_LEAD_MINUTES=1` và đặt biến `interviewLeadMinutes = 2` để không phải chờ 10 phút trước khi `Complete Interview`.

Kịch bản 1 — chấp nhận offer (NTD đăng nhập):

1. `Employer - Applications/Get Application` (đặt `applicationId`).
2. `Employer - Interviews/Create Interview` → chờ tới giờ → `Complete Interview` → `Save Feedback` (`PASS`, `DECIDE_LATER`).
3. `Get Application`: thấy `canSendOffer = true`, `allowedNextStatuses = ["OFFER","REJECTED"]`.
4. `Send Offer` → đơn `OFFER`, `offer.status = SENT`.
5. Đăng nhập ứng viên → `Job Seeker - Applications/Get My Application` (`canRespondOffer = true`) → `Accept Offer` → đơn `HIRED`.

Kịch bản 2 — mục 12: ở bước 2 gọi `Cancel Interview` thay cho `Complete Interview` → `Get Application` có `canSendOffer = false` → `Send Offer` trả 400.

Kịch bản 3 — từ chối: như kịch bản 1 nhưng bước 5 gọi `Decline Offer` → đơn `REJECTED` (`CANDIDATE_DECLINED_OFFER`).
