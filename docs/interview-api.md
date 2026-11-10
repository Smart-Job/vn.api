# API Phỏng vấn (`interview`) — Tài liệu tích hợp cho FE

Tài liệu này là **hợp đồng API** giữa BE và FE cho chức năng phỏng vấn, mô tả đúng những gì đã code. Lý do các quyết định nghiệp vụ nằm ở `docs/interview-design.md`; phần đơn ứng tuyển nằm ở `docs/application-api.md`.

**Mục lục**

1. [Tổng quan luồng](#1-tổng-quan-luồng)
2. [Quy ước chung](#2-quy-ước-chung)
3. [Enum](#3-enum)
4. [Vòng đời & ma trận nút bấm](#4-vòng-đời--ma-trận-nút-bấm)
5. [Mô hình dữ liệu (response)](#5-mô-hình-dữ-liệu-response)
6. [API nhà tuyển dụng](#6-api-nhà-tuyển-dụng)
7. [API ứng viên](#7-api-ứng-viên)
8. [Phòng phỏng vấn online (VideoSDK)](#8-phòng-phỏng-vấn-online-videosdk)
9. [Liên kết với module ứng tuyển](#9-liên-kết-với-module-ứng-tuyển)
10. [Bảng mã lỗi](#10-bảng-mã-lỗi)
11. [Gợi ý màn hình](#11-gợi-ý-màn-hình)
12. [Kịch bản tích hợp end-to-end](#12-kịch-bản-tích-hợp-end-to-end)
13. [Email, deep link & cấu hình](#13-email-deep-link--cấu-hình)
14. [TypeScript types](#14-typescript-types)

---

## 1. Tổng quan luồng

```
NTD                                         Ứng viên
───                                         ────────
Mở đơn (APPLIED/REVIEWING/INTERVIEW)
  └─ "Mời phỏng vấn" ──POST create──►  buổi SCHEDULED, đơn → INTERVIEW, email mời
                                            │
                                            ├─ Xác nhận ───────► CONFIRMED
                                            ├─ Đề xuất giờ khác ► RESCHEDULE_REQUESTED
                                            │     NTD chọn 1 giờ ──► CONFIRMED (giờ mới)
                                            │     NTD giữ giờ cũ ──► SCHEDULED (xác nhận lại)
                                            │     UV rút đề xuất ──► về trạng thái trước
                                            └─ Từ chối tham gia ► DECLINED (kết thúc)
Tới giờ (ONLINE): cả hai bấm "Vào phòng" ──POST join──► nhận roomId + token → VideoSDK
Sau giờ bắt đầu: "Hoàn thành" ► COMPLETED   hoặc   "Vắng mặt" ► NO_SHOW
COMPLETED ──PUT feedback──► NEXT_ROUND (tạo vòng sau) | OFFER (đơn → OFFER)
                            | REJECT (đơn → REJECTED) | DECIDE_LATER
Bất kỳ lúc nào buổi đang mở: NTD "Hủy" ► CANCELLED
```

Ý chính:

- **Một đơn tối đa một buổi đang mở** (`SCHEDULED` / `CONFIRMED` / `RESCHEDULE_REQUESTED`). Vòng sau chỉ tạo được khi buổi trước đã kết thúc **và** đã được đánh giá `NEXT_ROUND`.
- Mỗi lần tạo buổi là một bản ghi mới. `roundNo` = số buổi `COMPLETED` của đơn + 1, nên buổi bị từ chối / hủy / vắng mặt mà tạo lại thì **vẫn cùng vòng**.
- Hai hình thức: `ONSITE` (có địa điểm) và `ONLINE` (phòng video VideoSDK nhúng trong web, không dùng link ngoài).
- **Không có realtime** (websocket/push). FE tự tải lại dữ liệu (xem [2.8](#28-làm-mới-dữ-liệu)).

---

## 2. Quy ước chung

### 2.1. Base URL & xác thực

| Môi trường | Base URL |
| --- | --- |
| Local | `http://localhost:8080` |
| Production | `https://api.phhjob.click` |

Mọi API (trừ webhook) cần header `Authorization: Bearer <accessToken>`.

| Nhóm | Prefix | Role |
| --- | --- | --- |
| Nhà tuyển dụng (NTD) | `/api/v1/employer/...` | `EMPLOYER` |
| Ứng viên (UV) | `/api/v1/interviews/...` | `JOB_SEEKER` |

Thiếu / sai token → `401`. Sai role → `403`. Buổi không thuộc về người gọi → **`404 INTERVIEW_NOT_FOUND`** (không trả 403 để không lộ dữ liệu).

### 2.2. Ngôn ngữ

Header `Accept-Language: vi` (mặc định) hoặc `en` quyết định ngôn ngữ của `message` trong response. FE hiển thị thẳng `message` của lỗi cho người dùng.

### 2.3. Envelope

Thành công — luôn HTTP `200`:

```json
{
  "data": { },
  "message": "Tạo lịch phỏng vấn thành công",
  "statusCode": 200,
  "success": true
}
```

Lỗi:

```json
{
  "message": "Buổi phỏng vấn vừa được cập nhật, vui lòng tải lại",
  "statusCode": 409,
  "success": false
}
```

Lỗi trùng lịch có thêm `data` (xem [5.6](#56-interviewconflictresponse--lỗi-trùng-lịch)):

```json
{ "data": { "conflicts": [ ... ] }, "message": "Lịch phỏng vấn bị trùng", "statusCode": 409, "success": false }
```

> ⚠️ Response lỗi **không có trường mã lỗi** (`code`), chỉ có `message` đã dịch + `statusCode`. Tên mã lỗi trong tài liệu (`INTERVIEW_MODIFIED`, …) dùng để tra cứu. FE phân biệt theo `statusCode` và việc có `data.conflicts` hay không — xem [10.2](#102-fe-xử-lý-lỗi-thế-nào).

### 2.4. Thời gian

- Mọi thời gian là **ISO-8601 UTC**, dạng `"2026-10-20T02:00:00Z"`.
- FE gửi lên bằng `date.toISOString()`. BE **bỏ phần lẻ dưới giây**, nên khi gửi lại giờ đề xuất thì so khớp đến giây.
- FE tự đổi sang giờ hiển thị (khuyến nghị `Asia/Ho_Chi_Minh`). Email dùng giờ Việt Nam.
- Đồng hồ máy người dùng có thể lệch: dùng `serverTime` trong response để đếm ngược (xem [8.4](#84-đồng-hồ--hết-giờ)).

### 2.5. Trường `null` bị lược bỏ

`InterviewResponse` và các DTO con dùng `@JsonInclude(NON_NULL)`: **trường không có giá trị sẽ không xuất hiện trong JSON** (không phải `"field": null`). FE luôn đọc kiểu optional (`interview.address?.detailAddress ?? ''`). Ngoại lệ: `canJoin` (boolean) và `shareResultWithCandidate` luôn có.

### 2.6. Không gửi `version`

Request không mang `version`. Server luôn kiểm tra trạng thái **hiện tại** của buổi trước khi làm (ví dụ buổi đã bị từ chối thì không sửa được → 400 `INTERVIEW_INVALID_STATUS_TRANSITION`). Chỉ khi hai thao tác lên cùng một buổi chạy **đúng cùng lúc** mới có 409 `INTERVIEW_MODIFIED` — FE tải lại buổi rồi cho thao tác lại.

### 2.7. Phân trang

API `search` nhận `page` (từ 0, mặc định 0) và `size` (mặc định 20, tối đa 100), trả `PageResponse`:

```json
{
  "items": [ /* InterviewResponse */ ],
  "page": 0,
  "size": 20,
  "totalItems": 42,
  "totalPages": 3,
  "first": true,
  "last": false
}
```

Body của `search` có thể bỏ trống hoặc `{}`.

### 2.8. Làm mới dữ liệu

Không có realtime, nên:

- Gọi lại `GET /.../interviews/{id}` khi mở trang chi tiết, khi tab được focus lại (`visibilitychange`) và sau khi nhận `409`.
- Trang danh sách / trang chi tiết buổi sắp diễn ra: poll 30–60 giây là đủ.
- Sau mỗi thao tác thành công, **dùng luôn `data` trong response** (đã là bản mới nhất) thay cho dữ liệu cũ.
- Thao tác làm đổi trạng thái đơn (tạo buổi đầu tiên, đánh giá `OFFER`/`REJECT`) thì tải lại cả đơn ứng tuyển vì `Application.version` đã tăng.

---

## 3. Enum

### 3.1. `InterviewStatus`

| Giá trị | Đang mở | Nhãn gợi ý (NTD) | Nhãn gợi ý (UV) | Màu gợi ý |
| --- | --- | --- | --- | --- |
| `SCHEDULED` | ✓ | Chờ ứng viên xác nhận | Chờ bạn xác nhận | vàng |
| `CONFIRMED` | ✓ | Ứng viên đã xác nhận | Đã xác nhận | xanh dương |
| `RESCHEDULE_REQUESTED` | ✓ | Ứng viên đề xuất giờ khác | Đang chờ NTD chọn giờ | cam |
| `DECLINED` | | Ứng viên từ chối tham gia | Bạn đã từ chối tham gia | xám |
| `CANCELLED` | | Đã hủy | Đã hủy | xám |
| `COMPLETED` | | Đã hoàn thành | Đã phỏng vấn | xanh lá |
| `NO_SHOW` | | Ứng viên vắng mặt | Vắng mặt | đỏ |

API chỉ trả enum, FE tự map nhãn.

### 3.2. Các enum khác

| Enum | Giá trị | Ghi chú |
| --- | --- | --- |
| `InterviewType` | `ONSITE`, `ONLINE` | Trực tiếp / Online |
| `RescheduleRequestStatus` | `PENDING`, `ACCEPTED`, `REJECTED`, `WITHDRAWN`, `CLOSED` | `CLOSED` = bị đóng do NTD dời lịch / hủy, UV từ chối tham gia, hoặc đơn kết thúc |
| `InterviewResult` | `PASS`, `FAIL` | Đạt / Không đạt |
| `FeedbackNextStep` | `NEXT_ROUND`, `OFFER`, `REJECT`, `DECIDE_LATER` | Xem [6.10](#610-put-employerinterviewsidfeedback--đánh-giá) |
| `ConflictSide` | `EMPLOYER`, `CANDIDATE` | Buổi bị trùng thuộc lịch của NTD hay của UV |
| `CallEventType` | `SESSION_STARTED`, `SESSION_ENDED`, `PARTICIPANT_JOINED`, `PARTICIPANT_LEFT` | Nhật ký phòng online |
| `ApplicationActorType` | `EMPLOYER`, `CANDIDATE`, `SYSTEM` | Dùng ở `cancelledBy`, `callEvents[].participant` |

`cancelReason` khi `cancelledBy = SYSTEM` luôn là chuỗi cố định `APPLICATION_CLOSED` (đơn đã bị từ chối / rút / tuyển). FE hiển thị "Đơn ứng tuyển đã kết thúc" thay vì in nguyên chuỗi này. Khi `cancelledBy = EMPLOYER`, `cancelReason` là lý do NTD nhập.

---

## 4. Vòng đời & ma trận nút bấm

### 4.1. Sơ đồ trạng thái

```
                    ┌──────────── NTD dời lịch (đổi giờ/thời lượng/hình thức) ─────────────┐
                    ▼                                                                      │
   create ──► SCHEDULED ──UV confirm──► CONFIRMED ─────────────────────────────────────────┤
                │  ▲                       │                                               │
   UV đề xuất   │  │ NTD giữ giờ cũ        │ UV đề xuất                                    │
                ▼  │                       ▼                                               │
           RESCHEDULE_REQUESTED ◄──────────┘                                               │
                │   ├─ NTD chọn giờ đề xuất ──► CONFIRMED                                  │
                │   └─ UV rút đề xuất ──► về SCHEDULED hoặc CONFIRMED như trước khi đề xuất│
                │                                                                          │
   Từ mọi trạng thái đang mở:  UV từ chối ──► DECLINED                                     │
                               NTD hủy / đơn kết thúc ──► CANCELLED                        │
   Từ SCHEDULED / CONFIRMED, sau giờ bắt đầu:  NTD ──► COMPLETED | NO_SHOW ────────────────┘
```

### 4.2. Ma trận nút — phía NTD

`now` = `serverTime`. ✓ = bật nút khi thỏa cả điều kiện thời gian.

| Nút | API | `SCHEDULED` | `CONFIRMED` | `RESCHEDULE_REQUESTED` | Điều kiện thêm |
| --- | --- | --- | --- | --- | --- |
| Sửa / Dời lịch | `PUT /employer/interviews/{id}` | ✓ | ✓ | ✓ | Giờ mới (nếu đổi) cách `now` ≥ 10 phút, ≤ 60 ngày |
| Hủy buổi | `POST .../cancel` | ✓ | ✓ | ✓ | — |
| Chọn giờ đề xuất | `POST .../reschedule-request/accept` | | | ✓ | Giờ chọn cách `now` ≥ 10 phút |
| Giữ giờ cũ | `POST .../reschedule-request/reject` | | | ✓ | `now < scheduledAt` |
| Vào phòng | `POST .../join` | ✓ | ✓ | | `type = ONLINE` và `canJoin = true` |
| Hoàn thành | `POST .../complete` | ✓ | ✓ | | `now ≥ scheduledAt` |
| Ứng viên vắng mặt | `POST .../no-show` | ✓ | ✓ | | `now ≥ scheduledAt` |
| Đánh giá | `PUT .../feedback` | chỉ khi `COMPLETED` | | | — |

Buổi `DECLINED` / `CANCELLED` / `COMPLETED` / `NO_SHOW` chỉ xem được (trừ đánh giá cho `COMPLETED`). Muốn mời lại thì tạo buổi mới từ đơn (`POST /employer/applications/{applicationId}/interviews`).

> Buổi `RESCHEDULE_REQUESTED` đã quá giờ: "Giữ giờ cũ" không dùng được nữa (giờ cũ đã qua). NTD chọn một giờ đề xuất còn hợp lệ, dời sang giờ khác, hoặc hủy.

### 4.3. Ma trận nút — phía ứng viên

| Nút | API | `SCHEDULED` | `CONFIRMED` | `RESCHEDULE_REQUESTED` | Điều kiện thêm |
| --- | --- | --- | --- | --- | --- |
| Xác nhận tham gia | `POST /interviews/{id}/confirm` | ✓ | | | `now < endsAt` |
| Đề xuất giờ khác | `POST .../reschedule-request` | ✓ | ✓ | | `now < scheduledAt` và `rescheduleRequestsLeft > 0` |
| Rút đề xuất | `POST .../reschedule-request/withdraw` | | | ✓ | — |
| Từ chối tham gia | `POST .../decline` | ✓ | ✓ | ✓ | `now < endsAt` |
| Vào phòng | `POST .../join` | ✓ | ✓ | | `type = ONLINE` và `canJoin = true` |

Ứng viên `SCHEDULED` (chưa xác nhận) vẫn vào phòng được nếu đến giờ.

### 4.4. Hàm tính nút gợi ý (TypeScript)

```ts
const MIN = 60_000;

export function employerActions(i: InterviewResponse, now = new Date(i.serverTime)) {
  const open = ['SCHEDULED', 'CONFIRMED', 'RESCHEDULE_REQUESTED'].includes(i.status);
  const fixed = i.status === 'SCHEDULED' || i.status === 'CONFIRMED';
  const started = now >= new Date(i.scheduledAt);
  return {
    edit: open,
    cancel: open,
    acceptProposal: i.status === 'RESCHEDULE_REQUESTED',
    rejectProposal: i.status === 'RESCHEDULE_REQUESTED' && now < new Date(i.scheduledAt),
    join: i.type === 'ONLINE' && i.canJoin,
    complete: fixed && started,
    noShow: fixed && started,
    feedback: i.status === 'COMPLETED',
  };
}

export function candidateActions(i: InterviewResponse, now = new Date(i.serverTime)) {
  const beforeEnd = now < new Date(i.endsAt);
  const beforeStart = now < new Date(i.scheduledAt);
  const fixed = i.status === 'SCHEDULED' || i.status === 'CONFIRMED';
  return {
    confirm: i.status === 'SCHEDULED' && beforeEnd,
    requestReschedule: fixed && beforeStart && (i.rescheduleRequestsLeft ?? 0) > 0,
    withdrawProposal: i.status === 'RESCHEDULE_REQUESTED',
    decline: ['SCHEDULED', 'CONFIRMED', 'RESCHEDULE_REQUESTED'].includes(i.status) && beforeEnd,
    join: i.type === 'ONLINE' && i.canJoin,
  };
}
```

Đây chỉ là gợi ý để ẩn/hiện nút; BE vẫn kiểm tra lại và trả lỗi nếu không hợp lệ.

---

## 5. Mô hình dữ liệu (response)

### 5.1. `InterviewResponse`

Một DTO chung cho hai phía; số trường có mặt khác nhau tùy API:

- **NTD-list**: item của `POST /employer/interviews/search`
- **NTD-detail**: `GET /employer/interviews/{id}` và response của mọi API đổi buổi phía NTD
- **UV-list**: item của `POST /interviews/search`
- **UV-detail**: `GET /interviews/{id}` và response của mọi API đổi buổi phía UV

| Field | Kiểu | Có khi nào | Mô tả |
| --- | --- | --- | --- |
| `id` | number | luôn | Id buổi |
| `applicationId` | number | luôn | Id đơn ứng tuyển |
| `recruitmentRound` | number | luôn | Đợt tuyển của đơn ứng tuyển trong tin; khác với `roundNo` |
| `roundNo` | number | luôn | Vòng thứ mấy (1, 2, …) |
| `roundTitle` | string | khi NTD nhập | Tên vòng, vd "Phỏng vấn kỹ thuật" |
| `type` | `InterviewType` | luôn | |
| `status` | `InterviewStatus` | luôn | |
| `scheduledAt` | ISO | luôn | Giờ bắt đầu |
| `durationMinutes` | number | luôn | 15–240 |
| `endsAt` | ISO | luôn | `scheduledAt + durationMinutes` |
| `address` | object | chỉ `ONSITE` | Địa điểm, cùng cấu trúc địa chỉ công ty / tin tuyển dụng: `id`, `detailAddress`, `ward {code, name, provinceCode}`, `province {code, name}`, `longitude`, `latitude` |
| `contactInfo` | string | khi NTD nhập | Người liên hệ |
| `noteForCandidate` | string | khi NTD nhập | Lời nhắn cho UV |
| `confirmedAt` | ISO | khi đã xác nhận | Bị xóa khi NTD dời lịch / giữ giờ cũ |
| `declineReason` | string | `DECLINED` | Lý do UV từ chối |
| `declinedAfterConfirm` | boolean | `DECLINED` | UV đã xác nhận rồi mới từ chối |
| `cancelledBy` | `EMPLOYER` \| `SYSTEM` | `CANCELLED` | |
| `cancelReason` | string | `CANCELLED` | Lý do NTD nhập, hoặc `APPLICATION_CLOSED` |
| `endedAt` | ISO | `COMPLETED` / `NO_SHOW` | Thời điểm NTD bấm kết thúc |
| `createdAt` | ISO | luôn | |
| `post` | `{id, title}` | luôn | Tin tuyển dụng |
| `company` | `{id, name, tradeName?, logoUrl?, verificationStatus}` | luôn | Công ty |
| `candidate` | `{id, fullName, email, phone}` | luôn | Thông tin **trên đơn** (lúc nộp), `id` là user id UV |
| `canJoin` | boolean | luôn | `true` khi `ONLINE`, trạng thái `SCHEDULED`/`CONFIRMED` và `joinOpensAt ≤ now < joinClosesAt` |
| `joinOpensAt` | ISO | chỉ `ONLINE` | Mở cửa vào phòng (mặc định 10 phút trước `scheduledAt`) |
| `joinClosesAt` | ISO | chỉ `ONLINE` | Đóng cửa vào phòng (mặc định 30 phút sau `endsAt`) |
| `serverTime` | ISO | luôn | Giờ server lúc trả response |
| `pendingRescheduleRequest` | `RescheduleRequestResponse` | khi `RESCHEDULE_REQUESTED` | Đề xuất đang chờ |
| `rescheduleRequestsLeft` | number | UV-list, UV-detail | Số lượt đề xuất còn lại (tối đa 2/buổi, lượt đã rút vẫn tính) |
| `needsAction` | boolean | NTD-list/detail, UV-list/detail | NTD: chờ chọn giờ đề xuất hoặc buổi đang mở đã quá `endsAt`. UV: lịch `SCHEDULED` chưa xác nhận, chưa hết giờ và không có đề xuất dời lịch đang chờ |
| `rescheduleRequests` | `RescheduleRequestResponse[]` | NTD-detail | Lịch sử đề xuất, cũ trước mới sau (có thể rỗng) |
| `employerJoinedAt` | ISO | NTD-detail, khi có | Lần đầu NTD bấm vào phòng |
| `candidateJoinedAt` | ISO | NTD-detail, khi có | Lần đầu UV bấm vào phòng |
| `callStartedAt` | ISO | NTD-detail, khi có | Phiên video đầu tiên bắt đầu |
| `callEndedAt` | ISO | NTD-detail, khi có | Phiên video cuối kết thúc |
| `callDurationSeconds` | number | NTD-detail, khi có | Tổng thời lượng phòng có người |
| `employerAttendedSeconds` | number | NTD-detail, khi có | Thời gian NTD ở trong phòng |
| `candidateAttendedSeconds` | number | NTD-detail, khi có | Thời gian UV ở trong phòng |
| `bothAttendedSeconds` | number | NTD-detail, khi có | Thời gian cả hai cùng ở trong phòng |
| `callSyncedAt` | ISO | NTD-detail, khi có | Lần đối soát số liệu với VideoSDK gần nhất |
| `callEvents` | `CallEventResponse[]` | NTD-detail | Nhật ký vào / rời phòng (có thể rỗng) |
| `feedback` | `InterviewFeedbackResponse` | NTD-detail, khi đã đánh giá | |

Ứng viên **không bao giờ** nhận được đánh giá, nhật ký phòng và số liệu có mặt của NTD.

Ví dụ NTD-detail (buổi online đã hoàn thành, đã đánh giá):

```json
{
  "id": 31,
  "applicationId": 15,
  "recruitmentRound": 2,
  "roundNo": 1,
  "roundTitle": "Phỏng vấn HR",
  "type": "ONLINE",
  "status": "COMPLETED",
  "scheduledAt": "2026-10-20T02:00:00Z",
  "durationMinutes": 45,
  "endsAt": "2026-10-20T02:45:00Z",
  "noteForCandidate": "Chuẩn bị giới thiệu 1 dự án gần nhất.",
  "confirmedAt": "2026-10-18T08:12:00Z",
  "endedAt": "2026-10-20T02:41:30Z",
  "createdAt": "2026-10-17T03:00:00Z",
  "post": { "id": 1, "title": "Java Developer" },
  "company": { "id": 2, "name": "Smart Co", "logoUrl": "https://...", "verificationStatus": "VERIFIED" },
  "candidate": { "id": 7, "fullName": "Nguyễn Văn A", "email": "a@mail.local", "phone": "0912345678" },
  "canJoin": false,
  "joinOpensAt": "2026-10-20T01:50:00Z",
  "joinClosesAt": "2026-10-20T03:15:00Z",
  "serverTime": "2026-10-20T03:00:00Z",
  "needsAction": false,
  "rescheduleRequests": [],
  "employerJoinedAt": "2026-10-20T01:55:02Z",
  "candidateJoinedAt": "2026-10-20T01:58:40Z",
  "callStartedAt": "2026-10-20T01:55:05Z",
  "callEndedAt": "2026-10-20T02:41:35Z",
  "callDurationSeconds": 2790,
  "employerAttendedSeconds": 2790,
  "candidateAttendedSeconds": 2540,
  "bothAttendedSeconds": 2540,
  "callSyncedAt": "2026-10-20T02:41:50Z",
  "callEvents": [
    { "type": "SESSION_STARTED", "occurredAt": "2026-10-20T01:55:05Z" },
    { "type": "PARTICIPANT_JOINED", "participant": "EMPLOYER", "occurredAt": "2026-10-20T01:55:05Z" },
    { "type": "PARTICIPANT_JOINED", "participant": "CANDIDATE", "occurredAt": "2026-10-20T01:58:45Z" },
    { "type": "PARTICIPANT_LEFT", "participant": "CANDIDATE", "reason": "connection-error", "occurredAt": "2026-10-20T02:10:00Z" },
    { "type": "PARTICIPANT_JOINED", "participant": "CANDIDATE", "occurredAt": "2026-10-20T02:10:20Z" },
    { "type": "SESSION_ENDED", "occurredAt": "2026-10-20T02:41:35Z" }
  ],
  "feedback": {
    "id": 9,
    "interviewId": 31,
    "technicalScore": 4,
    "communicationScore": 5,
    "englishScore": 3,
    "comment": "Nắm chắc Spring, cần cải thiện SQL.",
    "result": "PASS",
    "nextStep": "NEXT_ROUND",
    "shareResultWithCandidate": false,
    "authorName": "Trần Văn HR",
    "createdAt": "2026-10-20T03:00:00Z",
    "lastModifiedAt": "2026-10-20T03:00:00Z"
  }
}
```

Ví dụ UV-detail (buổi đang chờ NTD chọn giờ đề xuất):

```json
{
  "id": 31,
  "applicationId": 15,
  "recruitmentRound": 2,
  "roundNo": 1,
  "roundTitle": "Phỏng vấn HR",
  "type": "ONSITE",
  "status": "RESCHEDULE_REQUESTED",
  "scheduledAt": "2026-10-20T02:00:00Z",
  "durationMinutes": 45,
  "endsAt": "2026-10-20T02:45:00Z",
  "address": {
    "id": 52,
    "detailAddress": "Tầng 5, 123 Cầu Giấy",
    "ward": { "code": 166, "name": "Phường Cầu Giấy", "provinceCode": 1 },
    "province": { "code": 1, "name": "Thành phố Hà Nội" }
  },
  "contactInfo": "Chị Lan - 0987 654 321",
  "confirmedAt": "2026-10-18T08:12:00Z",
  "createdAt": "2026-10-17T03:00:00Z",
  "post": { "id": 1, "title": "Java Developer" },
  "company": { "id": 2, "name": "Smart Co", "verificationStatus": "VERIFIED" },
  "candidate": { "id": 7, "fullName": "Nguyễn Văn A", "email": "a@mail.local", "phone": "0912345678" },
  "canJoin": false,
  "serverTime": "2026-10-18T09:00:00Z",
  "pendingRescheduleRequest": {
    "id": 5,
    "proposedTimes": ["2026-10-22T02:00:00Z", "2026-10-22T08:00:00Z"],
    "reason": "Sáng 20/10 em có lịch thi cuối kỳ.",
    "originalScheduledAt": "2026-10-20T02:00:00Z",
    "status": "PENDING",
    "createdAt": "2026-10-18T09:00:00Z"
  },
  "rescheduleRequestsLeft": 1
}
```

### 5.2. `RescheduleRequestResponse`

| Field | Kiểu | Mô tả |
| --- | --- | --- |
| `id` | number | |
| `proposedTimes` | ISO[] | 1–3 giờ UV đề xuất (giờ bắt đầu; thời lượng giữ như cũ) |
| `reason` | string | Lý do của UV |
| `originalScheduledAt` | ISO | Giờ cũ lúc UV đề xuất |
| `status` | `RescheduleRequestStatus` | |
| `selectedTime` | ISO? | Giờ NTD chọn (khi `ACCEPTED`) |
| `responseNote` | string? | Lời nhắn của NTD khi giữ giờ cũ (khi `REJECTED`) |
| `createdAt` | ISO | |
| `respondedAt` | ISO? | Khi NTD chọn / từ chối |

### 5.3. `InterviewFeedbackResponse`

| Field | Kiểu | Mô tả |
| --- | --- | --- |
| `id`, `interviewId` | number | |
| `technicalScore` | 1–5 | Chuyên môn |
| `communicationScore` | 1–5 | Giao tiếp |
| `englishScore` | 1–5? | Tiếng Anh, tùy chọn |
| `comment` | string? | Nhận xét |
| `result` | `PASS` \| `FAIL` | |
| `nextStep` | `FeedbackNextStep` | |
| `shareResultWithCandidate` | boolean | Có cho UV thấy lý do loại "Chưa đạt vòng phỏng vấn" không |
| `appliedToApplicationAt` | ISO? | Lúc đánh giá này đã đổi trạng thái đơn sang `OFFER`/`REJECTED`. Có giá trị → **khóa** `result`/`nextStep` |
| `authorName` | string? | Người đánh giá |
| `createdAt`, `lastModifiedAt` | ISO | |
| `applicationUpdated` | boolean | **Chỉ trong response của `PUT feedback`**: lần lưu này có đổi trạng thái đơn không |
| `applicationStatus` | `ApplicationStatus` | **Chỉ trong response của `PUT feedback`**: trạng thái đơn sau khi lưu |
| `nextRoundNo` | number? | **Chỉ trong response của `PUT feedback`**, khi `nextStep = NEXT_ROUND`: số vòng tiếp theo |

### 5.4. `CallEventResponse`

| Field | Kiểu | Mô tả |
| --- | --- | --- |
| `type` | `CallEventType` | |
| `participant` | `EMPLOYER` \| `CANDIDATE` | Chỉ có với `PARTICIPANT_*` |
| `reason` | string? | Lý do rời / kết thúc từ VideoSDK. `connection-error` = rớt mạng |
| `occurredAt` | ISO | |

Gợi ý hiển thị dạng timeline: "09:55 NTD vào phòng · 09:58 Ứng viên vào phòng · 10:10 Ứng viên mất kết nối · 10:10 Ứng viên vào lại · 10:41 Kết thúc". Nhật ký chỉ có khi server nhận được webhook (local thường rỗng); số liệu `*Seconds` vẫn có nhờ đối soát.

### 5.5. `JoinInterviewResponse`

| Field | Kiểu | Mô tả |
| --- | --- | --- |
| `roomId` | string | `meetingId` truyền cho VideoSDK |
| `token` | string | JWT VideoSDK, hết hạn ở `joinClosesAt`. Không lưu lại |
| `participantId` | string | User id của người gọi |
| `displayName` | string | UV: họ tên trên đơn. NTD: "Tên NTD – Tên công ty" |
| `joinClosesAt` | ISO | Hết giờ phòng |
| `serverTime` | ISO | |

### 5.6. `InterviewConflictResponse` — lỗi trùng lịch

Trả trong `data.conflicts` của lỗi `409 INTERVIEW_SCHEDULE_CONFLICT`.

| Field | Có khi | Mô tả |
| --- | --- | --- |
| `side` | luôn | `EMPLOYER`: trùng với buổi khác của chính NTD. `CANDIDATE`: trùng với buổi khác của UV |
| `interviewId`, `roundNo` | trừ khi là lịch của UV ở công ty khác (NTD xem) | |
| `candidateName` | `side = EMPLOYER` | Tên UV của buổi bị trùng |
| `postTitle` | trừ khi là lịch của UV ở công ty khác (NTD xem) | |
| `companyName` | UV xem (`side = CANDIDATE`) | Công ty của buổi bị trùng |
| `type`, `status`, `startAt`, `endAt` | luôn | |

Quyền riêng tư: NTD thấy lịch UV ở **công ty khác** chỉ có khung giờ (`side`, `type`, `status`, `startAt`, `endAt`).

| API | Kiểm tra trùng với |
| --- | --- |
| NTD tạo lịch / dời giờ | Lịch NTD **và** lịch UV |
| NTD chọn giờ đề xuất | Chỉ lịch NTD (UV tự đề xuất giờ đó) |
| UV đề xuất giờ khác | Chỉ lịch UV |

Chỉ buổi đang mở mới tính là trùng. Hai khung giờ chạm mép (`endAt` = `startAt`) không tính.

---

## 6. API nhà tuyển dụng

Role `EMPLOYER`. Chỉ thao tác được trên buổi của đơn thuộc tin mình đăng.

| # | Method | Endpoint | Body | Response `data` |
| --- | --- | --- | --- | --- |
| 6.1 | `POST` | `/api/v1/employer/applications/{applicationId}/interviews` | `InterviewRequest` | `InterviewResponse` (NTD-detail) |
| 6.2 | `POST` | `/api/v1/employer/interviews/search` | `InterviewFilterRequest` | `PageResponse<InterviewResponse>` (NTD-list) |
| 6.3 | `GET` | `/api/v1/employer/interviews/{id}` | — | `InterviewResponse` (NTD-detail) |
| 6.4 | `PUT` | `/api/v1/employer/interviews/{id}` | `InterviewRequest` | `InterviewResponse` (NTD-detail) |
| 6.5 | `POST` | `/api/v1/employer/interviews/{id}/cancel` | `{reason}` | `InterviewResponse` (NTD-detail) |
| 6.6 | `POST` | `/api/v1/employer/interviews/{id}/reschedule-request/accept` | `{selectedTime, confirmConflict}` | `InterviewResponse` (NTD-detail) |
| 6.7 | `POST` | `/api/v1/employer/interviews/{id}/reschedule-request/reject` | `{note}` | `InterviewResponse` (NTD-detail) |
| 6.8 | `POST` | `/api/v1/employer/interviews/{id}/complete` | — | `InterviewResponse` (NTD-detail) |
| 6.9 | `POST` | `/api/v1/employer/interviews/{id}/no-show` | — | `InterviewResponse` (NTD-detail) |
| 6.10 | `PUT` | `/api/v1/employer/interviews/{id}/feedback` | `InterviewFeedbackRequest` | `InterviewFeedbackResponse` |
| 6.11 | `POST` | `/api/v1/employer/interviews/{id}/join` | — | `JoinInterviewResponse` |

### 6.1. `POST /employer/applications/{applicationId}/interviews` — Tạo lịch

Mời phỏng vấn từ màn chi tiết đơn ứng tuyển.

**Request**

```json
{
  "type": "ONSITE",
  "scheduledAt": "2026-10-21T07:30:00Z",
  "durationMinutes": 60,
  "roundTitle": "Phỏng vấn kỹ thuật",
  "address": {
    "provinceCode": 1,
    "wardCode": 166,
    "detailAddress": "Tầng 5, 123 Cầu Giấy"
  },
  "contactInfo": "Chị Lan - 0987 654 321",
  "noteForCandidate": "Mang theo laptop.",
  "confirmConflict": false
}
```

| Trường | Kiểu | Bắt buộc | Ràng buộc | Lỗi |
| --- | --- | --- | --- | --- |
| `type` | `ONSITE` \| `ONLINE` | ✓ | `ONLINE` cần server đã cấu hình VideoSDK | `INTERVIEW_VALID_TYPE_REQUIRED`, 503 `INTERVIEW_VIDEO_UNAVAILABLE` |
| `scheduledAt` | ISO | ✓ | `now + 10 phút ≤ scheduledAt ≤ now + 60 ngày` | `INTERVIEW_VALID_SCHEDULED_AT_REQUIRED`, `INTERVIEW_TIME_INVALID` |
| `durationMinutes` | int | ✓ | 15–240 | `INTERVIEW_VALID_DURATION_REQUIRED`, `INTERVIEW_VALID_DURATION_RANGE` |
| `roundTitle` | string | | ≤ 100 | `INTERVIEW_VALID_ROUND_TITLE_MAX_100` |
| `address` | object | khi `ONSITE` | `{ provinceCode, wardCode, detailAddress (≤ 255), longitude?, latitude? }` như địa chỉ tin tuyển dụng; lấy danh sách tỉnh / phường ở API địa chỉ. `id` (nếu gửi) bị bỏ qua. Gửi khi `ONLINE` sẽ bị bỏ qua | `INTERVIEW_LOCATION_REQUIRED`, `ADDRESS_PROVINCE_INVALID`, `ADDRESS_WARD_INVALID`, `ADDRESS_WARD_NOT_IN_PROVINCE`, `COMPANY_VALID_ADDRESS_*` |
| `contactInfo` | string | | ≤ 255 | `INTERVIEW_VALID_CONTACT_INFO_MAX_255` |
| `noteForCandidate` | string | | ≤ 2000 | `INTERVIEW_VALID_NOTE_MAX_2000` |
| `confirmConflict` | boolean | | Mặc định `false`. Gửi `true` để vẫn tạo dù trùng lịch | |

Chuỗi rỗng / toàn khoảng trắng được coi như không nhập; chuỗi được `trim()`.

**Điều kiện**

- Đơn thuộc tin của NTD (không thì 404 `APPLICATION_NOT_FOUND`).
- Đơn ở `APPLIED` / `REVIEWING` / `INTERVIEW` (không thì 400 `INTERVIEW_APPLICATION_NOT_ELIGIBLE`).
- Đơn chưa có buổi đang mở (không thì 409 `INTERVIEW_ALREADY_OPEN`). FE nên ẩn nút khi `application.interviewSummary.openInterviewId` có giá trị.
- Buổi mới nhất của đơn đã `COMPLETED` thì phải có đánh giá `nextStep = NEXT_ROUND` (không thì 400 `INTERVIEW_NEXT_ROUND_NOT_DECIDED`). Buổi mới nhất bị từ chối / hủy / vắng mặt thì hẹn lại được ngay.

**Tác dụng**

- Tạo buổi `SCHEDULED`, `roundNo` = số buổi `COMPLETED` + 1.
- Đơn chưa ở `INTERVIEW` thì chuyển `INTERVIEW` (`Application.version` tăng → tải lại đơn).
- UV nhận email `INTERVIEW_INVITED`. Buổi diễn ra trong vòng 60 phút tới thì không gửi email nhắc lịch nữa.

**Lỗi trùng lịch** — `409`:

```json
{
  "success": false,
  "statusCode": 409,
  "message": "Lịch phỏng vấn bị trùng",
  "data": {
    "conflicts": [
      { "side": "EMPLOYER", "interviewId": 27, "roundNo": 1, "candidateName": "Trần Thị B",
        "postTitle": "Java Developer", "type": "ONLINE", "status": "CONFIRMED",
        "startAt": "2026-10-21T07:00:00Z", "endAt": "2026-10-21T07:45:00Z" },
      { "side": "CANDIDATE", "type": "ONSITE", "status": "SCHEDULED",
        "startAt": "2026-10-21T08:00:00Z", "endAt": "2026-10-21T09:00:00Z" }
    ]
  }
}
```

FE hiện hộp thoại liệt kê các buổi trùng ("Bạn có buổi với Trần Thị B lúc 14:00–14:45", "Ứng viên đã có lịch phỏng vấn khác lúc 15:00–16:00") với hai nút **Đổi giờ** / **Vẫn tạo** — "Vẫn tạo" gửi lại đúng request với `confirmConflict: true`.

**Thứ tự kiểm tra** (lỗi đầu tiên gặp được trả về): validate body → đơn tồn tại → trạng thái đơn → buổi đang mở → đánh giá vòng trước → giờ hợp lệ → địa điểm / VideoSDK → trùng lịch.

**Tạo lại cùng vòng / vòng sau**: dùng `application.interviewSummary` (xem [9.1](#91-interviewsummary-trong-đơn-ứng-tuyển)). Buổi mới nhất bị từ chối / hủy / vắng mặt → FE có thể điền sẵn form từ buổi đó (`roundTitle`, `type`, `durationMinutes`, `address`, `contactInfo`). Vòng sau → form trống, tiêu đề "Vòng {completedRounds + 1}".

### 6.2. `POST /employer/interviews/search` — Danh sách / lịch

**Request** (mọi trường tùy chọn)

```json
{
  "statuses": ["SCHEDULED", "CONFIRMED", "RESCHEDULE_REQUESTED"],
  "needsAction": true,
  "postId": 1,
  "recruitmentRound": 2,
  "applicationId": 15,
  "from": "2026-10-01T00:00:00Z",
  "to": "2026-10-31T23:59:59Z",
  "keyword": "nguyen",
  "page": 0,
  "size": 20
}
```

| Trường | Ý nghĩa |
| --- | --- |
| `statuses` | Lọc theo trạng thái buổi |
| `needsAction` | `true`: chỉ buổi "chờ bạn xử lý" — đang chờ chọn giờ đề xuất, hoặc đang mở mà đã quá `endsAt` |
| `upcoming` | `true`: chỉ buổi đang mở chưa kết thúc (`endsAt > now`), sắp xếp `scheduledAt` tăng dần (gần nhất trước) |
| `postId` | Theo tin tuyển dụng |
| `recruitmentRound` | Theo đợt tuyển gắn với đơn ứng tuyển; bỏ field để lấy mọi đợt. Nên kết hợp `postId` vì số đợt chỉ có ý nghĩa trong từng tin |
| `applicationId` | Các buổi của một đơn (dùng cho tab "Phỏng vấn" trong chi tiết đơn) |
| `from`, `to` | Theo `scheduledAt` (bao gồm hai đầu). Dùng cho chế độ lịch tuần / tháng |
| `keyword` | ≤ 150, không phân biệt hoa thường: tên / email UV trên đơn, tiêu đề tin |

Mặc định sắp xếp `scheduledAt` giảm dần. Khi `upcoming = true`, sắp xếp tăng dần để buổi gần nhất đứng trước.

FE trang lịch phỏng vấn có thể lấy lựa chọn đợt từ `GET /employer/posts/{postId}/recruitment-rounds`, gửi cùng `postId` và `recruitmentRound` vào request tìm lịch, và hiển thị nhãn `Đợt N` từ từng `InterviewResponse.recruitmentRound`. `roundNo` vẫn là vòng phỏng vấn của đơn. Khi xem tất cả tin hoặc tất cả đợt, bỏ `recruitmentRound` khỏi request.

Mỗi item là NTD-list: có `needsAction`, `pendingRescheduleRequest`; không có `rescheduleRequests`, `callEvents`, số liệu gọi, `feedback`.

Gợi ý tab:

| Tab | Body |
| --- | --- |
| Chờ bạn xử lý | `{ "needsAction": true }` |
| Sắp tới | `{ "upcoming": true }` |
| Đã kết thúc | `{ "statuses": ["COMPLETED","NO_SHOW","DECLINED","CANCELLED"] }` |
| Lịch tháng | `{ "from": "<đầu tháng>", "to": "<cuối tháng>", "size": 100 }` |

Đơn **không còn buổi đang mở** nhưng chờ đánh giá / tạo vòng sau / quyết định / hẹn lại thì không nằm ở đây mà lọc ở `POST /employer/applications/search` (xem [9.2](#92-đơn-chờ-bước-tiếp-theo)).

### 6.3. `GET /employer/interviews/{id}` — Chi tiết

Trả NTD-detail đầy đủ (lịch sử đề xuất, số liệu phòng, nhật ký, đánh giá). Lỗi: 404 `INTERVIEW_NOT_FOUND`.

### 6.4. `PUT /employer/interviews/{id}` — Sửa / dời lịch

**Request**: **đủ các trường** như khi tạo (FE gửi cả trường không đổi).

```json
{
  "type": "ONLINE",
  "scheduledAt": "2026-10-21T09:00:00Z",
  "durationMinutes": 45,
  "roundTitle": "Phỏng vấn kỹ thuật",
  "contactInfo": "Chị Lan - 0987 654 321",
  "noteForCandidate": "Link phòng ở trang chi tiết lịch.",
  "confirmConflict": false
}
```

**Điều kiện**: buổi đang mở (không thì 400 `INTERVIEW_INVALID_STATUS_TRANSITION`). 

| Thay đổi | Kiểm tra | Kết quả | Email cho UV |
| --- | --- | --- | --- |
| Đổi `scheduledAt` | Giờ mới hợp lệ (10 phút – 60 ngày), trùng lịch | **Dời lịch** | `INTERVIEW_RESCHEDULED` |
| Đổi `durationMinutes` | Trùng lịch | **Dời lịch** | `INTERVIEW_RESCHEDULED` |
| Đổi `type` | `ONSITE` cần `address`; `ONLINE` cần VideoSDK | **Dời lịch** | `INTERVIEW_RESCHEDULED` |
| Chỉ đổi `roundTitle` / `address` / `contactInfo` / `noteForCandidate` | `ONSITE` cần `address` | Giữ nguyên trạng thái | `INTERVIEW_UPDATED` |
| Không đổi gì | — | Không đổi | Không gửi |

**Dời lịch** nghĩa là: buổi về `SCHEDULED` (UV phải xác nhận lại), `confirmedAt` bị xóa, nhắc lịch tính lại, phòng online cũ bị bỏ (lần vào sau tạo phòng mới); nếu đang `RESCHEDULE_REQUESTED` thì đề xuất bị đóng (`CLOSED`).

> Chỉ khi `scheduledAt` thay đổi mới kiểm tra giờ hợp lệ, nên buổi đã quá giờ vẫn sửa được ghi chú / địa điểm.

Lỗi trùng lịch giống 6.1 (chỉ khi đổi giờ / thời lượng).

### 6.5. `POST /employer/interviews/{id}/cancel` — Hủy

```json
{ "reason": "Vị trí đã tuyển đủ." }
```

| Trường | Ràng buộc |
| --- | --- |
| `reason` | Bắt buộc, ≤ 500 (`INTERVIEW_VALID_REASON_REQUIRED`, `INTERVIEW_VALID_REASON_MAX_500`) |

Điều kiện: buổi đang mở, không giới hạn thời gian. Kết quả: `CANCELLED`, `cancelledBy = EMPLOYER`, đề xuất đang chờ bị đóng, phòng online bị đóng. UV nhận `INTERVIEW_CANCELLED`. **Đơn không đổi trạng thái** (vẫn `INTERVIEW`) → NTD có thể hẹn lại (cùng vòng).

### 6.6. `POST /employer/interviews/{id}/reschedule-request/accept` — Chọn giờ UV đề xuất

```json
{ "selectedTime": "2026-10-22T02:00:00Z", "confirmConflict": false }
```

| Trường | Ràng buộc |
| --- | --- |
| `selectedTime` | Bắt buộc; phải là **một trong** `pendingRescheduleRequest.proposedTimes` (so đến giây) và vẫn cách `now` ≥ 10 phút → không thì 400 `INTERVIEW_TIME_INVALID` |
| `confirmConflict` | Như 6.1 (chỉ kiểm tra lịch NTD) |

Điều kiện: buổi `RESCHEDULE_REQUESTED` (không thì 400 `INTERVIEW_RESCHEDULE_NOT_PENDING`).

Kết quả: buổi `CONFIRMED` ở giờ mới (coi như UV đã xác nhận), đề xuất `ACCEPTED`, phòng cũ bị bỏ, nhắc lịch tính lại. UV nhận `INTERVIEW_RESCHEDULE_ACCEPTED`.

UI gợi ý: radio list các `proposedTimes` (vô hiệu giờ nào đã sát / đã qua), kèm `reason` của UV.

### 6.7. `POST /employer/interviews/{id}/reschedule-request/reject` — Giữ giờ cũ

```json
{ "note": "Rất tiếc bên mình chỉ sắp xếp được giờ cũ." }
```

| Trường | Ràng buộc |
| --- | --- |
| `note` | Tùy chọn, ≤ 500 (`INTERVIEW_VALID_NOTE_MAX_500`), gửi kèm email |

Điều kiện: buổi `RESCHEDULE_REQUESTED` (400 `INTERVIEW_RESCHEDULE_NOT_PENDING`); giờ cũ vẫn ở tương lai (400 `INTERVIEW_TIME_INVALID`).

Kết quả: buổi về `SCHEDULED` ở giờ cũ (**UV phải xác nhận lại**, kể cả trước đó đã xác nhận), đề xuất `REJECTED`. UV nhận `INTERVIEW_RESCHEDULE_REJECTED`.

Muốn đổi sang một giờ hoàn toàn khác (không có trong đề xuất) thì dùng 6.4 — đề xuất tự đóng.

### 6.8. `POST /employer/interviews/{id}/complete` — Hoàn thành

### 6.9. `POST /employer/interviews/{id}/no-show` — Ứng viên vắng mặt

Không có body.

Điều kiện chung: buổi `SCHEDULED` / `CONFIRMED` (400 `INTERVIEW_INVALID_STATUS_TRANSITION`) và đã qua `scheduledAt` (400 `INTERVIEW_NOT_STARTED`). Không giới hạn trễ — buổi quên bấm vẫn kết thúc được (hiện ở tab "Chờ bạn xử lý").

Kết quả: `COMPLETED` / `NO_SHOW`, `endedAt = now`. Với buổi online: server kết thúc phiên video (mọi người trong phòng bị đưa ra), đóng phòng, rồi đối soát số liệu **bất đồng bộ vài giây sau** → muốn hiện số liệu thì gọi lại `GET` chi tiết sau ~5 giây. Không gửi email.

Sau `complete`: FE mở ngay form đánh giá (6.10).
Sau `no-show`: đơn vẫn `INTERVIEW`, NTD có thể hẹn lại cùng vòng hoặc loại đơn.

Gợi ý: trước khi bấm "Vắng mặt" ở buổi online, hiển thị `candidateJoinedAt` / `candidateAttendedSeconds` để NTD cân nhắc.

### 6.10. `PUT /employer/interviews/{id}/feedback` — Đánh giá

Tạo mới hoặc sửa (upsert).

```json
{
  "technicalScore": 4,
  "communicationScore": 5,
  "englishScore": 3,
  "comment": "Nắm chắc Spring, cần cải thiện SQL.",
  "result": "PASS",
  "nextStep": "NEXT_ROUND",
  "shareResultWithCandidate": false
}
```

| Trường | Kiểu | Bắt buộc | Ràng buộc |
| --- | --- | --- | --- |
| `technicalScore` | int | ✓ | 1–5 |
| `communicationScore` | int | ✓ | 1–5 |
| `englishScore` | int | | 1–5 |
| `comment` | string | | ≤ 3000 |
| `result` | `PASS` \| `FAIL` | ✓ | |
| `nextStep` | `FeedbackNextStep` | ✓ | Phải hợp với `result` (bảng dưới) |
| `shareResultWithCandidate` | boolean | | Mặc định `false`; chỉ có ý nghĩa với `REJECT` |

| `nextStep` | Đi với | Tác dụng lên đơn |
| --- | --- | --- |
| `NEXT_ROUND` | `PASS` | Đơn giữ `INTERVIEW`; response có `nextRoundNo` để FE mở form tạo vòng sau |
| `OFFER` | `PASS` | Đơn → `OFFER` |
| `REJECT` | `FAIL` | Đơn → `REJECTED`, lý do `FAILED_INTERVIEW` ("Chưa đạt vòng phỏng vấn"). `shareResultWithCandidate = true` thì UV thấy lý do |
| `DECIDE_LATER` | `PASS` hoặc `FAIL` | Đơn giữ `INTERVIEW`; quyết định sau bằng cách sửa đánh giá sang `OFFER`/`REJECT`/`NEXT_ROUND` hoặc đổi trạng thái đơn bằng tay. Chưa tạo được vòng sau cho tới khi sửa thành `NEXT_ROUND` |

UI gợi ý: chọn `result` trước, rồi hiện các nút bước tiếp theo phù hợp: PASS → **Sang vòng sau** / **Gửi offer** / **Quyết định sau**; FAIL → **Loại** (kèm checkbox "Cho ứng viên biết lý do") / **Quyết định sau**.

**Điều kiện & khóa**

- Chỉ buổi `COMPLETED` → không thì 400 `INTERVIEW_FEEDBACK_NOT_ALLOWED`.
- `nextStep` không hợp `result` → 400 `INTERVIEW_FEEDBACK_NEXT_STEP_INVALID`.
- Điểm, nhận xét, `shareResultWithCandidate` **luôn sửa được**.
- `result` / `nextStep` **bị khóa** (400 `INTERVIEW_FEEDBACK_RESULT_LOCKED`) khi: đánh giá đã đổi trạng thái đơn (`appliedToApplicationAt` có giá trị), **hoặc** đơn đã có buổi được tạo sau buổi này. FE nên disable hai trường này trong các trường hợp đó (với trường hợp thứ hai: so `interview.id` với các buổi khác của đơn, hoặc dựa vào `interviewSummary.currentRoundNo > roundNo`).
- Chỉ đánh giá của **buổi mới nhất** của đơn, khi đơn còn `INTERVIEW`, mới đổi trạng thái đơn. Đơn đã `OFFER`/`REJECTED`/… thì đánh giá chỉ được lưu.

**Response**

```json
{
  "id": 9,
  "interviewId": 31,
  "technicalScore": 4,
  "communicationScore": 5,
  "englishScore": 3,
  "comment": "Nắm chắc Spring, cần cải thiện SQL.",
  "result": "PASS",
  "nextStep": "OFFER",
  "shareResultWithCandidate": false,
  "appliedToApplicationAt": "2026-10-20T03:00:01Z",
  "authorName": "Trần Văn HR",
  "createdAt": "2026-10-20T03:00:00Z",
  "lastModifiedAt": "2026-10-20T03:00:01Z",
  "applicationUpdated": true,
  "applicationStatus": "OFFER"
}
```

| Response | FE làm gì |
| --- | --- |
| `applicationUpdated = true` | Tải lại đơn (trạng thái + `version` đã đổi). UV nhận email đổi trạng thái đơn như module ứng tuyển |
| `nextStep = NEXT_ROUND` (có `nextRoundNo`) | Hỏi "Tạo lịch vòng {nextRoundNo} ngay?" → mở form 6.1 |
| `DECIDE_LATER` | Đơn hiện ở mục "Chờ quyết định" |

### 6.11. `POST /employer/interviews/{id}/join` — Vào phòng

Xem [mục 8](#8-phòng-phỏng-vấn-online-videosdk).

---

## 7. API ứng viên

Role `JOB_SEEKER`. Chỉ thấy buổi của chính mình.

| # | Method | Endpoint | Body | Response `data` |
| --- | --- | --- | --- | --- |
| 7.1 | `POST` | `/api/v1/interviews/search` | `InterviewFilterRequest` | `PageResponse<InterviewResponse>` (UV-list) |
| 7.2 | `GET` | `/api/v1/interviews/{id}` | — | `InterviewResponse` (UV-detail) |
| 7.3 | `POST` | `/api/v1/interviews/{id}/confirm` | — | `InterviewResponse` (UV-detail) |
| 7.4 | `POST` | `/api/v1/interviews/{id}/decline` | `{reason}` | `InterviewResponse` (UV-detail) |
| 7.5 | `POST` | `/api/v1/interviews/{id}/reschedule-request` | `{proposedTimes, reason, confirmConflict}` | `InterviewResponse` (UV-detail) |
| 7.6 | `POST` | `/api/v1/interviews/{id}/reschedule-request/withdraw` | — | `InterviewResponse` (UV-detail) |
| 7.7 | `POST` | `/api/v1/interviews/{id}/join` | — | `JoinInterviewResponse` |

### 7.1. `POST /interviews/search` — Lịch phỏng vấn của tôi

```json
{
  "statuses": ["SCHEDULED"],
  "applicationId": 15,
  "from": "2026-10-01T00:00:00Z",
  "to": "2026-10-31T23:59:59Z",
  "upcoming": true,
  "keyword": "Smart Co",
  "needsAction": true,
  "page": 0,
  "size": 20
}
```

| Trường | Ý nghĩa |
| --- | --- |
| `upcoming` | `true`: chỉ buổi đang mở chưa kết thúc (`endsAt > now`), **sắp xếp gần nhất trước**. Khác: sắp xếp `scheduledAt` giảm dần |
| `needsAction` | `true`: chỉ lịch `SCHEDULED` chưa xác nhận, chưa hết giờ và không có đề xuất dời lịch đang chờ. Item danh sách/chi tiết cũng có cờ này |
| `keyword` | Tìm theo tiêu đề tin hoặc tên công ty, không phân biệt hoa thường, tối đa 150 ký tự |
| `statuses`, `applicationId`, `from`, `to` | Như phía NTD |

`postId` cũng lọc được ở phía UV. Có thể kết hợp các filter; ví dụ màn "Cần tôi trả lời" gửi `{"needsAction":true}`.
`recruitmentRound` cũng dùng được ở phía UV; khi bỏ field, API trả lịch thuộc mọi đợt. Mỗi item vẫn trả số đợt của đơn.

Gợi ý tab: **Sắp tới** `{ "upcoming": true }` · **Đã qua** `{ "statuses": ["COMPLETED","NO_SHOW","DECLINED","CANCELLED"] }`. Ở chi tiết đơn ứng tuyển: `{ "applicationId": 15 }`.

### 7.2. `GET /interviews/{id}` — Chi tiết

Trả UV-detail. Đây là trang mà link trong email trỏ tới (`/interviews/{id}` trên web). Lỗi: 404.

### 7.3. `POST /interviews/{id}/confirm` — Xác nhận

Không có body.

Điều kiện: buổi `SCHEDULED` và `now < endsAt` (không thì 400 `INTERVIEW_INVALID_STATUS_TRANSITION`). Kết quả: `CONFIRMED`, `confirmedAt = now`. NTD nhận `INTERVIEW_CONFIRMED`.

### 7.4. `POST /interviews/{id}/decline` — Từ chối tham gia

```json
{ "reason": "Em đã nhận việc ở công ty khác." }
```

| Trường | Ràng buộc |
| --- | --- |
| `reason` | Bắt buộc, ≤ 500 |

Điều kiện: buổi đang mở và `now < endsAt` (400 `INTERVIEW_INVALID_STATUS_TRANSITION`). Kết quả: `DECLINED`, ghi `declinedAfterConfirm`; đề xuất đang chờ (nếu có) bị đóng; phòng online đóng. NTD nhận `INTERVIEW_DECLINED`.

**Đơn ứng tuyển không tự bị từ chối hay rút** — UV muốn rút hẳn thì dùng `POST /applications/{id}/withdraw`. FE nên hiện hộp thoại xác nhận nói rõ điều này ("Bạn từ chối buổi phỏng vấn này. Hồ sơ vẫn được giữ, nhà tuyển dụng có thể hẹn lại.").

### 7.5. `POST /interviews/{id}/reschedule-request` — Đề xuất giờ khác

```json
{
  "proposedTimes": ["2026-10-22T02:00:00Z", "2026-10-22T08:00:00Z"],
  "reason": "Sáng 20/10 em có lịch thi cuối kỳ.",
  "confirmConflict": false
}
```

| Trường | Ràng buộc | Lỗi |
| --- | --- | --- |
| `proposedTimes` | 1–3 giờ bắt đầu, khác nhau, khác giờ hiện tại của buổi, mỗi giờ cách `now` 10 phút – 60 ngày | `INTERVIEW_VALID_PROPOSED_TIMES_RANGE`, `INTERVIEW_TIME_INVALID` |
| `reason` | Bắt buộc, ≤ 500 | `INTERVIEW_VALID_REASON_REQUIRED`, `INTERVIEW_VALID_REASON_MAX_500` |
| `confirmConflict` | Gửi `true` để vẫn đề xuất dù trùng lịch khác của chính UV | |

Thời lượng giữ nguyên `durationMinutes` của buổi.

**Điều kiện**

| Điều kiện | Lỗi |
| --- | --- |
| Buổi `SCHEDULED`/`CONFIRMED` và chưa tới `scheduledAt` | 400 `INTERVIEW_RESCHEDULE_NOT_ALLOWED` |
| Còn lượt (`rescheduleRequestsLeft > 0`; tối đa 2 lần/buổi, kể cả lần đã rút) | 400 `INTERVIEW_RESCHEDULE_LIMIT_REACHED` |
| Chưa có đề xuất đang chờ | 409 `INTERVIEW_RESCHEDULE_PENDING` |
| Không trùng buổi khác đang mở của chính UV (trừ khi `confirmConflict`) | 409 `INTERVIEW_SCHEDULE_CONFLICT` + `data.conflicts` (có `companyName`, `postTitle`) |

Kết quả: buổi `RESCHEDULE_REQUESTED`, `pendingRescheduleRequest` có giá trị, `rescheduleRequestsLeft` giảm 1. NTD nhận `INTERVIEW_RESCHEDULE_REQUESTED`. Giờ cũ vẫn giữ cho tới khi NTD xử lý; trong lúc chờ **không vào phòng được**.

UI gợi ý: tối đa 3 ô chọn ngày-giờ (min = now + 10 phút), textarea lý do, dòng "Bạn còn {rescheduleRequestsLeft} lượt đề xuất".

### 7.6. `POST /interviews/{id}/reschedule-request/withdraw` — Rút đề xuất

Không có body.

Điều kiện: buổi `RESCHEDULE_REQUESTED` (400 `INTERVIEW_RESCHEDULE_NOT_PENDING`). Kết quả: buổi về trạng thái **trước khi đề xuất** (đã xác nhận thì vẫn `CONFIRMED`), đề xuất `WITHDRAWN`, **lượt đã dùng không được hoàn**. Không gửi email.

### 7.7. `POST /interviews/{id}/join` — Vào phòng

Xem [mục 8](#8-phòng-phỏng-vấn-online-videosdk).

---

## 8. Phòng phỏng vấn online (VideoSDK)

### 8.1. Kiến trúc

```
Điều khiển:  FE ──REST──► SmartHire BE ──REST──► VideoSDK API   (tạo phòng, ký token, đóng phòng)
Hình & tiếng: FE ──WebRTC (@videosdk.live/react-sdk, roomId + token do BE cấp)──► VideoSDK media server
```

FE **không** giữ API key / secret của VideoSDK, không gọi REST của VideoSDK, không tự tạo phòng. Không dùng gói Prebuilt (cần `apiKey` ở FE).

### 8.2. `POST .../join`

- UV: `POST /api/v1/interviews/{id}/join`
- NTD: `POST /api/v1/employer/interviews/{id}/join`

Không có body. Phòng được tạo ở lần `join` đầu tiên; hai bên dùng chung phòng.

```json
{
  "data": {
    "roomId": "abcd-efgh-ijkl",
    "token": "<jwt>",
    "participantId": "7",
    "displayName": "Nguyễn Văn A",
    "joinClosesAt": "2026-10-20T03:15:00Z",
    "serverTime": "2026-10-20T01:52:10Z"
  },
  "message": "Lấy thông tin vào phòng thành công",
  "statusCode": 200,
  "success": true
}
```

| Lỗi | Khi | FE |
| --- | --- | --- |
| 404 `INTERVIEW_NOT_FOUND` | Không phải buổi của mình | |
| 400 `INTERVIEW_NOT_ONLINE` | Buổi `ONSITE` | Không hiện nút |
| 400 `INTERVIEW_INVALID_STATUS_TRANSITION` | Buổi không ở `SCHEDULED`/`CONFIRMED` (kể cả đang chờ chốt giờ đề xuất) | Tải lại buổi |
| 400 `INTERVIEW_JOIN_TOO_EARLY` | Trước `joinOpensAt` | Hiện đếm ngược |
| 400 `INTERVIEW_JOIN_CLOSED` | Từ `joinClosesAt` trở đi | Ẩn nút |
| 503 `INTERVIEW_VIDEO_UNAVAILABLE` | VideoSDK lỗi / chưa cấu hình | Toast "thử lại sau", cho bấm lại |

### 8.3. Dùng React SDK

```bash
npm i @videosdk.live/react-sdk
```

```tsx
import { MeetingProvider, useMeeting, useParticipant } from '@videosdk.live/react-sdk';

async function enterRoom(interviewId: number, side: 'candidate' | 'employer') {
  const url = side === 'candidate'
    ? `/api/v1/interviews/${interviewId}/join`
    : `/api/v1/employer/interviews/${interviewId}/join`;
  return (await api.post(url)).data.data as JoinInterviewResponse;
}

function InterviewRoomPage({ join }: { join: JoinInterviewResponse }) {
  return (
    <MeetingProvider
      token={join.token}
      config={{
        meetingId: join.roomId,
        participantId: join.participantId,
        name: join.displayName,
        micEnabled: true,
        webcamEnabled: true,
      }}
      joinWithoutUserInteraction
    >
      <InterviewRoom joinClosesAt={join.joinClosesAt} serverTime={join.serverTime} />
    </MeetingProvider>
  );
}
```

Trong `<InterviewRoom>` dùng `useMeeting()` (`join`, `leave`, `toggleMic`, `toggleWebcam`, `participants`, `localParticipant`, các callback `onMeetingJoined`, `onMeetingLeft`, `onParticipantJoined`, `onParticipantLeft`, `onError`) và `useParticipant(id)` (`webcamStream`, `micStream`, `webcamOn`, `micOn`) để gắn stream vào `<video>` / `<audio>`.

Thành phần giao diện:

| Thành phần | Bắt buộc |
| --- | --- |
| 2 khung video (mình + đối phương) | ✓ |
| Bật/tắt mic, camera; rời phòng | ✓ |
| "Đang chờ đối phương vào phòng…" / "Đối phương đã rời phòng" | ✓ |
| "Đang kết nối lại…" khi mất mạng; nút **Vào lại** | ✓ |
| Đồng hồ đếm tới `joinClosesAt`, cảnh báo trước 5 phút, tự `leave()` khi hết giờ | ✓ |
| Nút **Hoàn thành** (NTD) | ✓ |
| Xem trước camera / chọn thiết bị, chia sẻ màn hình | Tùy chọn |

Gói toàn bộ trong một component để sau này đổi nhà cung cấp video chỉ sửa một chỗ.

### 8.4. Đồng hồ & hết giờ

```ts
const offset = new Date(join.serverTime).getTime() - Date.now(); // lệch giữa server và máy
const serverNow = () => Date.now() + offset;
const msLeft = () => new Date(join.joinClosesAt).getTime() - serverNow();
```

- Token hết hạn ở `joinClosesAt` nhưng **không đá người đang trong phòng** → FE phải tự `leave()` khi `msLeft() <= 0`. Server cũng có phòng tự đóng và job dọn phòng quá giờ, nhưng FE vẫn phải chủ động.
- Đếm ngược trước giờ vào: so `serverNow()` với `joinOpensAt` của `InterviewResponse`; khi tới giờ thì bật nút (hoặc gọi lại `GET` để lấy `canJoin`).

### 8.5. Vào lại & rớt mạng

- Gọi `join` **mỗi lần** vào phòng, kể cả vào lại sau khi rớt mạng / tải lại trang (token mới, cùng `roomId`). Không lưu token vào localStorage.
- Mất mạng ngắn: SDK tự kết nối lại; FE hiện "Đang kết nối lại…".
- Hết thử lại / đóng tab: hiện nút **Vào lại** → gọi lại `join`.
- Nếu NTD đã dời giờ / đổi hình thức, phòng cũ bị bỏ; lần `join` sau trả `roomId` mới.
- Mở 2 tab cùng tài khoản: cùng `participantId` → nên chặn ở FE (vd. `BroadcastChannel`) hoặc cảnh báo.

### 8.6. Kết thúc từ trong phòng

Nút **Hoàn thành** của NTD gọi `POST /employer/interviews/{id}/complete`. Server kết thúc phiên → mọi người nhận `onMeetingLeft`. Sau đó FE đưa NTD tới form đánh giá, đưa UV về trang chi tiết buổi.

Nếu NTD hủy buổi hoặc UV từ chối khi đang trong phòng, phòng cũng bị đóng.

### 8.7. Webhook (chỉ BE)

`POST /api/v1/webhooks/videosdk/{secret}` do VideoSDK gọi, không cần đăng nhập, FE không dùng. Webhook ghi `callEvents`, `callStartedAt`, `callEndedAt`, số giây có mặt — không làm đổi `status` của buổi.

---

## 9. Liên kết với module ứng tuyển

### 9.1. `interviewSummary` trong đơn ứng tuyển

Phía **NTD**, mỗi đơn trong `POST /employer/applications/search` và `GET /employer/applications/{id}` có `interviewSummary` khi đơn đã từng có buổi phỏng vấn hoặc đang `INTERVIEW` (không có thì trường bị lược bỏ):

```json
"interviewSummary": {
  "currentRoundNo": 1,
  "completedRounds": 1,
  "latestInterviewId": 34,
  "latestInterviewStatus": "COMPLETED"
}
```

| Field | Ý nghĩa |
| --- | --- |
| `currentRoundNo` | Vòng của buổi đang mở; không có thì vòng của buổi mới nhất |
| `completedRounds` | Số buổi `COMPLETED` (vòng tiếp theo = `completedRounds + 1`) |
| `openInterviewId` | Id buổi đang mở (nếu có) → nút "Xem lịch phỏng vấn" thay cho "Mời phỏng vấn" |
| `latestInterviewId` | Id buổi mới nhất → FE gọi `GET /employer/interviews/{id}` để xem đánh giá |
| `latestInterviewStatus` | Trạng thái buổi mới nhất |

Nút "Mời phỏng vấn" trên đơn: hiện khi đơn `APPLIED`/`REVIEWING`/`INTERVIEW` và `openInterviewId` trống.

Phía **ứng viên**, đơn không có `interviewSummary`; FE lấy các buổi của đơn bằng `POST /interviews/search { "applicationId": ... }`.

### 9.2. Lọc đơn theo trạng thái

Không có bộ lọc "đơn chờ bước tiếp theo" riêng. NTD lọc đơn theo `statuses` (vd `["INTERVIEW"]`) ở `POST /employer/applications/search`, và lọc buổi theo `statuses` / `needsAction` ở 6.2. FE đọc `interviewSummary` (9.1) để hiện nhãn trên từng đơn.

### 9.3. Trạng thái đơn bị ảnh hưởng

| Sự kiện | Đơn |
| --- | --- |
| Tạo buổi đầu tiên (đơn `APPLIED`/`REVIEWING`) | → `INTERVIEW` |
| Đánh giá `OFFER` (buổi mới nhất, đơn `INTERVIEW`) | → `OFFER` |
| Đánh giá `REJECT` (buổi mới nhất, đơn `INTERVIEW`) | → `REJECTED`, `rejectionReasonCode = FAILED_INTERVIEW` |
| NTD đổi đơn → `REJECTED` / `HIRED` bằng tay, hoặc UV rút đơn | Buổi đang mở tự `CANCELLED` (`cancelledBy = SYSTEM`, `cancelReason = APPLICATION_CLOSED`), không gửi email hủy riêng |
| NTD đổi đơn `INTERVIEW → OFFER` bằng tay khi còn buổi đang mở | Bị chặn: 409 `APPLICATION_HAS_OPEN_INTERVIEW` |

- Dropdown đổi trạng thái đơn **không còn `INTERVIEW`**: đơn chỉ vào `INTERVIEW` qua "Mời phỏng vấn". Dùng `allowedNextStatuses` của đơn để render dropdown.

---

## 10. Bảng mã lỗi

### 10.1. Lỗi nghiệp vụ

| HTTP | Mã | Message (vi) | Xảy ra ở |
| --- | --- | --- | --- |
| 404 | `INTERVIEW_NOT_FOUND` | Không tìm thấy buổi phỏng vấn | Mọi API có `{id}` |
| 404 | `APPLICATION_NOT_FOUND` | (module ứng tuyển) | 6.1 |
| 400 | `INTERVIEW_APPLICATION_NOT_ELIGIBLE` | Đơn ở trạng thái này không thể mời phỏng vấn | 6.1 |
| 409 | `INTERVIEW_ALREADY_OPEN` | Đơn đã có buổi phỏng vấn đang mở | 6.1 |
| 400 | `INTERVIEW_NEXT_ROUND_NOT_DECIDED` | Cần đánh giá buổi phỏng vấn gần nhất với bước tiếp theo là "Sang vòng sau" trước khi tạo vòng mới | 6.1 |
| 400 | `INTERVIEW_TIME_INVALID` | Giờ phỏng vấn không hợp lệ hoặc quá sát / quá xa hiện tại | 6.1, 6.4, 6.6, 6.7, 7.5 |
| 400 | `INTERVIEW_LOCATION_REQUIRED` | Phỏng vấn trực tiếp cần nhập địa điểm | 6.1, 6.4 |
| 400 | `ADDRESS_PROVINCE_INVALID` / `ADDRESS_WARD_INVALID` / `ADDRESS_WARD_NOT_IN_PROVINCE` | (module địa chỉ) | 6.1, 6.4 |
| 409 | `INTERVIEW_SCHEDULE_CONFLICT` | Lịch phỏng vấn bị trùng (+ `data.conflicts`) | 6.1, 6.4, 6.6, 7.5 |
| 400 | `INTERVIEW_INVALID_STATUS_TRANSITION` | Không thể thực hiện thao tác ở trạng thái hiện tại của buổi phỏng vấn | 6.4, 6.5, 6.8, 6.9, 7.3, 7.4, join |
| 409 | `INTERVIEW_MODIFIED` | Buổi phỏng vấn vừa được cập nhật, vui lòng tải lại | Hai thao tác cùng lúc trên một buổi (hiếm) |
| 400 | `INTERVIEW_NOT_STARTED` | Buổi phỏng vấn chưa bắt đầu | 6.8, 6.9 |
| 400 | `INTERVIEW_NOT_ONLINE` | Buổi phỏng vấn không phải hình thức online | join |
| 400 | `INTERVIEW_JOIN_TOO_EARLY` | Chưa đến giờ vào phòng phỏng vấn | join |
| 400 | `INTERVIEW_JOIN_CLOSED` | Đã hết thời gian vào phòng phỏng vấn | join |
| 503 | `INTERVIEW_VIDEO_UNAVAILABLE` | Dịch vụ phỏng vấn online đang gián đoạn, vui lòng thử lại sau | 6.1/6.4 (`ONLINE`), join |
| 400 | `INTERVIEW_FEEDBACK_NOT_ALLOWED` | Chỉ đánh giá được buổi phỏng vấn đã hoàn thành | 6.10 |
| 400 | `INTERVIEW_FEEDBACK_NEXT_STEP_INVALID` | Bước tiếp theo không phù hợp với kết quả đánh giá | 6.10 |
| 400 | `INTERVIEW_FEEDBACK_RESULT_LOCKED` | Kết quả đánh giá đã được áp vào đơn hoặc đã có vòng sau, chỉ sửa được điểm và nhận xét | 6.10 |
| 400 | `INTERVIEW_RESCHEDULE_NOT_ALLOWED` | Không thể đề xuất giờ khác cho buổi phỏng vấn này | 7.5 |
| 400 | `INTERVIEW_RESCHEDULE_LIMIT_REACHED` | Bạn đã hết lượt đề xuất giờ khác cho buổi phỏng vấn này | 7.5 |
| 409 | `INTERVIEW_RESCHEDULE_PENDING` | Đang có đề xuất giờ khác chờ nhà tuyển dụng xử lý | 7.5 |
| 400 | `INTERVIEW_RESCHEDULE_NOT_PENDING` | Không có đề xuất giờ khác đang chờ xử lý | 6.6, 6.7, 7.6 |
| 409 | `APPLICATION_HAS_OPEN_INTERVIEW` | Đơn còn buổi phỏng vấn đang mở, hãy hoàn thành và đánh giá trước | `PATCH /employer/applications/{id}/status` |

### 10.2. FE xử lý lỗi thế nào

```ts
async function callInterviewApi<T>(fn: () => Promise<T>, reload: () => void, onConflict?: (c: InterviewConflict[]) => void) {
  try {
    return await fn();
  } catch (e: any) {
    const body = e.response?.data;
    const status = e.response?.status;
    if (status === 409 && body?.data?.conflicts) { onConflict?.(body.data.conflicts); return; } // hộp thoại trùng lịch
    if (status === 409) { toast.warning(body.message); reload(); return; }                       // MODIFIED / ALREADY_OPEN / RESCHEDULE_PENDING
    if (status === 404) { toast.error(body.message); navigateToList(); return; }
    if (status === 503) { toast.error(body.message); return; }                                     // cho bấm lại
    toast.error(body?.message ?? 'Có lỗi xảy ra');                                                 // 400: hiển thị message
    if (status === 400) reload();                                                                  // trạng thái có thể đã đổi
  }
}
```

### 10.3. Lỗi validate (400)

Khi body sai, BE trả **một** message của trường lỗi đầu tiên (theo thứ tự khai báo trường), ví dụ `"Thời lượng phỏng vấn từ 15 đến 240 phút"`. Body JSON sai cú pháp / sai enum / sai định dạng ngày → message chung "body không hợp lệ".

| Mã | Message (vi) |
| --- | --- |
| `INTERVIEW_VALID_TYPE_REQUIRED` | Vui lòng chọn hình thức phỏng vấn |
| `INTERVIEW_VALID_SCHEDULED_AT_REQUIRED` | Vui lòng chọn giờ phỏng vấn |
| `INTERVIEW_VALID_DURATION_REQUIRED` | Vui lòng nhập thời lượng phỏng vấn |
| `INTERVIEW_VALID_DURATION_RANGE` | Thời lượng phỏng vấn từ 15 đến 240 phút |
| `INTERVIEW_VALID_ROUND_TITLE_MAX_100` | Tên vòng không được vượt quá 100 ký tự |
| `INTERVIEW_VALID_CONTACT_INFO_MAX_255` | Thông tin liên hệ không được vượt quá 255 ký tự |
| `INTERVIEW_VALID_NOTE_MAX_2000` | Ghi chú không được vượt quá 2000 ký tự |
| `INTERVIEW_VALID_NOTE_MAX_500` | Lời nhắn không được vượt quá 500 ký tự |
| `INTERVIEW_VALID_REASON_REQUIRED` | Vui lòng nhập lý do |
| `INTERVIEW_VALID_REASON_MAX_500` | Lý do không được vượt quá 500 ký tự |
| `INTERVIEW_VALID_PROPOSED_TIMES_RANGE` | Vui lòng đề xuất từ 1 đến 3 giờ |
| `INTERVIEW_VALID_SELECTED_TIME_REQUIRED` | Vui lòng chọn một giờ đề xuất |
| `INTERVIEW_VALID_TECHNICAL_SCORE_REQUIRED` | Vui lòng chấm điểm chuyên môn |
| `INTERVIEW_VALID_COMMUNICATION_SCORE_REQUIRED` | Vui lòng chấm điểm giao tiếp |
| `INTERVIEW_VALID_SCORE_RANGE` | Điểm đánh giá từ 1 đến 5 |
| `INTERVIEW_VALID_COMMENT_MAX_3000` | Nhận xét không được vượt quá 3000 ký tự |
| `INTERVIEW_VALID_RESULT_REQUIRED` | Vui lòng chọn kết quả |
| `INTERVIEW_VALID_NEXT_STEP_REQUIRED` | Vui lòng chọn bước tiếp theo |
| `INTERVIEW_VALID_KEYWORD_MAX_150` | Từ khóa không được vượt quá 150 ký tự |

FE nên validate trước các ràng buộc trên ở form (độ dài, khoảng giờ, 1–5 điểm, 1–3 giờ đề xuất) để người dùng thấy lỗi theo từng ô.

---

## 11. Gợi ý màn hình

### 11.1. Nhà tuyển dụng

| Màn | API | Ghi chú |
| --- | --- | --- |
| Chi tiết đơn → nút "Mời phỏng vấn" / "Xem lịch" | `GET /employer/applications/{id}` (đọc `interviewSummary`) | Xem 9.1 |
| Chi tiết đơn → tab "Phỏng vấn" | `POST /employer/interviews/search { applicationId }` | Timeline các vòng |
| Modal tạo / sửa lịch | 6.1 / 6.4 | Picker giờ: min = now + 15', max = now + 60 ngày; thời lượng 15–240 (bước 15); `ONSITE` hiện ô địa điểm |
| Hộp thoại trùng lịch | 409 + `data.conflicts` | "Đổi giờ" / "Vẫn tạo" |
| Trang "Lịch phỏng vấn" | 6.2 (tabs + lịch tháng) | Badge `needsAction`; chọn tin/đợt tuyển và hiển thị `recruitmentRound` |
| Chi tiết buổi `/employer/interviews/{id}` | 6.3 | Link email trỏ tới đây. Nút theo 4.2 |
| Khối đề xuất giờ | `pendingRescheduleRequest` | Radio chọn giờ + "Giữ giờ cũ" kèm lời nhắn |
| Khối số liệu phòng online | các trường `*JoinedAt`, `*Seconds`, `callEvents` | Hiện sau khi buổi kết thúc |
| Form đánh giá | 6.10 | Mở ngay sau "Hoàn thành" |
| Phòng video | 8 | Có nút "Hoàn thành" |
| "Việc cần làm" | 6.2 `needsAction` + 9.2 | |

### 11.2. Ứng viên

| Màn | API | Ghi chú |
| --- | --- | --- |
| "Lịch phỏng vấn" | 7.1 (`upcoming` / đã qua) | Thẻ: công ty, vị trí, vòng, giờ, hình thức, trạng thái |
| Chi tiết buổi `/interviews/{id}` | 7.2 | Link email trỏ tới đây. Nút theo 4.3 |
| Hộp thoại đề xuất giờ | 7.5 | Hiện số lượt còn lại |
| Hộp thoại từ chối | 7.4 | Lý do bắt buộc; nói rõ hồ sơ không bị rút |
| Phòng video | 8 | Đếm ngược tới `joinOpensAt`, `joinClosesAt` |
| Chi tiết đơn ứng tuyển → khối "Phỏng vấn" | 7.1 `{ applicationId }` | |

Nội dung hiển thị theo trạng thái (UV):

| Trạng thái | Thông điệp gợi ý |
| --- | --- |
| `SCHEDULED` | "Vui lòng xác nhận lịch phỏng vấn" + nút Xác nhận / Đề xuất giờ khác / Từ chối |
| `CONFIRMED` | "Bạn đã xác nhận. Nút Vào phòng mở lúc {joinOpensAt}" (online) hoặc địa điểm + liên hệ (onsite) |
| `RESCHEDULE_REQUESTED` | "Đang chờ nhà tuyển dụng chọn giờ" + danh sách giờ đã đề xuất + Rút đề xuất |
| `CANCELLED` | `cancelledBy = SYSTEM` → "Đơn ứng tuyển đã kết thúc"; khác → "Nhà tuyển dụng đã hủy: {cancelReason}" |
| `DECLINED` | "Bạn đã từ chối: {declineReason}" |
| `COMPLETED` | "Đã phỏng vấn. Kết quả sẽ được cập nhật ở đơn ứng tuyển" |
| `NO_SHOW` | "Bạn đã vắng mặt buổi này" |

---

## 12. Kịch bản tích hợp end-to-end

### 12.1. Online một vòng → offer

| # | Ai | Gọi | Kết quả |
| --- | --- | --- | --- |
| 1 | NTD | `POST /employer/applications/15/interviews` `{type: ONLINE, ...}` | Buổi 31 `SCHEDULED`; đơn `INTERVIEW` |
| 2 | UV | `GET /interviews/31` → `POST /interviews/31/confirm` | `CONFIRMED` |
| 3 | Cả hai | Tới `joinOpensAt`: `POST .../31/join` | Cùng `roomId` |
| 4 | NTD | `POST /employer/interviews/31/complete` | `COMPLETED`, phòng đóng |
| 5 | NTD | `PUT /employer/interviews/31/feedback {result: PASS, nextStep: OFFER, ...}` | `applicationUpdated: true`, `applicationStatus: OFFER` |

### 12.2. Hai vòng

Như 12.1 đến bước 4, rồi:

| # | Gọi | Kết quả |
| --- | --- | --- |
| 5 | `PUT feedback {result: PASS, nextStep: NEXT_ROUND}` | `nextRoundNo: 2`; đơn vẫn `INTERVIEW` |
| 6 | `POST /employer/applications/15/interviews {roundTitle: "Phỏng vấn Giám đốc", ...}` | Buổi 32, `roundNo = 2` |
| 7 | … xác nhận, phỏng vấn, hoàn thành, đánh giá `OFFER` / `REJECT` | Đơn `OFFER` / `REJECTED`. Đánh giá buổi 31 bị khóa `result`/`nextStep` |

### 12.3. UV đề xuất giờ, NTD chọn

| # | Ai | Gọi | Kết quả |
| --- | --- | --- | --- |
| 1 | UV | `POST /interviews/31/reschedule-request {proposedTimes: [t1, t2], reason}` | `RESCHEDULE_REQUESTED`, `rescheduleRequestsLeft: 1` |
| 2 | NTD | `GET /employer/interviews/31` (`needsAction: true`) | Thấy `pendingRescheduleRequest` |
| 3a | NTD | `POST .../reschedule-request/accept {selectedTime: t2}` | `CONFIRMED` ở t2 |
| 3b | NTD | hoặc `.../reject {note}` | `SCHEDULED` ở giờ cũ, UV xác nhận lại |
| 3c | UV | hoặc `POST /interviews/31/reschedule-request/withdraw` | Về trạng thái trước |

### 12.4. Trùng lịch

| # | Gọi | Kết quả |
| --- | --- | --- |
| 1 | `POST /employer/applications/16/interviews {..., confirmConflict: false}` | 409 + `data.conflicts` |
| 2 | Người dùng bấm "Vẫn tạo" → gửi lại với `confirmConflict: true` | 200 |

### 12.5. Hai bên thao tác cùng lúc

NTD đang mở trang thì UV đề xuất giờ. Màn hình NTD chưa tự cập nhật (chưa có thông báo realtime); NTD bấm "Hủy" → hủy thành công theo trạng thái **hiện tại** của buổi, đề xuất của UV tự đóng. Tương tự, NTD đổi giờ lúc này thì đề xuất cũng tự đóng (IR-82). Khi có thông báo realtime, FE sẽ thấy đề xuất ngay.

### 12.6. Vắng mặt → hẹn lại

`POST .../no-show` → `interviewSummary.latestInterviewStatus = NO_SHOW` → NTD tạo buổi mới (vẫn cùng vòng) (điền sẵn từ buổi cũ) hoặc loại đơn qua `PATCH /employer/applications/{id}/status`.

---

## 13. Email, deep link & cấu hình

### 13.1. Email (BE tự gửi, FE không cần gọi)

| Template | Khi | Người nhận |
| --- | --- | --- |
| `INTERVIEW_INVITED` | Tạo lịch | UV |
| `INTERVIEW_RESCHEDULED` | NTD đổi giờ / thời lượng / hình thức | UV |
| `INTERVIEW_UPDATED` | NTD sửa thông tin khác | UV |
| `INTERVIEW_CONFIRMED` | UV xác nhận | NTD |
| `INTERVIEW_DECLINED` | UV từ chối tham gia | NTD |
| `INTERVIEW_RESCHEDULE_REQUESTED` | UV đề xuất giờ | NTD |
| `INTERVIEW_RESCHEDULE_ACCEPTED` | NTD chọn giờ đề xuất | UV |
| `INTERVIEW_RESCHEDULE_REJECTED` | NTD giữ giờ cũ | UV |
| `INTERVIEW_CANCELLED` | NTD hủy | UV |
| `INTERVIEW_REMINDER_CANDIDATE` / `_EMPLOYER` | 60 phút trước giờ (buổi `SCHEDULED`/`CONFIRMED`) | Hai bên |

Không gửi email khi: UV rút đề xuất, hoàn thành / vắng mặt, hệ thống hủy do đơn kết thúc.

### 13.2. Deep link — **FE cần có các route này**

| Người nhận | URL trong email |
| --- | --- |
| UV | `https://web.phhjob.click/interviews/{id}` |
| NTD | `https://web.phhjob.click/employer/interviews/{id}` |

Route phải yêu cầu đăng nhập rồi quay lại đúng trang. Đổi domain bằng `APP_INTERVIEW_CANDIDATE_URL` / `APP_INTERVIEW_EMPLOYER_URL` ở BE.

### 13.3. Cấu hình ảnh hưởng tới FE

| Biến BE | Mặc định | Ảnh hưởng |
| --- | --- | --- |
| `APP_INTERVIEW_MIN_LEAD_MINUTES` | 10 | Giờ phỏng vấn / giờ đề xuất sớm nhất = now + N phút |
| `APP_INTERVIEW_MAX_SCHEDULE_DAYS` | 60 | Giờ muộn nhất = now + N ngày |
| `APP_INTERVIEW_JOIN_EARLY_MINUTES` | 10 | `joinOpensAt` = `scheduledAt` − N phút |
| `APP_INTERVIEW_JOIN_LATE_MINUTES` | 30 | `joinClosesAt` = `endsAt` + N phút |
| `APP_INTERVIEW_MAX_RESCHEDULE_REQUESTS` | 2 | Số lượt đề xuất / buổi |
| `APP_INTERVIEW_REMINDER_MINUTES_BEFORE` | 60 | Email nhắc lịch |
| `APP_INTERVIEW_SCHEDULER_INTERVAL` | `5m` | Chu kỳ job nhắc lịch + đóng phòng quá giờ |
| `VIDEOSDK_API_KEY`, `VIDEOSDK_SECRET` | rỗng | Rỗng → không tạo được buổi `ONLINE` (503) |
| `VIDEOSDK_WEBHOOK_URL`, `VIDEOSDK_WEBHOOK_SECRET` | rỗng | Rỗng → không có `callEvents` (số liệu vẫn có nhờ đối soát) |
| `VIDEOSDK_VERIFY_SIGNATURE` | `true` | |

FE dùng `joinOpensAt` / `joinClosesAt` / `rescheduleRequestsLeft` trong response thay vì hard-code các con số trên. Riêng khoảng chọn giờ (10 phút – 60 ngày) FE cần biết trước để giới hạn picker — nếu BE đổi cấu hình thì báo FE.

Cấu hình demo: `APP_INTERVIEW_MIN_LEAD_MINUTES=1`, `APP_INTERVIEW_JOIN_EARLY_MINUTES=60`, `APP_INTERVIEW_REMINDER_MINUTES_BEFORE=10`, `APP_INTERVIEW_SCHEDULER_INTERVAL=30s`.

---

## 14. TypeScript types

```ts
export type InterviewStatus =
  | 'SCHEDULED' | 'CONFIRMED' | 'RESCHEDULE_REQUESTED'
  | 'DECLINED' | 'CANCELLED' | 'COMPLETED' | 'NO_SHOW';
export type InterviewType = 'ONSITE' | 'ONLINE';
export type RescheduleRequestStatus = 'PENDING' | 'ACCEPTED' | 'REJECTED' | 'WITHDRAWN' | 'CLOSED';
export type InterviewResult = 'PASS' | 'FAIL';
export type FeedbackNextStep = 'NEXT_ROUND' | 'OFFER' | 'REJECT' | 'DECIDE_LATER';
export type ActorType = 'EMPLOYER' | 'CANDIDATE' | 'SYSTEM';
export type CallEventType = 'SESSION_STARTED' | 'SESSION_ENDED' | 'PARTICIPANT_JOINED' | 'PARTICIPANT_LEFT';
export type ApplicationStatus = 'APPLIED' | 'REVIEWING' | 'INTERVIEW' | 'OFFER' | 'HIRED' | 'REJECTED' | 'WITHDRAWN';
type ISO = string; // "2026-10-20T02:00:00Z"

export interface ApiResponse<T> { data?: T; message: string; statusCode: number; success: boolean; }
export interface PageResponse<T> {
  items: T[]; page: number; size: number; totalItems: number; totalPages: number; first: boolean; last: boolean;
}

export interface RescheduleRequestResponse {
  id: number;
  proposedTimes: ISO[];
  reason: string;
  originalScheduledAt: ISO;
  status: RescheduleRequestStatus;
  selectedTime?: ISO;
  responseNote?: string;
  createdAt: ISO;
  respondedAt?: ISO;
}

export interface InterviewFeedbackResponse {
  id: number;
  interviewId: number;
  technicalScore: number;
  communicationScore: number;
  englishScore?: number;
  comment?: string;
  result: InterviewResult;
  nextStep: FeedbackNextStep;
  shareResultWithCandidate: boolean;
  appliedToApplicationAt?: ISO;
  authorName?: string;
  createdAt: ISO;
  lastModifiedAt: ISO;
  // chỉ có trong response của PUT feedback
  applicationUpdated?: boolean;
  applicationStatus?: ApplicationStatus;
  nextRoundNo?: number;
}

export interface CallEventResponse {
  type: CallEventType;
  participant?: 'EMPLOYER' | 'CANDIDATE';
  reason?: string;
  occurredAt: ISO;
}

export interface InterviewResponse {
  id: number;
  applicationId: number;
  recruitmentRound: number;     // đợt tuyển của đơn, khác roundNo
  roundNo: number;
  roundTitle?: string;
  type: InterviewType;
  status: InterviewStatus;
  scheduledAt: ISO;
  durationMinutes: number;
  endsAt: ISO;
  address?: AddressResponse;     // như module tin tuyển dụng
  contactInfo?: string;
  noteForCandidate?: string;
  confirmedAt?: ISO;
  declineReason?: string;
  declinedAfterConfirm?: boolean;
  cancelledBy?: 'EMPLOYER' | 'SYSTEM';
  cancelReason?: string;
  endedAt?: ISO;
  createdAt: ISO;
  post: { id: number; title: string };
  company: { id: number; name: string; tradeName?: string; logoUrl?: string; verificationStatus: string };
  candidate: { id: number; fullName: string; email: string; phone: string };
  canJoin: boolean;
  joinOpensAt?: ISO;
  joinClosesAt?: ISO;
  serverTime: ISO;
  pendingRescheduleRequest?: RescheduleRequestResponse;
  // chỉ phía ứng viên
  rescheduleRequestsLeft?: number;
  // cả NTD và ứng viên, ý nghĩa tùy vai trò
  needsAction?: boolean;
  // chỉ chi tiết phía NTD
  rescheduleRequests?: RescheduleRequestResponse[];
  employerJoinedAt?: ISO;
  candidateJoinedAt?: ISO;
  callStartedAt?: ISO;
  callEndedAt?: ISO;
  callDurationSeconds?: number;
  employerAttendedSeconds?: number;
  candidateAttendedSeconds?: number;
  bothAttendedSeconds?: number;
  callSyncedAt?: ISO;
  callEvents?: CallEventResponse[];
  feedback?: InterviewFeedbackResponse;
}

export interface InterviewConflict {
  side: 'EMPLOYER' | 'CANDIDATE';
  interviewId?: number;
  roundNo?: number;
  candidateName?: string;
  postTitle?: string;
  companyName?: string;
  type: InterviewType;
  status: InterviewStatus;
  startAt: ISO;
  endAt: ISO;
}

export interface JoinInterviewResponse {
  roomId: string;
  token: string;
  participantId: string;
  displayName: string;
  joinClosesAt: ISO;
  serverTime: ISO;
}

export interface ApplicationInterviewSummary {
  currentRoundNo?: number;
  completedRounds: number;
  openInterviewId?: number;
  latestInterviewId?: number;
  latestInterviewStatus?: InterviewStatus;
}

// ---------- Request ----------
export interface InterviewRequest {
  type: InterviewType;
  scheduledAt: ISO;
  durationMinutes: number;      // 15–240
  roundTitle?: string;          // ≤ 100
  address?: AddressRequest;     // bắt buộc khi ONSITE: { provinceCode, wardCode, detailAddress ≤ 255, longitude?, latitude? }
  contactInfo?: string;         // ≤ 255
  noteForCandidate?: string;    // ≤ 2000
  confirmConflict?: boolean;
}

export interface InterviewFilterRequest {
  statuses?: InterviewStatus[];
  needsAction?: boolean;        // cả hai vai trò, quy tắc khác nhau
  upcoming?: boolean;           // cả hai vai trò, gần nhất trước
  postId?: number;
  recruitmentRound?: number;    // bỏ field = mọi đợt
  applicationId?: number;
  from?: ISO;
  to?: ISO;
  keyword?: string;             // NTD: ứng viên/tin; UV: tin/công ty, ≤ 150
  page?: number;
  size?: number;
}

export interface CancelInterviewRequest { reason: string; }       // reason ≤ 500
export interface DeclineInterviewRequest { reason: string; }      // reason ≤ 500
export interface RescheduleAcceptRequest { selectedTime: ISO; confirmConflict?: boolean; }
export interface RescheduleRejectRequest { note?: string; }       // note ≤ 500
export interface RescheduleRequestCreateRequest {
  proposedTimes: ISO[];         // 1–3
  reason: string;               // ≤ 500
  confirmConflict?: boolean;
}
export interface InterviewFeedbackRequest {
  technicalScore: number;       // 1–5
  communicationScore: number;   // 1–5
  englishScore?: number;        // 1–5
  comment?: string;             // ≤ 3000
  result: InterviewResult;
  nextStep: FeedbackNextStep;
  shareResultWithCandidate?: boolean;
}
```

Postman: thư mục `Employer - Interviews` và `Job Seeker - Interviews` trong `postman/smart-job-api.postman_collection.json`.
