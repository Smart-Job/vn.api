# Phỏng vấn (Interview) — Đặc tả nghiệp vụ & thiết kế kỹ thuật

| Mục | Nội dung |
| --- | --- |
| Phiên bản | 0.6 — đã triển khai bước 1–11; còn spike VideoSDK với key thật (bước 0) |
| Ngày | 14/10/2026 |
| Trạng thái | Đã triển khai, chưa chạy với VideoSDK thật. API cho FE: `docs/interview-api.md` |
| Luồng nghiệp vụ | SmartHire Luồng 8 (Interview → Kết quả tuyển), phần Interview + Feedback |
| Module liên quan | `application`, `post`, `user`, `notification/email`, `common/exception` |
| Dịch vụ ngoài | VideoSDK (`api.videosdk.live`) cho phỏng vấn online |
| Tài liệu liên quan | `docs/application-design.md` |
| Tham khảo | Flexin Mono: `core/interview/**`, `mobile/interview/**` |

---

## 1. Tổng quan

### 1.1. Mục tiêu

NTD tạo lịch phỏng vấn cho một đơn ứng tuyển, có hai hình thức:

- **Trực tiếp (`ONSITE`)**: giờ, địa điểm, người liên hệ, ghi chú.
- **Online (`ONLINE`)**: phòng video VideoSDK ngay trong SmartHire. Không ai phải đăng nhập dịch vụ ngoài, nhiều buổi chạy cùng lúc được.

Ứng viên xác nhận, từ chối tham gia, hoặc **đề xuất giờ khác** để NTD chọn. Trước giờ phỏng vấn hai bên nhận email nhắc lịch. Sau buổi phỏng vấn, NTD đánh dấu hoàn thành / vắng mặt (có số liệu ai vào phòng bao lâu, rớt mạng lúc nào để tham khảo) và nhập đánh giá kèm **bước tiếp theo**: sang vòng sau, `OFFER`, `REJECTED`, hoặc quyết định sau. Đơn đổi trạng thái theo đúng luật trong `ApplicationStatus`.

### 1.2. Phạm vi đợt 1

| Trong phạm vi | Ngoài phạm vi (làm sau) |
| --- | --- |
| Tạo / sửa / dời lịch / hủy phỏng vấn (NTD) | Nhiều người phỏng vấn trong một buổi |
| Ứng viên xác nhận / từ chối tham gia (một hành động cho cả trước và sau khi xác nhận) | NTD gửi nhiều giờ để ứng viên chọn (Mono: `otherScheduledTimes`) |
| **Ứng viên đề xuất 1–3 giờ khác, NTD chọn một giờ hoặc từ chối đề xuất** | Ghi hình, transcript, AI tóm tắt buổi phỏng vấn (VideoSDK có sẵn qua `autoStartConfig`) |
| Nhiều vòng phỏng vấn cho một đơn (`round_no`) | Thông báo realtime (Socket) "đối phương đã vào phòng" |
| Online bằng VideoSDK; API `join` cấp token theo người + khung giờ | File `.ics` / link "Thêm vào Google Calendar" |
| Webhook VideoSDK (có xác thực chữ ký): ai vào / rời / rớt mạng, thời lượng gọi; đối soát bằng API sessions | Module Offer (vị trí, lương, hạn phản hồi) |
| **Email nhắc lịch trước giờ phỏng vấn** (job định kỳ) | Đồng bộ lịch Google/Outlook hai chiều |
| Job định kỳ đóng phòng quá giờ (chống cháy credit) | Link họp ngoài (Meet/Zoom) |
| Kiểm tra trùng lịch NTD / ứng viên, **chỉ rõ buổi bị trùng** | Chạy nhiều instance (cần ShedLock cho job) |
| Đánh dấu `COMPLETED` / `NO_SHOW`, đánh giá PASS / FAIL | |
| Chặn đổi trạng thái đơn bằng tay đi vòng qua module interview | |
| Email cho các sự kiện chính | |

### 1.3. Nguyên tắc

1. **Phỏng vấn gắn với đơn**: mọi buổi phỏng vấn thuộc đúng một `application`; quyền truy cập đi theo quyền của đơn.
2. **Một buổi đang mở mỗi đơn**: tại một thời điểm đơn chỉ có tối đa một buổi đang mở; vòng sau tạo khi vòng trước đã kết thúc.
3. **Đơn ở `INTERVIEW` luôn đi kèm buổi phỏng vấn**: vào `INTERVIEW` chỉ qua "Mời phỏng vấn"; sang `OFFER` chỉ khi không còn buổi đang mở (mục 5.8).
4. **Không gọi dịch vụ ngoài trong luồng lập lịch**: phòng VideoSDK tạo **lười** ở lần `join` đầu tiên. Tạo/sửa/hủy/đề xuất giờ không bao giờ hỏng vì VideoSDK.
5. **Không giữ khóa DB khi gọi VideoSDK**: tạo phòng ngoài transaction, ghi `roomId` bằng UPDATE có điều kiện (IR-44).
6. **NTD quyết định kết quả**: hệ thống không tự đánh `NO_SHOW`, không tự từ chối đơn; dữ liệu vào phòng chỉ để NTD tham khảo.
7. **Webhook không đáng tin tuyệt đối**: API `join` tự ghi nhận người vào; webhook bổ sung chi tiết (rời phòng, rớt mạng) và phải idempotent; số liệu cuối cùng đối soát lại bằng API sessions của VideoSDK.
8. **Dữ liệu hệ thống không làm lệch `version`**: webhook, job, đối soát ghi bằng UPDATE trực tiếp (không qua `@Version`) để request nghiệp vụ chạy cùng lúc không dính 409 oan.
9. **Tác dụng phụ sau commit**: email, kết thúc phòng VideoSDK chạy `AFTER_COMMIT` + `@Async`, lỗi chỉ log.
10. **Không cháy credit**: token chỉ chặn lúc vào phòng, **không** đá người đang ở trong phòng → phòng tự đóng theo `autoCloseConfig` + job quét + FE tự rời (mục 7.5).

---

## 2. Thuật ngữ & cấu trúc package

| Thuật ngữ | Nghĩa |
| --- | --- |
| Buổi / interview | Một lần hẹn phỏng vấn của một đơn = một dòng `interviews`, có `round_no` |
| Vòng / round | Các buổi cùng `round_no` của một đơn. Một vòng có thể gồm nhiều buổi nếu buổi trước không diễn ra (từ chối / hủy / vắng mặt) — mục 4.4 |
| Buổi đang mở | `status ∈ {SCHEDULED, CONFIRMED, RESCHEDULE_REQUESTED}` |
| Giờ kết thúc dự kiến | `scheduled_at + duration_minutes` |
| Đề xuất đổi giờ | Ứng viên gửi 1–3 giờ khác kèm lý do; lưu ở `interview_reschedule_requests` |
| Khung vào phòng | Từ `scheduled_at − join-early-minutes` tới `scheduled_at + duration + join-late-minutes` (`joinClosesAt`) |
| Phòng / room | Room VideoSDK, lưu ở `videosdk_room_id`; mỗi lần đổi giờ tạo phòng mới |
| Phiên / session | Một lần phòng có người; mọi người rời hết thì phiên kết thúc, có người vào lại thì mở phiên mới |
| Participant | Người trong phòng VideoSDK; `participantId` = `users.id` dạng chuỗi |
| Cần xử lý (`needsAction`) | Buổi NTD phải làm gì đó: `RESCHEDULE_REQUESTED`, hoặc đang mở mà đã qua giờ kết thúc dự kiến |

```
org.backend.interview
├── config        InterviewProperties, VideoSdkProperties
├── controller    EmployerInterviewController, InterviewController, VideoSdkWebhookController
├── dto/request   InterviewRequest (tạo + sửa), InterviewFilterRequest,
│                 CancelInterviewRequest, DeclineInterviewRequest,
│                 InterviewFeedbackRequest, RescheduleRequestCreateRequest,
│                 RescheduleAcceptRequest, RescheduleRejectRequest
├── dto/response  InterviewResponse, InterviewFeedbackResponse, RescheduleRequestResponse,
│                 JoinInterviewResponse, InterviewConflictResponse, CallEventResponse
├── entity        Interview, InterviewFeedback, InterviewRescheduleRequest, InterviewCallEvent
├── enums         InterviewStatus (chứa luật chuyển), InterviewType, InterviewResult,
│                 RescheduleRequestStatus, InterviewAction, CallEventType, ConflictSide,
│                 FeedbackNextStep (luật hợp lệ với result)
├── event         InterviewEvent, InterviewEmailListener, InterviewRoomListener,
│                 ApplicationClosedListener
├── job           InterviewScheduler (nhắc lịch, đóng phòng quá giờ)
├── repository    InterviewRepository, InterviewFeedbackRepository,
│                 InterviewRescheduleRequestRepository, InterviewCallEventRepository
├── service       InterviewService (ứng viên), EmployerInterviewService, InterviewCallService,
│                 InterviewConflictService (+ impl)
└── videosdk      VideoSdkClient, VideoSdkWebhookHandler, VideoSdkSignatureVerifier, VideoSdkConstant
```

---

## 3. Tác nhân & phân quyền

| Thao tác | Ứng viên (chủ đơn) | NTD (chủ tin) | Khác |
| --- | --- | --- | --- |
| Tạo / sửa / dời lịch | ✗ | ✓ | 404 |
| Xem danh sách / chi tiết | Buổi của đơn mình | Buổi của tin mình | 404 |
| Xác nhận | ✓ | ✗ | 404 |
| Từ chối tham gia (trước hoặc sau khi xác nhận) | ✓ | ✗ | 404 |
| Đề xuất giờ khác / rút đề xuất | ✓ | ✗ | 404 |
| Chọn giờ đề xuất / từ chối đề xuất | ✗ | ✓ | 404 |
| Hủy | ✗ (dùng "từ chối tham gia") | ✓ | 404 |
| Vào phòng (`join`) | ✓ | ✓ | 404 |
| Hoàn thành / vắng mặt / đánh giá | ✗ | ✓ | 404 |
| Xem đánh giá, nhật ký vào/rời phòng | ✗ | ✓ | 404 |

- Như module `application`: `@PreAuthorize("hasRole('EMPLOYER')")` / `hasRole('JOB_SEEKER')`; query luôn kèm `employer_id` hoặc `candidate_id` của người đăng nhập.
- `interviews` lưu sẵn `employer_id` và `candidate_id` (sao từ đơn) để query quyền và kiểm tra trùng lịch không phải join 3 bảng.

---

## 4. Vòng đời buổi phỏng vấn

### 4.1. Trạng thái

Theo đặc tả 9.2, thêm `RESCHEDULE_REQUESTED` cho luồng đề xuất giờ.

| Trạng thái | Ý nghĩa | Đang mở? | Kết thúc? |
| --- | --- | --- | --- |
| `SCHEDULED` | NTD đã tạo / vừa dời lịch, chờ ứng viên phản hồi | ✓ | |
| `CONFIRMED` | Ứng viên đã xác nhận | ✓ | |
| `RESCHEDULE_REQUESTED` | Ứng viên đề xuất giờ khác, chờ NTD xử lý | ✓ | |
| `DECLINED` | Ứng viên từ chối tham gia (trước hoặc sau khi đã xác nhận) | | ✓ |
| `CANCELLED` | NTD hủy, hoặc hệ thống hủy vì đơn đã kết thúc | | ✓ |
| `COMPLETED` | Đã phỏng vấn xong (NTD đánh dấu) | | ✓ |
| `NO_SHOW` | Ứng viên không tham gia (NTD đánh dấu) | | ✓ |

Ứng viên chỉ có **một** hành động rút khỏi buổi là "Từ chối tham gia" → `DECLINED`; `CANCELLED` chỉ còn do NTD hoặc SYSTEM, nên `cancelled_by ∈ {EMPLOYER, SYSTEM}`.

### 4.2. Sơ đồ

```mermaid
stateDiagram-v2
    [*] --> SCHEDULED: NTD tạo lịch
    SCHEDULED --> CONFIRMED: Ứng viên xác nhận
    SCHEDULED --> RESCHEDULE_REQUESTED: Ứng viên đề xuất giờ khác
    CONFIRMED --> RESCHEDULE_REQUESTED: Ứng viên đề xuất giờ khác
    RESCHEDULE_REQUESTED --> CONFIRMED: NTD chọn một giờ đề xuất
    RESCHEDULE_REQUESTED --> SCHEDULED: NTD từ chối đề xuất / NTD dời sang giờ khác
    RESCHEDULE_REQUESTED --> CONFIRMED: Ứng viên rút đề xuất (nếu trước đó đã xác nhận)
    RESCHEDULE_REQUESTED --> SCHEDULED: Ứng viên rút đề xuất (nếu trước đó chưa xác nhận)
    CONFIRMED --> SCHEDULED: NTD dời giờ (cần xác nhận lại)
    SCHEDULED --> DECLINED: Ứng viên từ chối tham gia
    CONFIRMED --> DECLINED: Ứng viên từ chối tham gia
    RESCHEDULE_REQUESTED --> DECLINED: Ứng viên từ chối tham gia
    SCHEDULED --> CANCELLED: NTD / SYSTEM
    CONFIRMED --> CANCELLED: NTD / SYSTEM
    RESCHEDULE_REQUESTED --> CANCELLED: NTD / SYSTEM
    SCHEDULED --> COMPLETED: sau giờ bắt đầu
    CONFIRMED --> COMPLETED: sau giờ bắt đầu
    SCHEDULED --> NO_SHOW: sau giờ bắt đầu
    CONFIRMED --> NO_SHOW: sau giờ bắt đầu
    DECLINED --> [*]
    CANCELLED --> [*]
    COMPLETED --> [*]
    NO_SHOW --> [*]
```

### 4.3. Bảng chuyển trạng thái

| Từ | Tới | Tác nhân | Điều kiện |
| --- | --- | --- | --- |
| — | `SCHEDULED` | NTD | IR-01 … IR-14 |
| `SCHEDULED` | `CONFIRMED` | Ứng viên | `now < scheduled_at + duration` |
| Mọi trạng thái đang mở | `DECLINED` | Ứng viên | `reason` bắt buộc, ≤ 500; `now < scheduled_at + duration` (IR-31) |
| `SCHEDULED`, `CONFIRMED` | `RESCHEDULE_REQUESTED` | Ứng viên | IR-70 … IR-76 |
| `RESCHEDULE_REQUESTED` | `CONFIRMED` | NTD | Chọn một giờ trong đề xuất (IR-80) |
| `RESCHEDULE_REQUESTED` | `SCHEDULED` | NTD | Từ chối đề xuất, giữ giờ cũ (IR-81), hoặc dời sang giờ khác bằng API sửa (IR-82) |
| `RESCHEDULE_REQUESTED` | trạng thái trước đề xuất | Ứng viên | Rút đề xuất (IR-77) |
| `SCHEDULED`, `CONFIRMED` | `SCHEDULED` | NTD | Đổi `scheduled_at`/`duration`/`type` → về `SCHEDULED`, xóa `confirmed_at`. Chỉ sửa ghi chú/địa điểm → giữ nguyên trạng thái |
| Mọi trạng thái đang mở | `CANCELLED` | NTD | `reason` bắt buộc, ≤ 500; `cancelled_by = EMPLOYER` |
| Mọi trạng thái đang mở | `CANCELLED` | SYSTEM | Đơn chuyển `REJECTED`/`WITHDRAWN`/`HIRED` (mục 5.6) |
| `SCHEDULED`, `CONFIRMED` | `COMPLETED`, `NO_SHOW` | NTD | `now ≥ scheduled_at` |
| `DECLINED`, `CANCELLED`, `COMPLETED`, `NO_SHOW` | bất kỳ | — | Không cho phép |

Ngoài bảng → `400 INTERVIEW_INVALID_STATUS_TRANSITION`. Luật nằm trong enum `InterviewStatus` (`isOpen()`, `isTerminal()`, `canJoin()`), giống cách `ApplicationStatus` đang làm.

- Cho phép `COMPLETED` từ `SCHEDULED`: ứng viên quên bấm xác nhận nhưng vẫn vào phỏng vấn — chuyện thường gặp, không nên chặn NTD.
- `RESCHEDULE_REQUESTED` **không** vào phòng, không `complete`/`no-show` được: giờ phỏng vấn đang chờ chốt lại.
- Request **không** mang `version`: server kiểm tra trạng thái hiện tại của buổi. Màn hình cũ (NTD vừa dời giờ mà ứng viên chưa tải lại) sẽ được xử lý bằng thông báo realtime ở bước sau; trước mắt email dời lịch báo ngay cho ứng viên.

### 4.4. Nhiều vòng phỏng vấn

Không có bảng "vòng" riêng: **mỗi buổi là một dòng `interviews`**, cột `round_no` cho biết buổi thuộc vòng mấy, `round_title` (tùy chọn) đặt tên vòng. Đánh giá, đề xuất giờ, nhật ký gọi đều treo vào từng buổi.

```
applications (đơn #15)
 └── interviews (mỗi dòng = 1 buổi, có round_no, round_title)
      ├── interview_feedbacks            (0–1 / buổi — chỉ buổi COMPLETED)
      ├── interview_reschedule_requests  (0–n / buổi)
      └── interview_call_events          (0–n / buổi)
```

**Đánh số vòng** (IR-10): `round_no` = số buổi `COMPLETED` của đơn + 1. Buổi không diễn ra (`DECLINED`, `CANCELLED`, `NO_SHOW`) không làm tăng số vòng → NTD tạo lại thì buổi mới vẫn cùng vòng.

**Sang vòng sau**: NTD đánh giá buổi `COMPLETED` với `nextStep = NEXT_ROUND` (IR-55) → đơn giữ `INTERVIEW`, FE mở form "Mời phỏng vấn vòng N+1". Hệ thống không biết trước tin có bao nhiêu vòng; NTD dừng ở vòng nào thì chọn `OFFER` / `REJECT` ở vòng đó.

Ví dụ đơn #15 — vòng 1 ứng viên từ chối vì bận, NTD hẹn lại, đạt; vòng 2 đạt → `OFFER`:

| `interviews.id` | `round_no` | `round_title` | `type` | `status` | `scheduled_at` | Đánh giá |
| --- | --- | --- | --- | --- | --- | --- |
| 31 | 1 | Phỏng vấn HR | ONLINE | `DECLINED` | 20/10 09:00 | — |
| 34 | 1 | Phỏng vấn HR | ONLINE | `COMPLETED` | 22/10 15:00 | PASS, `NEXT_ROUND` |
| 40 | 2 | Phỏng vấn kỹ thuật | ONSITE | `COMPLETED` | 25/10 09:00 | PASS, `OFFER` → đơn `OFFER` |

Đọc các vòng của đơn: `SELECT … FROM interviews WHERE application_id = :id ORDER BY round_no, created_at`. FE hiển thị dạng timeline nhóm theo `round_no`:

```
Vòng 1 · Phỏng vấn HR
   ✗ 20/10 09:00 — Ứng viên từ chối tham gia ("trùng lịch thi")
   ✓ 22/10 15:00 — Hoàn thành · PASS (KT 3, GT 5)
Vòng 2 · Phỏng vấn kỹ thuật
   ✓ 25/10 09:00 — Hoàn thành · PASS → OFFER
```

Khi tạo lại buổi cho cùng vòng, FE điền sẵn `round_title` từ buổi trước của vòng đó.

Không làm bảng `interview_rounds` (vòng → các lần hẹn) vì dữ liệu riêng của vòng chỉ có số thứ tự và tên; bảng riêng chỉ đáng làm khi có **quy trình vòng cấu hình sẵn theo tin** (ví dụ tin A luôn 3 vòng HR → Kỹ thuật → Giám đốc) — ngoài phạm vi đợt 1.

### 4.5. Flow nhiều vòng — step by step

Ví dụ xuyên suốt: đơn #15 (Java Developer), 3 vòng, có từ chối rồi hẹn lại, đề xuất đổi giờ, và quyết định sau.

```
Trạng thái đơn:  REVIEWING ──► INTERVIEW ─────────────────────────────────────► OFFER
                              (giữ nguyên INTERVIEW suốt các vòng)

Vòng 1 (HR, online):        buổi #31 DECLINED → buổi #34 COMPLETED → PASS · NEXT_ROUND
Vòng 2 (Kỹ thuật, onsite):  buổi #40 (đề xuất giờ) → COMPLETED → PASS · NEXT_ROUND
Vòng 3 (Giám đốc, online):  buổi #45 COMPLETED → PASS · DECIDE_LATER → sửa thành OFFER
```

Bốn luật:
- Mỗi lúc chỉ **một buổi đang mở** → vòng sau chỉ tạo được khi buổi vòng trước đã kết thúc (IR-03).
- Buổi mới nhất đã `COMPLETED` thì phải **đánh giá `NEXT_ROUND`** mới tạo được vòng sau; buổi không diễn ra thì hẹn lại ngay, không cần đánh giá (IR-14).
- **Số vòng = số buổi `COMPLETED` + 1** (IR-10).
- Đơn chỉ đổi trạng thái **2 lần**: tạo buổi đầu tiên (→ `INTERVIEW`, IR-11) và NTD chốt kết quả cuối (→ `OFFER` / `REJECTED`, IR-55). Giữa các vòng đơn luôn ở `INTERVIEW`.

**Vòng 1 — Phỏng vấn HR (online)**

| Bước | Ai | Làm gì / API | Dữ liệu | Email |
| --- | --- | --- | --- | --- |
| 1 | NTD | Đơn đang `REVIEWING` → "Mời phỏng vấn": Online, 09:00 20/10, 45 phút, "Phỏng vấn HR". `POST /employer/applications/15/interviews` | Chưa có buổi `COMPLETED` → `round_no = 1`. Thêm buổi **#31** `SCHEDULED`. Đơn `REVIEWING → INTERVIEW` | Ứng viên: `INTERVIEW_INVITED` (không kèm email đổi trạng thái đơn) |
| 2 | Ứng viên | "Từ chối tham gia" — "Hôm đó em đi công tác". `POST /interviews/31/decline` | #31 → `DECLINED`. **Đơn vẫn `INTERVIEW`** | NTD: `INTERVIEW_DECLINED` |
| 3 | NTD | "Mời phỏng vấn" lại, FE điền sẵn "Phỏng vấn HR"; chọn 15:00 22/10 | Vẫn chưa có buổi `COMPLETED` → **vẫn `round_no = 1`**. Thêm **#34** `SCHEDULED`. Đơn không đổi | Ứng viên: `INTERVIEW_INVITED` |
| 4 | Ứng viên | Xác nhận. `POST /interviews/34/confirm` | #34 → `CONFIRMED` | NTD: `INTERVIEW_CONFIRMED` |
| 5 | Job | 14:00 22/10 nhắc lịch | `reminder_sent_at` | Cả hai: `INTERVIEW_REMINDER_*` |
| 6 | Cả hai | 14:50 NTD "Vào phòng" (tạo phòng), 14:55 ứng viên vào; rớt mạng → "Vào lại" (token mới, cùng phòng) | `*_joined_at`, nhật ký `interview_call_events` | — |
| 7 | NTD | "Hoàn thành". `POST /employer/interviews/34/complete` | #34 → `COMPLETED`; sau commit đóng phòng, đối soát | — |
| 8 | NTD | Đánh giá PASS, **Sang vòng sau**. `PUT /employer/interviews/34/feedback {result:PASS, nextStep:NEXT_ROUND}` | Feedback #34. Đơn **không đổi**. Response `nextRoundNo: 2` → FE mở form vòng 2 | — (ứng viên không thấy đánh giá) |

**Vòng 2 — Phỏng vấn kỹ thuật (trực tiếp)**

| Bước | Ai | Làm gì / API | Dữ liệu | Email |
| --- | --- | --- | --- | --- |
| 9 | NTD | Onsite, 09:00 25/10, 60 phút, địa điểm + liên hệ, "Phỏng vấn kỹ thuật" | Không còn buổi mở ✓; 1 buổi `COMPLETED` → `round_no = 2`. Thêm **#40** `SCHEDULED` | Ứng viên: `INTERVIEW_INVITED` |
| 10 | Ứng viên | Đề xuất 09:00 và 14:00 26/10 — "Sáng 25 em thi". `POST /interviews/40/reschedule-request` | Đề xuất `PENDING`; #40 → `RESCHEDULE_REQUESTED` (hiện ở "Chờ bạn xử lý") | NTD: `INTERVIEW_RESCHEDULE_REQUESTED` |
| 11 | NTD | Chọn 14:00 26/10. `POST /employer/interviews/40/reschedule-request/accept` | #40 → `CONFIRMED` giờ mới; đề xuất `ACCEPTED` | Ứng viên: `INTERVIEW_RESCHEDULE_ACCEPTED` |
| 12 | — | 13:00 nhắc lịch → 14:00 phỏng vấn tại văn phòng (không có nút "Vào phòng") | — | Cả hai: nhắc lịch |
| 13 | NTD | "Hoàn thành" → đánh giá PASS, `NEXT_ROUND` | #40 `COMPLETED`, feedback. Đơn vẫn `INTERVIEW`; `nextRoundNo: 3` | — |

**Vòng 3 — Gặp giám đốc (online)**

| Bước | Ai | Làm gì / API | Dữ liệu | Email |
| --- | --- | --- | --- | --- |
| 14 | Cả hai | Tạo **#45** (2 buổi `COMPLETED` → `round_no = 3`) → xác nhận → nhắc lịch → phỏng vấn → "Hoàn thành" | #45 `COMPLETED` | Như vòng 1 |
| 15 | NTD | Đánh giá PASS, **Quyết định sau** (muốn so sánh ứng viên khác). `nextStep: DECIDE_LATER` | Feedback, `applied_to_application_at = null`. Đơn vẫn `INTERVIEW`; đơn hiện "Chờ quyết định" (mục 5.12) | — |
| 16 | NTD | 2 ngày sau sửa đánh giá: `nextStep: OFFER` (được vì chưa áp và #45 là buổi mới nhất) | Đơn `INTERVIEW → OFFER`, history; `applied_to_application_at = now` → khóa `result` / `nextStep` | Ứng viên: `APPLICATION_STATUS_CHANGED` (có sẵn) |

**Dữ liệu sau cùng**

| `interviews.id` | `round_no` | `round_title` | `type` | `status` | Đánh giá |
| --- | --- | --- | --- | --- | --- |
| 31 | 1 | Phỏng vấn HR | ONLINE | `DECLINED` | — |
| 34 | 1 | Phỏng vấn HR | ONLINE | `COMPLETED` | PASS · `NEXT_ROUND` |
| 40 | 2 | Phỏng vấn kỹ thuật | ONSITE | `COMPLETED` | PASS · `NEXT_ROUND` |
| 45 | 3 | Gặp giám đốc | ONLINE | `COMPLETED` | PASS · `OFFER` (đã áp) |

`application_status_histories` của đơn #15 chỉ có 2 dòng: `REVIEWING → INTERVIEW` và `INTERVIEW → OFFER`.

**Nhánh rẽ giữa chừng**

| Xảy ra | Diễn biến | Đơn | Tiếp theo |
| --- | --- | --- | --- |
| Vòng 2 trượt | FAIL + `REJECT` | → `REJECTED` (`FAILED_INTERVIEW`) | Kết thúc |
| Vòng 2 trượt nhưng chưa muốn loại | FAIL + `DECIDE_LATER` | Giữ `INTERVIEW`, "Chờ quyết định" | NTD sửa thành `REJECT` sau |
| Vòng 2 hoàn thành nhưng chưa đánh giá | — | Giữ `INTERVIEW`, "Chờ đánh giá" | NTD nhập đánh giá |
| Ứng viên vắng mặt vòng 2 | NTD "Vắng mặt" → `NO_SHOW` | Giữ `INTERVIEW`, "Chờ hẹn lại" | Cho cơ hội lại → buổi mới **vẫn vòng 2**; không thì từ chối đơn |
| NTD hủy buổi vòng 2 | `CANCELLED` | Giữ `INTERVIEW`, "Chờ hẹn lại" | Tạo lại vẫn vòng 2 |
| Ứng viên rút đơn khi đang chờ vòng 3 | Buổi đang mở tự hủy (SYSTEM, IR-60) | → `WITHDRAWN` | Kết thúc |
| NTD từ chối đơn bằng dropdown giữa chừng | Buổi đang mở tự hủy (SYSTEM) | → `REJECTED` | Kết thúc |
| NTD chọn "OFFER" trên dropdown khi buổi vòng 3 còn mở | 409 `APPLICATION_HAS_OPEN_INTERVIEW` (IR-100) | Không đổi | Hoàn thành + đánh giá trước |
| NTD sửa đánh giá vòng 1 sau khi đã tạo vòng 2 | 400 `INTERVIEW_FEEDBACK_RESULT_LOCKED` (IR-58) | — | Chỉ sửa điểm / nhận xét |
| NTD tạo vòng 2 khi vòng 1 chưa đánh giá hoặc đánh giá `DECIDE_LATER` | 400 `INTERVIEW_NEXT_ROUND_NOT_DECIDED` (IR-14) | Không đổi | Đánh giá / sửa đánh giá thành `NEXT_ROUND` trước |

---

## 5. Quy tắc nghiệp vụ

### 5.1. Tạo lịch

| Mã | Quy tắc | Vi phạm |
| --- | --- | --- |
| IR-01 | Đơn thuộc tin của NTD | 404 `APPLICATION_NOT_FOUND` |
| IR-02 | Đơn ở `APPLIED`, `REVIEWING` hoặc `INTERVIEW` | 400 `INTERVIEW_APPLICATION_NOT_ELIGIBLE` |
| IR-03 | Đơn chưa có buổi đang mở. Bảo đảm bằng partial unique index | 409 `INTERVIEW_ALREADY_OPEN` |
| IR-04 | `scheduledAt` cách hiện tại ít nhất `min-lead-minutes` (mặc định 10) và không quá `max-schedule-days` (mặc định 60) | 400 `INTERVIEW_TIME_INVALID` |
| IR-05 | `durationMinutes` trong `[15, 240]` | 400 validation |
| IR-06 | `ONSITE`: `address` bắt buộc (`AddressRequest` như tin tuyển dụng, kiểm tra tỉnh / phường qua `AddressService`); đổi địa chỉ thì sửa luôn dòng `addresses` đang gắn với buổi, chuyển `ONLINE` thì bỏ liên kết | 400 `INTERVIEW_LOCATION_REQUIRED` |
| IR-07 | `ONLINE`: VideoSDK phải được cấu hình (`api-key`, `secret`); không nhập URL — phòng tạo khi `join` lần đầu | 503 `INTERVIEW_VIDEO_UNAVAILABLE` |
| IR-08 | `roundTitle` ≤ 100 (tùy chọn), `contactInfo` ≤ 255, `noteForCandidate` ≤ 2000 | 400 validation |
| IR-09 | Trùng lịch: NTD hoặc ứng viên có buổi đang mở giao khung `[start, start + duration)` (loại trừ chính buổi đang sửa) → lỗi kèm **danh sách buổi bị trùng** (mục 5.9), trừ khi `confirmConflict = true` | 409 `INTERVIEW_SCHEDULE_CONFLICT` |
| IR-10 | `round_no` = số buổi `COMPLETED` của đơn + 1 (buổi `DECLINED`/`CANCELLED`/`NO_SHOW` không tính — tạo lại vẫn cùng vòng, mục 4.4); partial unique `(application_id, round_no)` trên các buổi không ở `DECLINED`/`CANCELLED`/`NO_SHOW` | — |
| IR-11 | Đơn chưa ở `INTERVIEW` → chuyển `INTERVIEW` qua `ApplicationStatusService.change(...)` (tác nhân `EMPLOYER`, **không** phát `ApplicationEvent`), set `employer_viewed_at` nếu null. Đây là **đường duy nhất** để đơn vào `INTERVIEW` (IR-101) | — |
| IR-12 | Sau commit: email `INTERVIEW_INVITED` cho ứng viên. Không phát `ApplicationEvent(STATUS_CHANGED)` ở IR-11 để ứng viên không nhận 2 email | — |
| IR-13 | Nếu `scheduled_at − now ≤ reminder-minutes-before` → set `reminder_sent_at = now` ngay (email mời đã đủ, không gửi nhắc lịch ngay sau đó) | — |
| IR-14 | Buổi mới nhất của đơn (theo `created_at`) ở `COMPLETED` → phải có đánh giá `nextStep = NEXT_ROUND`. Buổi mới nhất `DECLINED` / `CANCELLED` / `NO_SHOW` hoặc đơn chưa có buổi nào → không cần. Nhờ vậy khi đã có vòng sau, đánh giá vòng trước luôn là `NEXT_ROUND` — không còn đánh giá `OFFER` / `REJECT` "muộn" bị bỏ qua âm thầm ở IR-58 | 400 `INTERVIEW_NEXT_ROUND_NOT_DECIDED` |

Buổi `RESCHEDULE_REQUESTED` vẫn tính ở giờ cũ khi kiểm tra trùng lịch, cho tới khi giờ được chốt lại.

### 5.2. Sửa / dời lịch (NTD)

| Mã | Quy tắc |
| --- | --- |
| IR-20 | Chỉ sửa buổi đang mở |
| IR-21 | Áp lại IR-04 … IR-09 cho giá trị mới |
| IR-22 | Đổi giờ / thời lượng / hình thức → trạng thái về `SCHEDULED`, xóa `confirmed_at`, `reminder_sent_at` (áp lại IR-13), email `INTERVIEW_RESCHEDULED`. Chỉ sửa tên vòng / ghi chú / địa điểm / liên hệ → giữ trạng thái, email `INTERVIEW_UPDATED` |
| IR-23 | Đổi giờ / thời lượng / hình thức khi **đã có phòng** → set `videosdk_room_id = NULL`, `room_closed_at = NULL`, sau commit kết thúc + vô hiệu phòng cũ. Lần `join` sau tạo phòng mới (phòng cũ đã gắn `autoCloseConfig` theo giờ cũ, giữ lại sẽ tự đóng sai giờ) |

### 5.3. Ứng viên phản hồi

| Mã | Quy tắc |
| --- | --- |
| IR-30 | Xác nhận → `CONFIRMED`, `confirmed_at = now`, email `INTERVIEW_CONFIRMED` cho NTD |
| IR-31 | **Từ chối tham gia** (`reason` ≤ 500) từ `SCHEDULED`, `CONFIRMED` hoặc `RESCHEDULE_REQUESTED`, khi `now < scheduled_at + duration` → `DECLINED`, lưu `decline_reason`; đề xuất đang chờ (nếu có) → `CLOSED`; có phòng → kết thúc phòng sau commit. Email `INTERVIEW_DECLINED` cho NTD (nêu rõ ứng viên đã xác nhận trước đó hay chưa). Đơn **không** tự chuyển `REJECTED`; NTD tự quyết (tạo lịch khác hoặc từ chối đơn). Ứng viên muốn phỏng vấn nhưng bận giờ này thì dùng đề xuất giờ khác (5.7) |
| IR-32 | (Bỏ — gộp vào IR-31. Ứng viên không còn API `cancel`) |

### 5.4. Vào phòng online (`join`)

| Mã | Quy tắc | Vi phạm |
| --- | --- | --- |
| IR-40 | Người gọi là NTD hoặc ứng viên của buổi | 404 |
| IR-41 | Buổi `ONLINE` | 400 `INTERVIEW_NOT_ONLINE` |
| IR-42 | Buổi ở `SCHEDULED` hoặc `CONFIRMED` | 400 `INTERVIEW_INVALID_STATUS_TRANSITION` |
| IR-43 | `now` trong khung vào phòng (mặc định sớm 10 phút, trễ 30 phút sau giờ kết thúc). Gọi lại `join` bao nhiêu lần cũng được trong khung — đây là đường **vào lại sau khi rớt mạng** | 400 `INTERVIEW_JOIN_TOO_EARLY` / `INTERVIEW_JOIN_CLOSED` |
| IR-44 | Chưa có `videosdk_room_id` → **ngoài transaction** gọi VideoSDK tạo phòng (kèm `autoCloseConfig`, webhook), rồi `UPDATE interviews SET videosdk_room_id = :new WHERE id = :id AND videosdk_room_id IS NULL`. Cập nhật 0 dòng → bên kia đã tạo trước: vô hiệu phòng thừa của mình (sau, lỗi chỉ log), đọc lại `roomId` của bên thắng. Tạo phòng không tốn credit nên phòng thừa vô hại | 503 `INTERVIEW_VIDEO_UNAVAILABLE` nếu VideoSDK lỗi |
| IR-45 | Cấp token (mục 7.2): `version: 2`, `roles: ["rtc"]`, `roomId`, `participantId = userId`, hết hạn = `joinClosesAt` | — |
| IR-46 | Ghi `employer_joined_at` / `candidate_joined_at` nếu null bằng UPDATE có điều kiện (không chờ webhook — bài học Mono). Nghĩa là "đã lấy token"; có thực sự vào phòng hay không xem ở nhật ký webhook / đối soát | — |
| IR-47 | Response kèm `serverTime` để FE đếm ngược theo giờ server | — |

### 5.5. Kết thúc & đánh giá

| Mã | Quy tắc | Vi phạm |
| --- | --- | --- |
| IR-50 | `complete` / `no-show` chỉ khi buổi `SCHEDULED`/`CONFIRMED` và `now ≥ scheduled_at` | 400 `INTERVIEW_NOT_STARTED` |
| IR-51 | Sau commit (`InterviewRoomListener`): kết thúc session + vô hiệu phòng (nếu có), set `room_closed_at`; sau đó đối soát số liệu gọi bằng `GET /v2/sessions` (mục 7.4) | Lỗi chỉ log |
| IR-52 | Đánh giá chỉ cho buổi `COMPLETED`; mỗi buổi tối đa 1 đánh giá; `PUT` để tạo hoặc sửa | 400 `INTERVIEW_FEEDBACK_NOT_ALLOWED` |
| IR-53 | Điểm `technicalScore`, `communicationScore` bắt buộc, `englishScore` tùy chọn, thang 1–5; `comment` ≤ 3000; `result` PASS/FAIL; `nextStep` bắt buộc | 400 validation |
| IR-54 | `nextStep` phải hợp với `result`: `NEXT_ROUND`, `OFFER` chỉ đi với PASS; `REJECT` chỉ đi với FAIL; `DECIDE_LATER` đi với cả hai | 400 `INTERVIEW_FEEDBACK_NEXT_STEP_INVALID` |
| IR-55 | Áp vào đơn (chỉ khi đơn đang `INTERVIEW`), gọi `ApplicationStatusService.change(...)`, có phát `ApplicationEvent` (ứng viên nhận email như hiện tại), set `feedback.applied_to_application_at = now`:<br>• `OFFER` → đơn `OFFER`<br>• `REJECT` → đơn `REJECTED` với lý do `FAILED_INTERVIEW` (kiểm tra có trong seed `APPLICATION_REJECTION_REASON`), `rejection_shared` theo `shareResultWithCandidate`<br>• `NEXT_ROUND` → đơn giữ `INTERVIEW`; response `nextRoundNo = round_no + 1` để FE mở form "Mời phỏng vấn vòng N+1"<br>• `DECIDE_LATER` → đơn giữ `INTERVIEW` (ví dụ chờ so sánh ứng viên khác) | — |
| IR-56 | Ứng viên không thấy đánh giá, chỉ thấy trạng thái đơn | — |
| IR-57 | `OFFER` / `REJECT` khi đơn không còn ở `INTERVIEW` (ví dụ NTD đã từ chối tay) → vẫn lưu đánh giá, không đổi đơn; response `applicationUpdated = false` để FE báo NTD | — |
| IR-58 | Sửa đánh giá: luôn sửa được điểm và nhận xét. `result` / `nextStep` chỉ sửa được khi đánh giá **chưa áp vào đơn** (`applied_to_application_at` null) **và** đơn chưa có buổi nào tạo sau buổi này. Ví dụ `DECIDE_LATER` → sau đó đổi thành `OFFER` thì áp vào đơn lúc đổi | 400 `INTERVIEW_FEEDBACK_RESULT_LOCKED` |

### 5.6. Đơn kết thúc khi còn buổi đang mở

| Mã | Quy tắc |
| --- | --- |
| IR-60 | Đơn chuyển `REJECTED`, `WITHDRAWN`, `HIRED` (bất kể từ API nào) → buổi đang mở của đơn chuyển `CANCELLED`, `cancelled_by = SYSTEM`, `cancel_reason = APPLICATION_CLOSED`; đề xuất đang chờ (nếu có) chuyển `CLOSED`. Cùng transaction (`ApplicationClosedListener` là `@EventListener` đồng bộ, lọc theo `application.getStatus().isTerminal()` vì `ApplicationEvent(STATUS_CHANGED)` cũng phát khi `APPLIED → REVIEWING`) |
| IR-61 | Không gửi email hủy riêng cho IR-60 (các bên đã nhận email rút đơn / từ chối); kết thúc phòng VideoSDK sau commit |

### 5.7. Ứng viên đề xuất giờ khác

**Ứng viên gửi đề xuất**

| Mã | Quy tắc | Vi phạm |
| --- | --- | --- |
| IR-70 | Buổi ở `SCHEDULED` hoặc `CONFIRMED`, và `now < scheduled_at` (buổi đã bắt đầu thì không đề xuất được) | 400 `INTERVIEW_RESCHEDULE_NOT_ALLOWED` |
| IR-71 | `proposedTimes`: 1–3 giờ, không trùng nhau, không trùng giờ hiện tại; mỗi giờ thỏa IR-04 | 400 `INTERVIEW_TIME_INVALID` |
| IR-72 | `reason` bắt buộc, ≤ 500 (NTD cần biết vì sao đổi) | 400 validation |
| IR-73 | Mỗi buổi tối đa `max-reschedule-requests` lần đề xuất (mặc định 2, đếm mọi đề xuất kể cả đã rút) — chống đổi qua đổi lại | 400 `INTERVIEW_RESCHEDULE_LIMIT_REACHED` |
| IR-74 | Mỗi buổi chỉ một đề xuất `PENDING` (partial unique index) | 409 `INTERVIEW_RESCHEDULE_PENDING` |
| IR-75 | Trùng lịch với buổi đang mở khác của **chính ứng viên** → lỗi kèm danh sách buổi trùng, trừ khi `confirmConflict = true` (Mono `validateJobSeekerProposalConflicts`) | 409 `INTERVIEW_SCHEDULE_CONFLICT` |
| IR-76 | Lưu đề xuất `PENDING` kèm `from_status` và `original_scheduled_at`; buổi → `RESCHEDULE_REQUESTED`; sau commit email `INTERVIEW_RESCHEDULE_REQUESTED` cho NTD | — |
| IR-77 | Ứng viên rút đề xuất `PENDING` → đề xuất `WITHDRAWN`; buổi về `from_status` (đã xác nhận thì vẫn là `CONFIRMED`). Không gửi email | 400 `INTERVIEW_RESCHEDULE_NOT_PENDING` |

**NTD xử lý đề xuất**

| Mã | Quy tắc | Vi phạm |
| --- | --- | --- |
| IR-80 | **Chọn giờ**: `selectedTime` phải nằm trong `proposedTimes` và vẫn thỏa IR-04 lúc chọn; kiểm tra trùng lịch NTD (`confirmConflict`). Kết quả: `scheduled_at = selectedTime`, buổi → `CONFIRMED` (giờ do ứng viên đề xuất nên coi như đã xác nhận), `confirmed_at = now`, áp lại IR-13 và IR-23; đề xuất → `ACCEPTED`, lưu `selected_time`, `responded_by`, `responded_at`. Email `INTERVIEW_RESCHEDULE_ACCEPTED` cho ứng viên | 400 `INTERVIEW_TIME_INVALID`, 409 `INTERVIEW_SCHEDULE_CONFLICT` |
| IR-81 | **Từ chối đề xuất, giữ giờ cũ**: `note` tùy chọn ≤ 500; giờ cũ phải còn thỏa `now < scheduled_at`, nếu không thì NTD phải dời lịch (IR-82) hoặc hủy. Buổi → `SCHEDULED` (ứng viên phải xác nhận lại hoặc đề xuất tiếp nếu còn lượt); đề xuất → `REJECTED`. Email `INTERVIEW_RESCHEDULE_REJECTED` cho ứng viên | 400 `INTERVIEW_TIME_INVALID` |
| IR-82 | **Dời sang giờ khác hẳn**: NTD dùng API sửa lịch (5.2) khi buổi đang `RESCHEDULE_REQUESTED` → đề xuất → `CLOSED`, buổi → `SCHEDULED`, email `INTERVIEW_RESCHEDULED` | — |
| IR-83 | NTD hủy hoặc ứng viên từ chối tham gia khi đang có đề xuất → đề xuất → `CLOSED` | — |
| IR-84 | Không tự hết hạn đề xuất: NTD không xử lý thì buổi đứng ở `RESCHEDULE_REQUESTED`; buổi này nằm trong bộ lọc `needsAction` của NTD | — |

### 5.8. Đổi trạng thái đơn bằng tay (sửa module `application`)

| Mã | Quy tắc | Vi phạm |
| --- | --- | --- |
| IR-100 | `ApplicationStatusService.change(...)` chặn chuyển sang `OFFER` khi đơn còn buổi đang mở (`interviewRepository.existsOpenByApplicationId`). IR-55 không bị ảnh hưởng vì lúc đó buổi vừa `COMPLETED` | 409 `APPLICATION_HAS_OPEN_INTERVIEW` |
| IR-101 | Bỏ `INTERVIEW` khỏi `ApplicationStatus.employerTargets()`: `APPLIED → {REVIEWING, REJECTED}`, `REVIEWING → {REJECTED}`. Đơn vào `INTERVIEW` chỉ qua tạo lịch (IR-11) — tránh email "vào vòng phỏng vấn" mà không có lịch, và tránh 2 email cho cùng một việc. NTD phỏng vấn ngoài hệ thống thì tạo buổi `ONSITE` để ghi lại | 400 `APPLICATION_INVALID_STATUS_TRANSITION` |
| IR-102 | `INTERVIEW → REJECTED` bằng tay vẫn cho phép; buổi đang mở tự hủy theo IR-60 | — |

`allowedNextStatuses` trong `ApplicationResponse` tự đổi theo `employerTargets()`. IR-11 / IR-55 làm tăng `Application.version` → FE tải lại đơn sau khi tạo lịch hoặc đánh giá.

### 5.9. Trùng lịch — chỉ rõ buổi bị trùng

Một service dùng chung `InterviewConflictService.find(employerId, candidateId, start, end, excludeInterviewId)` cho IR-09, IR-21, IR-75, IR-80. Query: buổi đang mở có `employer_id = :e OR candidate_id = :c` và `scheduled_at < :end AND scheduled_at + duration > :start`.

409 trả `data = { conflicts: [InterviewConflictResponse] }` (cần thêm field `data` vào `BaseException` và để `GlobalExceptionHandler` dùng `ApiResponse.error(message, status, data)` đã có sẵn).

| Trường | Buổi của chính NTD (`side = EMPLOYER`), hoặc của ứng viên với **cùng NTD** | Buổi của ứng viên với **NTD khác** (`side = CANDIDATE`) | Ứng viên xem (IR-75) |
| --- | --- | --- | --- |
| `side`, `startAt`, `endAt`, `status`, `type` | ✓ | ✓ | ✓ |
| `interviewId`, `roundNo` | ✓ | ✗ | ✓ |
| `candidateName`, `postTitle` | ✓ | ✗ | `postTitle` ✓ |
| `companyName` | — | ✗ | ✓ |

NTD thấy rõ **buổi nào, giờ nào** bị trùng; riêng lịch của ứng viên ở công ty khác chỉ hiện khung giờ (không lộ tên công ty / vị trí ứng tuyển của ứng viên cho đối thủ). FE hiển thị: "Bạn đã có buổi phỏng vấn Nguyễn Văn A — Java Dev (vòng 1) 09:00–09:45" / "Ứng viên có lịch phỏng vấn khác 09:30–10:30".

### 5.10. Nhắc lịch qua email

| Mã | Quy tắc |
| --- | --- |
| IR-90 | `InterviewScheduler` chạy mỗi `scheduler-interval` (mặc định 5 phút). Lấy buổi `SCHEDULED`/`CONFIRMED`, `reminder_sent_at IS NULL`, `now < scheduled_at ≤ now + reminder-minutes-before` (mặc định 60) |
| IR-91 | Giành quyền gửi bằng `UPDATE interviews SET reminder_sent_at = now WHERE id = :id AND reminder_sent_at IS NULL` (chỉ gửi khi cập nhật được 1 dòng) → không gửi trùng khi job chạy chồng; không bump `version` |
| IR-92 | Gửi `INTERVIEW_REMINDER` cho cả ứng viên và NTD theo ngôn ngữ từng người. Buổi `SCHEDULED`: email ứng viên nhắc thêm "bạn chưa xác nhận lịch". `ONLINE`: kèm giờ mở nút "Vào phòng" |
| IR-93 | Không nhắc buổi `RESCHEDULE_REQUESTED` (giờ chưa chốt). Đổi giờ / chọn giờ đề xuất → reset `reminder_sent_at` (IR-22, IR-80) rồi áp IR-13 |
| IR-94 | App tắt qua giờ nhắc → lần chạy kế tiếp vẫn gửi nếu buổi chưa bắt đầu; đã bắt đầu thì bỏ qua |

### 5.11. Đóng phòng quá giờ

| Mã | Quy tắc |
| --- | --- |
| IR-95 | Cùng job: buổi có `videosdk_room_id`, `room_closed_at IS NULL`, `now > joinClosesAt` (bất kể trạng thái) → `sessions/end` + `rooms/deactivate`, set `room_closed_at`, đối soát số liệu (mục 7.4). Không đổi trạng thái buổi (NTD tự `complete`/`no-show`) |
| IR-96 | Lỗi VideoSDK → để nguyên `room_closed_at = NULL`, lần chạy sau thử lại |

### 5.12. Tóm tắt phỏng vấn trên đơn ứng tuyển

| Mã | Quy tắc |
| --- | --- |
| IR-113 | `ApplicationResponse` (phía NTD) có `interviewSummary { currentRoundNo, completedRounds, openInterviewId, latestInterviewId, latestInterviewStatus }` để danh sách và chi tiết đơn hiện nhãn mà không phải gọi API interview riêng. Chỉ trả dữ liệu thô; NTD lọc đơn theo `statuses`, lọc buổi theo `statuses` / `needsAction` |

Phụ thuộc: phần này nằm ở module `application` nhưng đọc bảng `interviews` (như IR-100) — dùng query trong `ApplicationRepository` / `InterviewRepository`, không inject service bên interview.

---

## 6. Mô hình dữ liệu

### 6.1. Bảng `interviews`

| Cột | Kiểu | Ràng buộc | Ghi chú |
| --- | --- | --- | --- |
| `id` | `BIGSERIAL` | PK | |
| `application_id` | `BIGINT` | NOT NULL, FK `applications(id)` | |
| `employer_id` | `BIGINT` | NOT NULL, FK `users(id)` | Sao từ `post.employer_id` |
| `candidate_id` | `BIGINT` | NOT NULL, FK `users(id)` | Sao từ `application.candidate_id` |
| `round_no` | `INT` | NOT NULL | IR-10 |
| `round_title` | `VARCHAR(100)` | NULL | Tên vòng, ví dụ "Phỏng vấn kỹ thuật"; null thì FE hiện "Vòng N" |
| `type` | `VARCHAR(20)` | NOT NULL, CHECK `ONSITE`/`ONLINE` | `ONLINE` luôn là VideoSDK |
| `status` | `VARCHAR(30)` | NOT NULL, CHECK enum | |
| `scheduled_at` | `TIMESTAMPTZ` | NOT NULL | |
| `duration_minutes` | `INT` | NOT NULL, CHECK 15–240 | |
| `ends_at` | `TIMESTAMPTZ` | NOT NULL | `scheduled_at + duration_minutes`, entity tự tính khi lưu — để query trùng lịch, `needsAction`, đóng phòng quá giờ không phải cộng interval |
| `address_id` | `BIGINT` FK → `addresses` | NULL | `ONSITE` |
| `contact_info` | `VARCHAR(255)` | NULL | Người liên hệ / SĐT khi đến |
| `note_for_candidate` | `TEXT` | NULL | ≤ 2000 |
| `confirmed_at` | `TIMESTAMPTZ` | NULL | |
| `decline_reason` | `VARCHAR(500)` | NULL | |
| `declined_after_confirm` | `BOOLEAN` | NOT NULL DEFAULT false | Từ chối khi đã `CONFIRMED` (để email / thống kê) |
| `cancelled_by` | `VARCHAR(20)` | NULL, CHECK `EMPLOYER`/`SYSTEM` | |
| `cancel_reason` | `VARCHAR(500)` | NULL | |
| `ended_at` | `TIMESTAMPTZ` | NULL | Lúc NTD đánh dấu `COMPLETED`/`NO_SHOW` |
| `reminder_sent_at` | `TIMESTAMPTZ` | NULL | IR-13, IR-90 … IR-93 |
| `videosdk_room_id` | `VARCHAR(100)` | NULL, UNIQUE | Tạo ở `join` đầu tiên; xóa khi đổi giờ (IR-23) |
| `room_closed_at` | `TIMESTAMPTZ` | NULL | Đã gọi `sessions/end` + `deactivate` |
| `employer_joined_at`, `candidate_joined_at` | `TIMESTAMPTZ` | NULL | Lần đầu vào phòng (API `join` hoặc webhook) |
| `call_started_at`, `call_ended_at` | `TIMESTAMPTZ` | NULL | Phiên đầu tiên bắt đầu / phiên cuối kết thúc |
| `call_duration_seconds` | `BIGINT` | NOT NULL DEFAULT 0 | Tổng thời lượng các phiên |
| `employer_attended_seconds`, `candidate_attended_seconds` | `BIGINT` | NOT NULL DEFAULT 0 | Thời gian từng người thực sự ở trong phòng (cộng các đoạn giữa các lần rớt mạng) |
| `both_attended_seconds` | `BIGINT` | NOT NULL DEFAULT 0 | Thời gian hai bên cùng có mặt — số NTD cần nhất khi cân nhắc `NO_SHOW` |
| `call_synced_at` | `TIMESTAMPTZ` | NULL | Lần đối soát gần nhất bằng API sessions |
| `version` | `BIGINT` | NOT NULL DEFAULT 0 | `@Version` — chỉ REST nghiệp vụ dùng; webhook / job ghi bằng UPDATE trực tiếp |
| audit, `is_deleted` | | | `SoftDeleteEntity` |

Index:

| Tên | Định nghĩa | Dùng cho |
| --- | --- | --- |
| `uk_interviews_open_application` | `UNIQUE (application_id) WHERE status IN ('SCHEDULED','CONFIRMED','RESCHEDULE_REQUESTED') AND NOT is_deleted` | IR-03 |
| `uk_interviews_round` | `UNIQUE (application_id, round_no) WHERE status NOT IN ('DECLINED','CANCELLED','NO_SHOW') AND NOT is_deleted` | IR-10 — mỗi vòng tối đa một buổi đang mở hoặc đã hoàn thành |
| `idx_interviews_employer_time` | `(employer_id, scheduled_at)` | Danh sách, trùng lịch NTD |
| `idx_interviews_candidate_time` | `(candidate_id, scheduled_at)` | Danh sách, trùng lịch ứng viên |
| `idx_interviews_reminder` | `(scheduled_at) WHERE reminder_sent_at IS NULL AND status IN ('SCHEDULED','CONFIRMED')` | IR-90 |
| `idx_interviews_room_open` | `(ends_at) WHERE videosdk_room_id IS NOT NULL AND room_closed_at IS NULL` | IR-95 |

### 6.2. Bảng `interview_reschedule_requests`

Bảng riêng thay vì cột JSON trên `interviews` như Mono (`proposedScheduledTimes`): giữ được lịch sử các lần đề xuất, đếm lượt (IR-73) bằng `COUNT`, không cần bảng event log.

| Cột | Kiểu | Ràng buộc | Ghi chú |
| --- | --- | --- | --- |
| `id` | `BIGSERIAL` | PK | |
| `interview_id` | `BIGINT` | NOT NULL, FK `interviews(id)` | |
| `proposed_times` | `TIMESTAMPTZ[]` | NOT NULL | 1–3 phần tử |
| `reason` | `VARCHAR(500)` | NOT NULL | |
| `from_status` | `VARCHAR(30)` | NOT NULL | `SCHEDULED`/`CONFIRMED` — để khôi phục khi rút (IR-77) |
| `original_scheduled_at` | `TIMESTAMPTZ` | NOT NULL | Giờ cũ lúc đề xuất, để hiển thị lịch sử |
| `status` | `VARCHAR(20)` | NOT NULL, CHECK `PENDING`/`ACCEPTED`/`REJECTED`/`WITHDRAWN`/`CLOSED` | |
| `selected_time` | `TIMESTAMPTZ` | NULL | Khi `ACCEPTED` |
| `response_note` | `VARCHAR(500)` | NULL | Lời nhắn của NTD khi từ chối |
| `responded_by` | `BIGINT` | NULL, FK `users(id)` | |
| `responded_at` | `TIMESTAMPTZ` | NULL | |
| audit | | | `created_at` = lúc đề xuất |

Index: `uk_reschedule_pending UNIQUE (interview_id) WHERE status = 'PENDING'` (IR-74); `(interview_id, created_at)`.

Entity map `proposed_times` sang `List<Instant>` bằng `@JdbcTypeCode(SqlTypes.ARRAY)` (Hibernate 6.6 của Boot 3.5 hỗ trợ). Nếu map không ổn thì đổi sang bảng con `interview_reschedule_request_times(request_id, proposed_at)`.

### 6.3. Bảng `interview_feedbacks`

| Cột | Kiểu | Ràng buộc |
| --- | --- | --- |
| `id` | `BIGSERIAL` | PK |
| `interview_id` | `BIGINT` | NOT NULL, UNIQUE, FK `interviews(id)` |
| `author_id` | `BIGINT` | NOT NULL, FK `users(id)` |
| `technical_score`, `communication_score` | `SMALLINT` | NOT NULL, CHECK 1–5 |
| `english_score` | `SMALLINT` | NULL, CHECK 1–5 |
| `comment` | `TEXT` | NULL |
| `result` | `VARCHAR(10)` | NOT NULL, CHECK `PASS`/`FAIL` |
| `next_step` | `VARCHAR(20)` | NOT NULL, CHECK `NEXT_ROUND`/`OFFER`/`REJECT`/`DECIDE_LATER` (IR-54) |
| `share_result_with_candidate` | `BOOLEAN` | NOT NULL DEFAULT false — dùng khi `REJECT` |
| `applied_to_application_at` | `TIMESTAMPTZ` | NULL — khác null thì khóa `result` / `next_step` (IR-58) |
| audit | | |

### 6.4. Bảng `interview_call_events`

Nhật ký vào / rời phòng từ webhook — để NTD thấy "ứng viên vào 09:01, mất kết nối 09:15, vào lại 09:16" và để tính thời gian có mặt khi chưa đối soát.

| Cột | Kiểu | Ràng buộc | Ghi chú |
| --- | --- | --- | --- |
| `id` | `BIGSERIAL` | PK | |
| `interview_id` | `BIGINT` | NOT NULL, FK `interviews(id)` | |
| `room_id` | `VARCHAR(100)` | NOT NULL | Một buổi có thể qua nhiều phòng (IR-23) |
| `session_id` | `VARCHAR(100)` | NOT NULL | |
| `type` | `VARCHAR(30)` | NOT NULL, CHECK `SESSION_STARTED`/`SESSION_ENDED`/`PARTICIPANT_JOINED`/`PARTICIPANT_LEFT` | |
| `participant_user_id` | `BIGINT` | NULL, FK `users(id)` | Sự kiện participant |
| `reason` | `VARCHAR(100)` | NULL | `participant-left`: `user-left`, `connection-error`, …; `session-ended`: lý do đóng |
| `occurred_at` | `TIMESTAMPTZ` | NOT NULL | Session: `data.start` / `data.end`; participant: lúc nhận webhook (payload không có giờ) |
| `created_at` | `TIMESTAMPTZ` | NOT NULL | |

Index: `uk_call_events_session UNIQUE (session_id, type) WHERE type IN ('SESSION_STARTED','SESSION_ENDED')` (chống trùng sự kiện phiên); `(interview_id, occurred_at)`.

### 6.5. Migration

`0030-create-interviews.yaml` (4 bảng), SQL thuần như `0027-create-applications.yaml`. Thêm vào `db.changelog-master.yaml`.

---

## 7. Tích hợp VideoSDK

### 7.1. Cấu hình

```yaml
app:
  videosdk:
    api-key: ${VIDEOSDK_API_KEY:}
    secret: ${VIDEOSDK_SECRET:}
    base-url: ${VIDEOSDK_BASE_URL:https://api.videosdk.live}
    webhook-url: ${VIDEOSDK_WEBHOOK_URL:}        # để trống khi chạy local → tạo phòng không kèm webhook
    webhook-secret: ${VIDEOSDK_WEBHOOK_SECRET:}  # chuỗi ngẫu nhiên ≥ 32 ký tự, lớp bảo vệ thứ hai trên path
    verify-signature: ${VIDEOSDK_VERIFY_SIGNATURE:true}
    timeout: ${VIDEOSDK_TIMEOUT:5s}
  interview:
    min-lead-minutes: ${APP_INTERVIEW_MIN_LEAD_MINUTES:10}
    max-schedule-days: ${APP_INTERVIEW_MAX_SCHEDULE_DAYS:60}
    join-early-minutes: ${APP_INTERVIEW_JOIN_EARLY_MINUTES:10}
    join-late-minutes: ${APP_INTERVIEW_JOIN_LATE_MINUTES:30}
    max-reschedule-requests: ${APP_INTERVIEW_MAX_RESCHEDULE_REQUESTS:2}
    reminder-minutes-before: ${APP_INTERVIEW_REMINDER_MINUTES_BEFORE:60}
    scheduler-interval: ${APP_INTERVIEW_SCHEDULER_INTERVAL:5m}
    candidate-url: ${APP_INTERVIEW_CANDIDATE_URL:https://web.phhjob.click/interviews}
    employer-url: ${APP_INTERVIEW_EMPLOYER_URL:https://web.phhjob.click/employer/interviews}
```

`api-key` / `secret` để trống → tạo buổi `ONLINE` trả 503 `INTERVIEW_VIDEO_UNAVAILABLE`; `ONSITE` vẫn chạy. Thêm `@EnableScheduling` vào `SmartJobApplication` (hiện mới có `@EnableAsync`).

### 7.2. Gọi API (port từ Mono `VideoSdkServiceImpl`)

| Việc | Request | Mono |
| --- | --- | --- |
| Token gọi API server | JWT HS256 `{apikey, permissions:["allow_join"], version:2, roles:["crawler"]}`, hết hạn 10 phút, gửi ở header `Authorization` (không có `Bearer`) | `generateToken(null, …)` |
| Tạo phòng | `POST /v2/rooms` body `{webhook:{endPoint, events:["session-started","session-ended","participant-joined","participant-left"]}, autoCloseConfig:{type:"session-end-and-deactivate", duration:<phút>}}` → lấy `roomId` | `createRoom()` |
| Kết thúc phiên | `POST /v2/sessions/end` `{roomId}` | `endSession()` |
| Vô hiệu phòng | `POST /v2/rooms/deactivate` `{roomId}` | `inActiveRoom()` |
| Lấy phiên để đối soát | `GET /v2/sessions?roomId=…` → `data[].{id,start,end,participants[].{participantId,timelog[].{start,end}}}` (phân trang `page`, `perPage`) | — |
| Token người dùng | JWT `{apikey, permissions:["allow_join"], version:2, roles:["rtc"], roomId, participantId}` | `generateToken(ulid, interviewId, …)` |

- **`version: 2` là bắt buộc**: thiếu nó thì `roomId`, `participantId`, `roles` trong token bị bỏ qua → token buổi A vào được phòng B. `roles:["rtc"]` không gọi được API server; `roles:["crawler"]` không vào phòng được.
- `autoCloseConfig.duration` = số phút từ lúc tạo phòng tới `joinClosesAt` (làm tròn lên). Mặc định của VideoSDK là 480 phút nếu không gửi. **Spike bước 0** phải xác nhận `duration` tính từ lúc tạo phòng hay lúc phiên bắt đầu, và phòng có bị deactivate khi phiên kết thúc tự nhiên (mọi người rớt mạng) hay chỉ khi hết `duration`.

Khác Mono:

- Dùng `RestClient` của Spring (đã có trong `spring-web`), không cần WebFlux; timeout 5 giây.
- jjwt 0.12 API: `Jwts.builder().claims(map).expiration(...).signWith(Keys.hmacShaKeyFor(secret.getBytes(UTF_8)), Jwts.SIG.HS256)`. jjwt 0.12 yêu cầu key HS256 ≥ 32 byte — kiểm tra độ dài secret VideoSDK lúc khởi động, báo lỗi rõ ràng nếu ngắn (hoặc dùng `SecretKeySpec` trực tiếp).
- `createRoom()` lỗi thì **ném exception** (Mono trả `null` → NPE ở nơi gọi).

### 7.3. Webhook

`POST /api/v1/webhooks/videosdk/{secret}` — `permitAll` trong `SecurityConfig`.

**Xác thực** (Mono không có):
1. `secret` trên path so bằng `MessageDigest.isEqual`, sai → 404.
2. Header `videosdk-signature`: chữ ký RSA-SHA256 (base64) trên body, kiểm bằng public key lấy từ `GET /v2/public/rsa-public-key` (cache trong bộ nhớ, tải lại một lần nếu verify thất bại phòng khi VideoSDK đổi key). Controller đọc **raw body** (`@RequestBody byte[]`) để verify rồi mới parse JSON. Sai chữ ký → 401, log cảnh báo.
   - Ví dụ Node của VideoSDK verify trên `JSON.stringify(body)` chứ không phải raw body → spike bước 0 phải thử. Nếu raw body không khớp mà chuỗi JSON chuẩn hóa lại cũng không khớp, tắt `verify-signature` và chỉ dựa vào secret trên path.

**Phản hồi**: luôn trả `200` cho payload hợp lệ về cú pháp (kể cả phòng không tồn tại / đã bị thay bằng phòng mới) để VideoSDK không gửi lại mãi. Xử lý nhanh, không gọi ra ngoài trong webhook.

Payload: `{webhookType, data:{meetingId, sessionId, participantId, participantName, reason, start, end}}`; `meetingId` là `roomId`. Tìm buổi theo `videosdk_room_id`, nếu không có thì tìm trong `interview_call_events.room_id` (phòng cũ trước khi đổi giờ); không thấy → bỏ qua.

| Sự kiện | Xử lý (idempotent) |
| --- | --- |
| `session-started` | Insert `SESSION_STARTED` (`occurred_at = data.start`), trùng `session_id` → bỏ qua. `UPDATE … SET call_started_at = :start WHERE call_started_at IS NULL` |
| `participant-joined` | `participantId` phải là `employer_id` hoặc `candidate_id` của buổi, ngoài ra bỏ qua. Bỏ qua nếu sự kiện gần nhất của người này trong phiên đã là `JOINED` (chống trùng). Insert `PARTICIPANT_JOINED`; set `*_joined_at` nếu null |
| `participant-left` | Tương tự, bỏ qua nếu sự kiện gần nhất đã là `LEFT`. Insert `PARTICIPANT_LEFT` kèm `reason` (`connection-error` = rớt mạng) |
| `session-ended` | Insert `SESSION_ENDED` (`occurred_at = data.end`), trùng → bỏ qua. Cộng `data.end − data.start` vào `call_duration_seconds`, set `call_ended_at = data.end`; tính lại `*_attended_seconds`, `both_attended_seconds` từ nhật ký của buổi |

Mọi cập nhật lên `interviews` từ webhook là UPDATE trực tiếp có điều kiện → không cần `@Version`/retry, không làm FE dính `INTERVIEW_MODIFIED`.

### 7.4. Rớt mạng & đối soát

**Rớt mạng diễn ra thế nào**

| Tình huống | Điều xảy ra | Hệ thống |
| --- | --- | --- |
| Một bên rớt mạng ngắn | SDK tự kết nối lại (FE hiện "Đang kết nối lại…" theo trạng thái meeting) | Có thể sinh cặp `participant-left (connection-error)` / `participant-joined` |
| Rớt hẳn (đóng tab, mất wifi lâu) | Người kia thấy "Đối phương đã rời phòng, đang chờ…" | `participant-left`; người rớt bấm "Vào lại" → gọi lại `join` (token mới, cùng phòng) — IR-43 |
| Cả hai cùng rớt | Phiên kết thúc; ai vào lại thì mở phiên mới cùng `roomId` | `session-ended` rồi `session-started`; thời lượng cộng dồn các phiên |
| Rớt sau `joinClosesAt` | Không vào lại được (`INTERVIEW_JOIN_CLOSED`) | NTD bấm hoàn thành và ghi chú trong đánh giá |
| NTD rớt và không quay lại | Ứng viên ngồi một mình | Phòng tự đóng ở `joinClosesAt` (autoClose + IR-95); NTD xem nhật ký để quyết định |
| Mở 2 tab cùng tài khoản | Cùng `participantId` vào 2 lần | **Spike bước 0** kiểm tra VideoSDK đá tab cũ hay báo lỗi; FE xử lý tương ứng |

**Đối soát** (`InterviewCallService.syncCallStats(interviewId)`): chạy sau `complete`/`no-show` (IR-51) và khi job đóng phòng (IR-95). Gọi `GET /v2/sessions?roomId=` cho mọi phòng của buổi (phòng hiện tại + phòng cũ trong nhật ký), tính từ `participants[].timelog`:

- `call_duration_seconds` = Σ (`end − start`) các phiên
- `*_attended_seconds` = Σ các đoạn `timelog` của từng người
- `both_attended_seconds` = Σ phần giao nhau giữa các đoạn của hai người
- Ghi đè số liệu từ webhook bằng UPDATE trực tiếp, set `call_synced_at`.

Đối soát bù cho webhook bị mất / đến trễ, và là nguồn số liệu duy nhất khi chạy local không có `webhook-url`. Nhật ký `interview_call_events` vẫn chỉ có khi webhook tới được.

### 7.5. Hợp đồng với FE

BE là wrapper cho mọi thao tác **điều khiển**; riêng **hình và tiếng** đi thẳng từ trình duyệt tới máy chủ media của VideoSDK (đi qua BE thì BE phải gánh băng thông video).

```
              ┌──────── Điều khiển (qua BE – wrapper) ────────┐
FE ──REST──►  SmartHire BE ──REST──► VideoSDK API
              tạo phòng, cấp token, kết thúc phòng, webhook, đối soát
              └────────────────────────────────────────────────┘

              ┌──────── Hình & tiếng (không qua BE) ───────────┐
FE ──WebRTC (React SDK, dùng roomId + token BE cấp)──► VideoSDK media server
              └────────────────────────────────────────────────┘
```

| Việc | FE gọi | BE làm |
| --- | --- | --- |
| Vào phòng / vào lại | `POST /api/v1/interviews/{id}/join` (ứng viên), `POST /api/v1/employer/interviews/{id}/join` (NTD) | Kiểm tra quyền + khung giờ, tạo phòng nếu chưa có, ký token |
| Kết thúc buổi | `POST /api/v1/employer/interviews/{id}/complete` | `sessions/end` → mọi người bị đưa ra khỏi phòng; đối soát |
| Hủy / từ chối tham gia | `.../cancel` (NTD), `.../decline` (ứng viên) | Đóng phòng nếu có |

FE **không** giữ API key / secret, không gọi REST của VideoSDK, không tự tạo phòng.

`POST /join` trả:

```json
{
  "roomId": "abcd-efgh-ijkl",
  "token": "<jwt>",
  "participantId": "42",
  "displayName": "Nguyễn Văn A",
  "joinClosesAt": "2026-10-20T03:45:00Z",
  "serverTime": "2026-10-20T01:52:10Z"
}
```

`displayName`: ứng viên dùng `application.fullName` (tên lúc nộp đơn); NTD dùng "Tên NTD – Tên công ty".

FE dùng `@videosdk.live/react-sdk`: `MeetingProvider` với `config = { meetingId: roomId, participantId, name: displayName, micEnabled, webcamEnabled }` và `token`. Gọi `join` mỗi lần vào phòng (token mới); không lưu token lâu dài.

```tsx
// npm i @videosdk.live/react-sdk
const { roomId, token, participantId, displayName } =
  (await api.post(`/api/v1/interviews/${id}/join`)).data;

<MeetingProvider
  token={token}
  config={{ meetingId: roomId, participantId, name: displayName, micEnabled: true, webcamEnabled: true }}
>
  <InterviewRoom />  {/* useMeeting().join()/leave(), useParticipant() để render video */}
</MeetingProvider>
```

**Giao diện FE tự dựng** (React SDK chỉ cung cấp hook + stream). Phỏng vấn 1–1 nên màn hình nhỏ:

| Thành phần | Bắt buộc? |
| --- | --- |
| 2 khung video (mình + đối phương): `useParticipant()` → `webcamStream` / `micStream` gắn vào `<video>` / `<audio>` | ✓ |
| Bật/tắt mic, bật/tắt camera, rời phòng: `useMeeting()` → `toggleMic`, `toggleWebcam`, `leave` | ✓ |
| "Đang chờ đối phương vào phòng…" / "Đối phương đã rời phòng" | ✓ |
| "Đang kết nối lại…" khi mất mạng; hết thử lại thì hiện nút "Vào lại" (gọi lại BE `join`) | ✓ |
| Nút "Hoàn thành" cho NTD (gọi BE `/complete`) | ✓ (NTD) |
| Đồng hồ đếm tới `joinClosesAt` theo `serverTime`; cảnh báo trước 5 phút; tự `leave()` khi hết giờ | ✓ |
| Xem trước camera, chọn thiết bị trước khi vào | Tùy chọn |
| Chia sẻ màn hình (`toggleScreenShare`) | Tùy chọn |

Gói toàn bộ vào một component (`<InterviewRoom>`), để đổi nhà cung cấp video sau này chỉ sửa component đó và BE.

Không dùng gói Prebuilt (`@videosdk.live/rtc-js-prebuilt`) trừ khi xác nhận được nó chạy chỉ với `token` + `meetingId` từ BE: ví dụ trong docs của VideoSDK truyền `apiKey` ở FE (lộ key → ai cũng tạo phòng được, tốn credit) và không cho đặt `participantId` (BE cần để biết ai đã vào phòng).

### 7.6. Kiểm soát credit ($20 tặng, $0.004/phút-người)

Token chỉ được kiểm lúc **vào** phòng — hết hạn **không** đá người đang ngồi trong phòng. Vì vậy chặn bằng 3 lớp:

1. `autoCloseConfig` lúc tạo phòng: phòng tự kết thúc + vô hiệu ở `joinClosesAt` (thay vì mặc định 480 phút).
2. Job IR-95 quét mỗi 5 phút, đóng phòng quá `joinClosesAt` còn sót.
3. FE tự `leave()` ở `joinClosesAt`.

Thêm:
- `complete` / `no-show` / `cancel` / `decline` / đổi giờ → `sessions/end` + `rooms/deactivate`.
- Phòng chỉ tạo khi có người `join` → buổi bị hủy, bị dời không tốn gì.
- Ước tính: buổi 45 phút × 2 người ≈ $0.36 → $20 ≈ 55 buổi. Hết credit thì nạp thêm (trả trước, không tự trừ thẻ).

---

## 8. API

Envelope response, phân trang, `BaseFilter` giống module `application`.

### 8.1. NTD — `EmployerInterviewController` (`hasRole('EMPLOYER')`)

| Method | Path | Mô tả |
| --- | --- | --- |
| `POST` | `/api/v1/employer/applications/{applicationId}/interviews` | Tạo lịch |
| `POST` | `/api/v1/employer/interviews/search` | Lọc: `status[]`, `needsAction`, `postId`, `recruitmentRound` (đợt tuyển của đơn), `applicationId`, `from`, `to`, `keyword` (tên/email ứng viên, tiêu đề tin) |
| `GET` | `/api/v1/employer/interviews/{id}` | Chi tiết (kèm `feedback`, `rescheduleRequests`, `callEvents`) |
| `PUT` | `/api/v1/employer/interviews/{id}` | Sửa / dời lịch (body như tạo) |
| `POST` | `/api/v1/employer/interviews/{id}/cancel` | `{reason}` |
| `POST` | `/api/v1/employer/interviews/{id}/reschedule-request/accept` | `{selectedTime, confirmConflict}` |
| `POST` | `/api/v1/employer/interviews/{id}/reschedule-request/reject` | `{note}` |
| `POST` | `/api/v1/employer/interviews/{id}/complete` | — |
| `POST` | `/api/v1/employer/interviews/{id}/no-show` | — |
| `PUT` | `/api/v1/employer/interviews/{id}/feedback` | Tạo / sửa đánh giá |
| `POST` | `/api/v1/employer/interviews/{id}/join` | Lấy token vào phòng |

`needsAction = true`: `status = RESCHEDULE_REQUESTED` **hoặc** (đang mở **và** `scheduled_at + duration < now`) — mục "Chờ bạn xử lý" trên FE. Đơn không còn buổi mở thì NTD lọc danh sách đơn theo `statuses` và xem `interviewSummary` (mục 5.12).

Ví dụ tạo:

```json
POST /api/v1/employer/applications/15/interviews
{
  "type": "ONLINE",
  "scheduledAt": "2026-10-20T02:00:00Z",
  "durationMinutes": 45,
  "noteForCandidate": "Chuẩn bị giới thiệu 1 dự án gần nhất.",
  "confirmConflict": false
}
```

```json
POST /api/v1/employer/applications/15/interviews
{
  "type": "ONSITE",
  "scheduledAt": "2026-10-21T07:30:00Z",
  "durationMinutes": 60,
  "address": {
    "provinceCode": 1,
    "wardCode": 166,
    "detailAddress": "Tầng 5, 123 Cầu Giấy"
  },
  "contactInfo": "Chị Lan - 0987 654 321"
}
```

Trùng lịch (409):

```json
{
  "success": false,
  "statusCode": 409,
  "message": "Lịch phỏng vấn bị trùng",
  "data": {
    "conflicts": [
      {
        "side": "EMPLOYER",
        "interviewId": 27,
        "roundNo": 1,
        "candidateName": "Trần Thị B",
        "postTitle": "Java Developer",
        "type": "ONLINE",
        "status": "CONFIRMED",
        "startAt": "2026-10-20T02:00:00Z",
        "endAt": "2026-10-20T02:45:00Z"
      },
      {
        "side": "CANDIDATE",
        "type": "ONSITE",
        "status": "SCHEDULED",
        "startAt": "2026-10-20T02:30:00Z",
        "endAt": "2026-10-20T03:30:00Z"
      }
    ]
  }
}
```

Chọn giờ ứng viên đề xuất:

```json
POST /api/v1/employer/interviews/31/reschedule-request/accept
{
  "selectedTime": "2026-10-22T08:00:00Z",
  "confirmConflict": false
}
```

Đánh giá:

```json
PUT /api/v1/employer/interviews/31/feedback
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

Response đánh giá kèm `applicationUpdated` (IR-57), `applicationStatus` hiện tại, và `nextRoundNo` khi `nextStep = NEXT_ROUND`.

FE hiện 4 nút thay vì checkbox: **Sang vòng sau** / **Gửi offer** (khi PASS), **Loại** (khi FAIL), **Quyết định sau** (cả hai).

### 8.2. Ứng viên — `InterviewController` (`hasRole('JOB_SEEKER')`)

| Method | Path | Mô tả |
| --- | --- | --- |
| `POST` | `/api/v1/interviews/search` | Lọc: `status[]`, `applicationId`, `from`, `to`, `upcoming` |
| `GET` | `/api/v1/interviews/{id}` | Chi tiết (không có `feedback`, `callEvents`) |
| `POST` | `/api/v1/interviews/{id}/confirm` | — |
| `POST` | `/api/v1/interviews/{id}/decline` | `{reason}` — từ chối tham gia, trước hoặc sau khi đã xác nhận |
| `POST` | `/api/v1/interviews/{id}/reschedule-request` | `{proposedTimes[], reason, confirmConflict}` |
| `POST` | `/api/v1/interviews/{id}/reschedule-request/withdraw` | Rút đề xuất đang chờ |
| `POST` | `/api/v1/interviews/{id}/join` | Lấy token vào phòng |

Ví dụ đề xuất:

```json
POST /api/v1/interviews/31/reschedule-request
{
  "proposedTimes": ["2026-10-22T02:00:00Z", "2026-10-22T08:00:00Z"],
  "reason": "Sáng 20/10 em có lịch thi cuối kỳ.",
  "confirmConflict": false
}
```

### 8.3. Response

`InterviewResponse` — một DTO cho cả hai vai trò, `@JsonInclude(NON_NULL)`:

`id`, `applicationId`, `recruitmentRound` (đợt tuyển của đơn, khác `roundNo`), `roundNo`, `roundTitle`, `type`, `status`, `scheduledAt`, `durationMinutes`, `address`, `contactInfo`, `noteForCandidate`, `confirmedAt`, `declineReason`, `cancelledBy`, `cancelReason`, `post {id, title}`, `company {id, name, logoUrl}`, `candidate {id, fullName, email, phone}` (lấy từ đơn), `canJoin`, `joinOpensAt`, `joinClosesAt`, `serverTime`, `pendingRescheduleRequest`, `rescheduleRequestsLeft` (ứng viên); riêng NTD: `needsAction`, `rescheduleRequests` (lịch sử), `employerJoinedAt`, `candidateJoinedAt`, `callDurationSeconds`, `employerAttendedSeconds`, `candidateAttendedSeconds`, `bothAttendedSeconds`, `callSyncedAt`, `callEvents` (chỉ ở chi tiết), `feedback`.

`RescheduleRequestResponse`: `id`, `proposedTimes`, `reason`, `originalScheduledAt`, `status`, `selectedTime`, `responseNote`, `createdAt`, `respondedAt`.

`CallEventResponse`: `type`, `participant` (`EMPLOYER`/`CANDIDATE`), `reason`, `occurredAt`.

`canJoin` tính ở server theo IR-41 … IR-43 để FE bật/tắt nút "Vào phòng". `roomId` không có trong `InterviewResponse`, chỉ trả ở `join`.

---

## 9. Mã lỗi

| Mã | HTTP | Khi |
| --- | --- | --- |
| `INTERVIEW_NOT_FOUND` | 404 | Không tồn tại hoặc không có quyền |
| `INTERVIEW_APPLICATION_NOT_ELIGIBLE` | 400 | IR-02 |
| `INTERVIEW_ALREADY_OPEN` | 409 | IR-03 |
| `INTERVIEW_NEXT_ROUND_NOT_DECIDED` | 400 | IR-14 |
| `INTERVIEW_TIME_INVALID` | 400 | IR-04, IR-71, IR-80, IR-81 |
| `INTERVIEW_LOCATION_REQUIRED` | 400 | IR-06 |
| `INTERVIEW_SCHEDULE_CONFLICT` | 409 | IR-09, IR-75, IR-80 (kèm `data.conflicts`) |
| `INTERVIEW_INVALID_STATUS_TRANSITION` | 400 | Mục 4.3 |
| `INTERVIEW_MODIFIED` | 409 | Hai thao tác cùng lúc trên một buổi (`@Version` của JPA) |
| `INTERVIEW_NOT_STARTED` | 400 | IR-50 |
| `INTERVIEW_NOT_ONLINE` | 400 | IR-41 |
| `INTERVIEW_JOIN_TOO_EARLY` / `INTERVIEW_JOIN_CLOSED` | 400 | IR-43 |
| `INTERVIEW_VIDEO_UNAVAILABLE` | 503 | VideoSDK chưa cấu hình hoặc lỗi |
| `INTERVIEW_FEEDBACK_NOT_ALLOWED` | 400 | IR-52 |
| `INTERVIEW_FEEDBACK_NEXT_STEP_INVALID` | 400 | IR-54 |
| `INTERVIEW_FEEDBACK_RESULT_LOCKED` | 400 | IR-58 |
| `INTERVIEW_RESCHEDULE_NOT_ALLOWED` | 400 | IR-70 |
| `INTERVIEW_RESCHEDULE_LIMIT_REACHED` | 400 | IR-73 |
| `INTERVIEW_RESCHEDULE_PENDING` | 409 | IR-74 |
| `INTERVIEW_RESCHEDULE_NOT_PENDING` | 400 | Rút / chọn / từ chối khi không có đề xuất đang chờ |
| `APPLICATION_HAS_OPEN_INTERVIEW` | 409 | IR-100 |

Thêm vào `ErrorMessage` + `errors-vi/en.properties`, kèm các key validate (`INTERVIEW_VALID_*`).

---

## 10. Email

Thêm `EmailTemplateCode`, dùng chung `layout(...)`, gửi theo ngôn ngữ người nhận như `ApplicationEmailListener`.

| Template | Sự kiện | Người nhận | Placeholder chính |
| --- | --- | --- | --- |
| `INTERVIEW_INVITED` | Tạo lịch | Ứng viên | `fullName`, `postTitle`, `companyName`, `roundNo`, `roundTitle`, `time`, `duration`, `formatBlock`, `note`, `interviewUrl` |
| `INTERVIEW_RESCHEDULED` | NTD đổi giờ / thời lượng / hình thức | Ứng viên | như trên |
| `INTERVIEW_UPDATED` | NTD sửa ghi chú / địa điểm / liên hệ | Ứng viên | như trên |
| `INTERVIEW_CONFIRMED` | Ứng viên xác nhận | NTD | `employerName`, `candidateName`, `postTitle`, `time`, `interviewUrl` |
| `INTERVIEW_DECLINED` | Ứng viên từ chối tham gia | NTD | + `reason`, `afterConfirm` ("đã xác nhận trước đó" / "chưa xác nhận") |
| `INTERVIEW_RESCHEDULE_REQUESTED` | Ứng viên đề xuất giờ khác | NTD | `employerName`, `candidateName`, `postTitle`, `currentTime`, `proposedTimes` (danh sách), `reason`, `interviewUrl` |
| `INTERVIEW_RESCHEDULE_ACCEPTED` | NTD chọn giờ đề xuất | Ứng viên | `fullName`, `postTitle`, `companyName`, `time`, `formatBlock`, `interviewUrl` |
| `INTERVIEW_RESCHEDULE_REJECTED` | NTD từ chối đề xuất, giữ giờ cũ | Ứng viên | `fullName`, `postTitle`, `time`, `note`, `interviewUrl` |
| `INTERVIEW_CANCELLED` | NTD hủy (không gửi khi SYSTEM hủy) | Ứng viên | `fullName`, `postTitle`, `companyName`, `time`, `reason`, `interviewUrl` |
| `INTERVIEW_REMINDER_CANDIDATE` | Job nhắc lịch (IR-92) | Ứng viên | `fullName`, `postTitle`, `companyName`, `time`, `formatBlock`, `notConfirmed`, `interviewUrl` |
| `INTERVIEW_REMINDER_EMPLOYER` | Job nhắc lịch (IR-92) | NTD | `employerName`, `candidateName`, `postTitle`, `time`, `formatBlock`, `status`, `interviewUrl` |

- Thời gian format `HH:mm dd/MM/yyyy` theo `Asia/Ho_Chi_Minh`, ghi rõ "(giờ Việt Nam)".
- `formatBlock`: ONSITE → địa điểm + liên hệ; ONLINE → "Phỏng vấn online trên SmartHire, nút Vào phòng mở trước 10 phút".
- Rút đề xuất (IR-77) không gửi email.
- Không bao giờ đưa token VideoSDK vào email.

---

## 11. Sự kiện & xử lý bất đồng bộ

```mermaid
sequenceDiagram
    actor E as NTD
    actor C as Ứng viên
    participant API as SmartHire API
    participant DB as PostgreSQL
    participant L as Listener (@Async, AFTER_COMMIT)
    participant J as InterviewScheduler
    participant V as VideoSDK

    E->>API: POST /employer/applications/15/interviews
    API->>DB: insert interview SCHEDULED, đơn → INTERVIEW, history
    API-->>E: 200 InterviewResponse
    DB-->>L: InterviewEvent(INVITED)
    L->>C: email INTERVIEW_INVITED

    C->>API: POST /interviews/31/reschedule-request (2 giờ)
    API->>DB: request PENDING, interview RESCHEDULE_REQUESTED
    DB-->>L: InterviewEvent(RESCHEDULE_REQUESTED)
    L->>E: email đề xuất giờ
    E->>API: POST /employer/interviews/31/reschedule-request/accept
    API->>DB: scheduled_at = giờ chọn, CONFIRMED, request ACCEPTED
    DB-->>L: InterviewEvent(RESCHEDULE_ACCEPTED)
    L->>C: email giờ mới

    Note over J: Trước giờ 60 phút
    J->>DB: UPDATE reminder_sent_at WHERE NULL
    J->>C: email nhắc lịch
    J->>E: email nhắc lịch

    Note over E,C: Đến giờ (−10 phút)
    E->>API: POST /employer/interviews/31/join
    API->>V: POST /v2/rooms (+ webhook, autoClose) — ngoài transaction
    V-->>API: roomId
    API->>DB: UPDATE room_id WHERE room_id IS NULL, employer_joined_at
    API-->>E: roomId + token
    C->>API: POST /interviews/31/join
    API-->>C: roomId + token (cùng phòng)
    V-->>API: webhook session-started / participant-joined / participant-left(connection-error) / ...
    C->>API: POST /interviews/31/join (vào lại sau khi rớt mạng)

    E->>API: POST /employer/interviews/31/complete
    API->>DB: COMPLETED
    DB-->>L: InterviewEvent(ENDED)
    L->>V: sessions/end + rooms/deactivate
    L->>V: GET /v2/sessions?roomId= (đối soát)
    L->>DB: attended seconds, call_synced_at
    E->>API: PUT /employer/interviews/31/feedback (PASS)
    API->>DB: feedback, đơn → OFFER, history
    DB-->>L: ApplicationEvent(STATUS_CHANGED) → email cho ứng viên
```

| Event / job | Phát khi | Xử lý |
| --- | --- | --- |
| `InterviewEvent(id, INVITED / RESCHEDULED / UPDATED / CONFIRMED / DECLINED / CANCELLED / RESCHEDULE_REQUESTED / RESCHEDULE_ACCEPTED / RESCHEDULE_REJECTED)` | Mục 5 | `InterviewEmailListener` |
| `InterviewEvent(id, ENDED, roomIds)` | `complete`, `no-show`, `cancel`, `decline`, IR-23, IR-60 khi có phòng | `InterviewRoomListener` → VideoSDK đóng phòng + đối soát |
| `ApplicationEvent(STATUS_CHANGED / WITHDRAWN)` (có sẵn) | Đơn đổi trạng thái | `ApplicationClosedListener` — `@EventListener` **đồng bộ, cùng transaction** — chạy IR-60 |
| `InterviewScheduler` (`@Scheduled(fixedDelayString = "${app.interview.scheduler-interval}")`) | Mỗi 5 phút | Nhắc lịch (5.10), đóng phòng quá giờ (5.11) |

Một record `InterviewEvent(interviewId, InterviewAction action, List<String> roomIdsToClose)` — mang theo `roomId` cần đóng vì IR-23 đã xóa `roomId` khỏi dòng trước khi listener chạy.

Job chạy một instance; nếu sau này chạy nhiều instance thì thêm ShedLock (IR-91 đã chống gửi trùng nhắc lịch, nhưng đóng phòng sẽ gọi VideoSDK hai lần — vô hại).

### Thay đổi cần làm ở module application / common

- Tách phần đổi trạng thái trong `EmployerApplicationServiceImpl.updateStatus` thành method dùng chung `ApplicationStatusService.change(application, target, actorType, actor, reasonCode, note, shared, publishEvent)`. `updateStatus` (API cũ), IR-11 và IR-55 cùng gọi method này. Đặt kiểm tra IR-100 ở đây (inject `InterviewRepository`, không inject service bên interview → không vòng phụ thuộc).
- `ApplicationStatus.employerTargets()` bỏ `INTERVIEW` (IR-101); cập nhật test `updateStatus`, `docs/application-api.md`, Postman.
- `ApplicationResponse` (NTD) thêm `interviewSummary` (mục 5.12).
- `ApplicationEvent(STATUS_CHANGED)` ở chỗ đơn bị REJECTED/HIRED, và `WITHDRAWN` ở `ApplicationServiceImpl.withdraw`, đã có sẵn — chỉ cần thêm listener IR-60.
- `BaseException` thêm field `Object data`; `GlobalExceptionHandler.handleBaseException` trả `ApiResponse.error(message, status, data)` khi có `data` (5.9).
- `SmartJobApplication` thêm `@EnableScheduling`.

---

## 12. Kịch bản nghiệp vụ

### KB-01 — Phỏng vấn online đầy đủ
NTD mở đơn #15 (`REVIEWING`) → tạo lịch ONLINE 9:00 ngày 20/10, 45 phút → đơn `INTERVIEW`, ứng viên nhận email → ứng viên xác nhận, NTD nhận email → 8:00 cả hai nhận email nhắc lịch → 8:50 NTD bấm "Vào phòng" (tạo phòng), 8:55 ứng viên vào (cùng phòng) → phỏng vấn → NTD bấm "Hoàn thành" (phòng bị đóng, số liệu được đối soát) → đánh giá PASS → đơn `OFFER`, ứng viên nhận email.

### KB-02 — Phỏng vấn trực tiếp
Tạo ONSITE với địa điểm + người liên hệ; không có nút "Vào phòng"; trước giờ 60 phút có email nhắc; sau giờ hẹn NTD đánh dấu hoàn thành và đánh giá.

### KB-03 — Hai vòng
Vòng 1 "Phỏng vấn HR" PASS, `nextStep = NEXT_ROUND` → đơn giữ `INTERVIEW`, FE mở form vòng 2 → tạo vòng 2 "Phỏng vấn kỹ thuật" (`round_no = 2`) → PASS, `nextStep = OFFER` → đơn `OFFER`.

### KB-03b — Hẹn lại trong cùng vòng
Vòng 1 ứng viên từ chối tham gia (bận) → NTD tạo lại → buổi mới vẫn `round_no = 1`, FE điền sẵn tên vòng. Vòng 1 vắng mặt (`NO_SHOW`) rồi NTD cho cơ hội lần nữa → cũng vẫn vòng 1.

### KB-03c — Quyết định sau
Vòng 2 PASS nhưng NTD muốn so sánh thêm ứng viên khác → `nextStep = DECIDE_LATER`, đơn giữ `INTERVIEW` → 2 ngày sau NTD sửa đánh giá thành `OFFER` → đơn `OFFER` lúc sửa.

### KB-04 — Ứng viên từ chối tham gia
Ứng viên (đã xác nhận hoặc chưa) từ chối kèm lý do → NTD nhận email ghi rõ "đã xác nhận trước đó" hay chưa → đơn vẫn `INTERVIEW`; NTD tạo lịch khác (được, vì không còn buổi đang mở) hoặc từ chối đơn.

### KB-05 — NTD dời lịch
Buổi `CONFIRMED`, NTD đổi giờ → về `SCHEDULED`, ứng viên nhận email dời lịch, phải xác nhận lại; nhắc lịch được tính lại theo giờ mới.

### KB-06 — Trùng lịch
NTD đã có buổi 9:00–9:45 với Trần Thị B, tạo buổi 9:30 cho ứng viên khác → 409 kèm "Bạn đã có buổi phỏng vấn Trần Thị B — Java Developer (vòng 1) 09:00–09:45"; ứng viên đó cũng có lịch ở công ty khác 9:30–10:30 → hiện "Ứng viên có lịch phỏng vấn khác 09:30–10:30" (không lộ công ty). Gửi lại `confirmConflict = true` → tạo được.

### KB-07 — Vào phòng sớm / muộn
Buổi 9:00, 45 phút: `join` lúc 8:40 → `INTERVIEW_JOIN_TOO_EARLY`; 8:50 → OK; 10:16 → `INTERVIEW_JOIN_CLOSED`.

### KB-08 — Hai bên bấm "Vào phòng" cùng lúc
Hai request song song khi chưa có phòng → có thể gọi `POST /v2/rooms` 2 lần, nhưng chỉ một `roomId` được ghi; bên thua vô hiệu phòng thừa và dùng phòng của bên thắng → cả hai cùng phòng.

### KB-09 — VideoSDK lỗi
`join` trả 503 `INTERVIEW_VIDEO_UNAVAILABLE`; buổi phỏng vấn không đổi, bấm lại sau được. Lỗi kéo dài thì NTD dời lịch hoặc chuyển sang `ONSITE`.

### KB-10 — Ứng viên rút đơn khi đã có lịch
Rút đơn → buổi đang mở tự `CANCELLED` (SYSTEM) cùng transaction; NTD nhận email rút đơn (đã có), không nhận thêm email hủy.

### KB-11 — Vắng mặt
Hết giờ, nhật ký không có `PARTICIPANT_JOINED` của ứng viên, `candidate_attended_seconds = 0` → NTD thấy "Ứng viên chưa vào phòng" → bấm "Vắng mặt" → `NO_SHOW`; NTD tự quyết từ chối đơn.

### KB-12 — Truy cập trái phép
Ứng viên khác / NTD khác gọi chi tiết hoặc `join` → 404. Webhook sai secret → 404; sai chữ ký → 401. Token buổi A dùng vào phòng buổi B → VideoSDK từ chối (`version: 2` + `roomId`).

### KB-13 — Webhook đến trễ / trùng
`participant-joined` gửi 2 lần → chỉ ghi 1 sự kiện. `session-ended` trùng → không cộng thời lượng 2 lần. Webhook đến sau khi buổi đã `COMPLETED` → vẫn ghi nhật ký, cập nhật số liệu, không đổi trạng thái; đối soát sau đó ghi đè số chuẩn.

### KB-14 — Ứng viên đề xuất giờ, NTD chọn
Buổi 9:00 20/10 (`SCHEDULED`) → ứng viên đề xuất 9:00 và 15:00 ngày 22/10, lý do "trùng lịch thi" → buổi `RESCHEDULE_REQUESTED`, NTD nhận email → NTD chọn 15:00 22/10 → buổi `CONFIRMED` giờ mới, ứng viên nhận email. Ứng viên còn 1 lượt đề xuất.

### KB-15 — NTD từ chối đề xuất
NTD từ chối kèm lời nhắn "Tuần sau HR nghỉ, mong bạn sắp xếp giờ cũ" → buổi về `SCHEDULED` giờ cũ, ứng viên nhận email; ứng viên xác nhận, từ chối tham gia, hoặc đề xuất lần 2.

### KB-16 — NTD dời sang giờ khác hẳn
Không giờ đề xuất nào hợp → NTD sửa lịch sang 10:00 23/10 → đề xuất `CLOSED`, buổi `SCHEDULED`, ứng viên nhận email dời lịch.

### KB-17 — Ứng viên rút đề xuất
Buổi đã `CONFIRMED`, ứng viên đề xuất rồi đổi ý rút lại → buổi về `CONFIRMED` giờ cũ, không email; lượt đề xuất vẫn bị tính.

### KB-18 — Hết lượt / đề xuất muộn
Đã đề xuất 2 lần → lần 3 trả `INTERVIEW_RESCHEDULE_LIMIT_REACHED`. Đề xuất sau giờ bắt đầu → `INTERVIEW_RESCHEDULE_NOT_ALLOWED`.

### KB-19 — Giờ đề xuất đã trôi qua
NTD xử lý chậm, giờ được chọn đã ít hơn `min-lead-minutes` so với hiện tại → `INTERVIEW_TIME_INVALID`; NTD chọn giờ khác trong đề xuất hoặc dời lịch (KB-16).

### KB-20 — Rút đơn khi đang chờ đề xuất
Buổi `RESCHEDULE_REQUESTED`, ứng viên rút đơn → buổi `CANCELLED` (SYSTEM), đề xuất `CLOSED`.

### KB-21 — Ứng viên rớt mạng giữa buổi
9:15 ứng viên mất wifi → NTD thấy "Đối phương đã rời phòng" → webhook `participant-left (connection-error)` → 9:17 ứng viên bấm "Vào lại" → `join` cấp token mới, cùng phòng → webhook `participant-joined`. Sau `complete`, NTD xem nhật ký: ứng viên có mặt 43 phút, hai bên cùng có mặt 41 phút, rớt mạng 1 lần lúc 9:15.

### KB-22 — Cả hai cùng rớt
Cả hai mất kết nối → `session-ended` (phiên 1: 9:00–9:20) → vào lại 9:22 → `session-started` (phiên 2) → kết thúc 9:45. `call_duration_seconds` = 20 + 23 phút.

### KB-23 — Quên bấm "Hoàn thành"
Hai bên rời phòng nhưng không ai bấm hoàn thành, một tab bị bỏ quên → phòng tự đóng ở `joinClosesAt` (autoClose); job IR-95 đóng nốt nếu sót, đối soát số liệu. Buổi vẫn `CONFIRMED` và hiện trong `needsAction` cho tới khi NTD đánh dấu.

### KB-24 — NTD đổi trạng thái đơn bằng tay
Đơn `INTERVIEW` có buổi `CONFIRMED`, NTD chọn "OFFER" trên dropdown → 409 `APPLICATION_HAS_OPEN_INTERVIEW`. Đơn `REVIEWING`, dropdown không còn "INTERVIEW" — NTD phải bấm "Mời phỏng vấn". NTD chọn "REJECTED" → được, buổi tự hủy (SYSTEM).

### KB-25 — Sửa đánh giá sau khi đã áp
Đánh giá PASS + `OFFER` đã đẩy đơn sang `OFFER`, NTD sửa thành FAIL + `REJECT` → 400 `INTERVIEW_FEEDBACK_RESULT_LOCKED`; sửa điểm / nhận xét → được.

### KB-26 — Nhắc lịch
Tạo lịch lúc 8:30 cho buổi 9:00 → email mời đã đủ, không gửi nhắc (IR-13). Tạo lịch hôm trước → 8:00 (±5 phút) cả hai nhận nhắc; NTD dời sang 14:00 → 13:00 nhận nhắc lần nữa theo giờ mới.

---

## 13. Ca kiểm thử

| Mã | Nội dung |
| --- | --- |
| T-01 | Luật chuyển trạng thái `InterviewStatus` (mọi cặp hợp lệ / không hợp lệ) |
| T-02 | Tạo lịch: đơn sai trạng thái, đơn đã có buổi mở, giờ quá gần / quá xa, thiếu địa điểm, ONLINE khi chưa cấu hình VideoSDK; vòng trước `COMPLETED` chưa đánh giá / `DECIDE_LATER` → 400, `NEXT_ROUND` → tạo được; hẹn lại sau `NO_SHOW` không cần đánh giá (IR-14) |
| T-03 | Tạo lịch đẩy đơn `REVIEWING → INTERVIEW` + history, không phát email trạng thái đơn |
| T-04 | Trùng lịch NTD / ứng viên, `confirmConflict`; nội dung `data.conflicts` đúng quy tắc ẩn thông tin (5.9); loại trừ chính buổi đang sửa |
| T-05 | Dời giờ → `SCHEDULED`, reset nhắc lịch, xóa phòng cũ; chỉ sửa ghi chú → giữ trạng thái |
| T-06 | Khung `join` (sớm, đúng, muộn), gọi `join` lại nhiều lần; buổi ONSITE / `RESCHEDULE_REQUESTED` không `join` được |
| T-07 | `join` song song chỉ ghi 1 phòng, phòng thừa bị vô hiệu (mock `VideoSdkClient`) |
| T-08 | Token: có `version:2`, `roles` đúng loại, `roomId`, `participantId`, ký đúng secret, hết hạn đúng |
| T-09 | Webhook: secret sai → 404; chữ ký sai → 401; joined/left/ended idempotent; participant lạ bị bỏ qua; webhook cho phòng cũ vẫn gắn đúng buổi; không bump `version` |
| T-10 | Feedback: chỉ khi `COMPLETED`; `nextStep` không hợp `result` → 400; `OFFER` → đơn `OFFER`; `REJECT` → `REJECTED` + `FAILED_INTERVIEW`; `NEXT_ROUND` / `DECIDE_LATER` không đổi đơn; `DECIDE_LATER` sửa thành `OFFER` thì áp lúc sửa; đơn không ở `INTERVIEW` → `applicationUpdated=false`; khóa `result` / `nextStep` sau khi áp hoặc khi đã có buổi sau |
| T-11 | Đơn rút / bị từ chối → buổi mở bị hủy SYSTEM, đề xuất đang chờ `CLOSED` |
| T-12 | Phân quyền chéo NTD / ứng viên |
| T-13 | Đề xuất: 0 hoặc 4 giờ, giờ trùng nhau, giờ quá gần, sau giờ bắt đầu, vượt lượt, 2 đề xuất song song (1 thành công, 1 nhận 409) |
| T-14 | Chọn giờ: giờ không thuộc đề xuất, giờ đã trôi qua, trùng lịch NTD; thành công → `CONFIRMED` + `ACCEPTED` |
| T-15 | Từ chối đề xuất → `SCHEDULED` giờ cũ; rút đề xuất → về `from_status`; sửa lịch khi đang chờ → `CLOSED` |
| T-16 | Từ chối tham gia từ `SCHEDULED` / `CONFIRMED` / `RESCHEDULE_REQUESTED` |
| T-17 | Nhắc lịch: đúng cửa sổ, không gửi trùng khi chạy 2 lần, bỏ qua `RESCHEDULE_REQUESTED`, IR-13 khi tạo sát giờ, reset khi dời giờ |
| T-18 | Job đóng phòng: phòng quá `joinClosesAt` bị đóng + đối soát; lỗi VideoSDK thì lần sau thử lại |
| T-19 | Đối soát: tính `attended` / `both_attended` từ `timelog` nhiều đoạn, nhiều phiên, nhiều phòng |
| T-20 | IR-100 / IR-101: chặn `→ OFFER` khi còn buổi mở, dropdown không còn `INTERVIEW`; IR-55 vẫn sang `OFFER` được |
| T-21 | Đánh số vòng: buổi `DECLINED` / `CANCELLED` / `NO_SHOW` tạo lại vẫn cùng `round_no`; sau buổi `COMPLETED` thì `round_no + 1` |
| T-22 | `interviewSummary`: đếm vòng, buổi đang mở, buổi mới nhất |

---

## 14. Kịch bản demo bảo vệ (5–6 phút)

1. NTD mở đơn, bấm "Mời phỏng vấn" → chọn Online → hệ thống báo trùng lịch, chỉ rõ buổi nào.
2. Ứng viên mở email, bấm "Đề xuất giờ khác" → chọn 2 giờ kèm lý do.
3. NTD thấy buổi ở mục "Chờ bạn xử lý" → chọn một giờ → ứng viên nhận email xác nhận giờ mới (và email nhắc lịch).
4. Hai máy (NTD, ứng viên) cùng bấm "Vào phòng" → gọi video ngay trong SmartHire, không đăng nhập dịch vụ nào. Tắt wifi máy ứng viên vài giây → "Đang kết nối lại…" → vào lại.
5. NTD bấm "Hoàn thành" → phòng đóng → xem nhật ký vào/rời phòng → nhập đánh giá PASS → đơn sang `OFFER`, ứng viên nhận email.
6. Cho xem lịch sử đơn `REVIEWING → INTERVIEW → OFFER` và lịch sử đề xuất giờ của buổi.

Mẹo demo:
- Đặt `APP_INTERVIEW_MIN_LEAD_MINUTES=1`, `APP_INTERVIEW_JOIN_EARLY_MINUTES=60`, `APP_INTERVIEW_REMINDER_MINUTES_BEFORE=10`, `APP_INTERVIEW_SCHEDULER_INTERVAL=30s` trên môi trường demo.
- **Dùng 2 máy** (hoặc laptop + điện thoại). Trên Windows, webcam thường chỉ một trình duyệt dùng được tại một thời điểm → 2 trình duyệt cùng máy dễ mất camera một bên. Nếu bắt buộc một máy: chạy một bên bằng Chrome `--use-fake-device-for-media-stream`.
- Webhook trên máy demo cần URL public (deploy hoặc ngrok); không có thì nhật ký trống nhưng số liệu vẫn có nhờ đối soát.

---

## 15. Kế hoạch triển khai

| Bước | Nội dung | Kết quả kiểm tra |
| --- | --- | --- |
| 0 | **Spike VideoSDK** (nửa ngày, key thật, script nhỏ + trang HTML thử React SDK): token `version:2` dùng sai `roomId` có bị từ chối; `autoCloseConfig.duration` tính từ lúc nào, phiên kết thúc tự nhiên có deactivate phòng không; 2 tab cùng `participantId`; tắt mạng → có `participant-left (connection-error)` và tự kết nối lại; `GET /v2/sessions` trả `timelog` đúng; verify chữ ký webhook trên raw body | Ghi kết quả vào Phụ lục B, chỉnh mục 7 nếu khác giả định |
| 1 | Tách `ApplicationStatusService.change(...)`, IR-100, IR-101; `BaseException.data` | Test hiện có của application vẫn qua (sửa ca `→ INTERVIEW`), T-20 |
| 2 | Migration `0030` (4 bảng), entity, enum (luật chuyển), repository, `InterviewProperties`, `VideoSdkProperties` | App khởi động, Liquibase sạch, T-01 |
| 3 | API NTD: tạo, search (`needsAction`), chi tiết, sửa, hủy, complete, no-show; `InterviewConflictService` | T-02 … T-05 |
| 4 | API ứng viên: search, chi tiết, confirm, decline | T-12, T-16 |
| 5 | Đề xuất giờ: ứng viên gửi / rút; NTD chọn / từ chối; sửa lịch khi đang chờ | T-13 … T-15 |
| 6 | `VideoSdkClient` (port Mono) + API `join` hai phía (tạo phòng không khóa) | T-06 … T-08; gọi thật VideoSDK |
| 7 | Webhook + chữ ký + `SecurityConfig`, `interview_call_events`; đối soát `GET /v2/sessions` | T-09, T-19; test bằng ngrok |
| 8 | Feedback + IR-54 … IR-58, listener IR-60; `interviewSummary` (5.12) ở module application | T-10, T-11, T-22 |
| 9 | `@EnableScheduling`, `InterviewScheduler`: nhắc lịch, đóng phòng quá giờ | T-17, T-18 |
| 10 | Event + email 11 template vi/en, listener đóng phòng | Email thật với `MAIL_ENABLED=true` |
| 11 | i18n lỗi, Postman (`postman/`), `docs/interview-api.md`, cập nhật `docs/application-api.md` | Chạy kịch bản demo mục 14 |

---

## 16. Rủi ro & lưu ý

| Rủi ro | Cách xử lý |
| --- | --- |
| Hết $20 credit giữa demo | Theo dõi dashboard VideoSDK, nạp thêm trước buổi bảo vệ; phỏng vấn trực tiếp không bị ảnh hưởng |
| Phòng không ai đóng, cháy credit (token hết hạn không đá người trong phòng) | `autoCloseConfig` + job IR-95 + FE tự rời (7.6) |
| VideoSDK lỗi đúng giờ phỏng vấn | 503 rõ ràng, bấm lại; NTD dời lịch (KB-09) |
| Webhook bị giả mạo | Chữ ký RSA `videosdk-signature` + secret trên path (Mono không có) |
| Chữ ký không verify được trên raw body | Spike bước 0; dự phòng tắt `verify-signature`, giữ secret trên path |
| Webhook mất / không tới được khi chạy local | IR-46 ghi nhận vào phòng ở API `join`; đối soát `GET /v2/sessions` lấy số liệu chuẩn |
| Webhook / job làm FE dính 409 oan | Ghi bằng UPDATE trực tiếp, không bump `version` (nguyên tắc 8) |
| Hai người tạo phòng cùng lúc | UPDATE có điều kiện, phòng thừa bị vô hiệu (IR-44) |
| Phòng cũ tự đóng sai giờ sau khi dời lịch | Đổi giờ thì bỏ phòng cũ, tạo phòng mới (IR-23) |
| Ứng viên xác nhận nhầm giờ vừa bị dời | Email `INTERVIEW_RESCHEDULED` báo ngay; thông báo realtime làm sau (không dùng `version` từ client) |
| Đề xuất qua lại không dứt | Giới hạn lượt (IR-73); NTD luôn có thể dời lịch hoặc hủy |
| Đề xuất treo vì NTD không xử lý | Bộ lọc `needsAction` |
| Buổi quá giờ chưa chốt chặn vòng sau | Bộ lọc `needsAction`; NTD đánh dấu hoàn thành / vắng mặt / hủy |
| Lộ lịch phỏng vấn của ứng viên ở công ty khác | Xung đột phía ứng viên với NTD khác chỉ hiện khung giờ (5.9) |
| Job nhắc lịch gửi trùng | UPDATE giành quyền (IR-91) |
| Webcam bị chiếm khi demo 2 trình duyệt cùng máy | Dùng 2 máy hoặc fake device (mục 14) |
| Secret VideoSDK ngắn hơn 32 byte, jjwt từ chối | Kiểm tra lúc khởi động; nếu cần dùng `SecretKeySpec` trực tiếp |
| Lệch múi giờ / đồng hồ máy người dùng | Lưu `TIMESTAMPTZ` UTC, FE gửi ISO-8601 có offset, email ghi rõ giờ Việt Nam, FE đếm ngược theo `serverTime` |
| Map `TIMESTAMPTZ[]` trong Hibernate | Phương án dự phòng: bảng con (mục 6.2) |

---

## Phụ lục A — Tái sử dụng từ Flexin Mono

### A.1. Lấy về (có chỉnh)

| Mono | Smart Job | Chỉnh gì |
| --- | --- | --- |
| `core/interview/config/VideoSdkConfig` | `VideoSdkProperties` | `@ConfigurationProperties` thay `@Value` |
| `VideoSdkServiceImpl.createRoom / endSession / inActiveRoom / generateToken / generatePayload` | `VideoSdkClient` | `RestClient`, jjwt 0.12, `version:2` + `roles`, `autoCloseConfig`, ném lỗi thay vì trả `null`, bỏ deviceId/ipAddress; thêm `listSessions` |
| `VideoSdkServiceImpl.handleWebhook / handleParticipantJoined / handleSessionEnded` | `VideoSdkWebhookHandler` | Bỏ presence Redis; thêm xác thực chữ ký + secret; ghi `interview_call_events` thay call log; xử lý `participant-left` (rớt mạng); dùng `data.start/end` của phiên thay `periodStartedAt` |
| `WebhookTypeConstant`, `VideoSdkConstant` | `videosdk/VideoSdkConstant` | Gộp một file |
| `MobileInterviewServiceImpl.joinVideoCall` (chặn vào sớm, ghi presence ngay ở API) | `InterviewCallService.join` | Thêm chặn vào muộn, tạo phòng lười không giữ khóa |
| `MobileInterviewServiceImplV2.proposeInterviewTime / withdrawProposal / selectInterviewTimeEmployer` | IR-70 … IR-82 | Bảng `interview_reschedule_requests` thay cột JSON; thêm từ chối đề xuất kèm lời nhắn; rút đề xuất trả về trạng thái trước đó (Mono luôn về `SCHEDULED`); kiểm tra giờ theo `min-lead-minutes` (Mono chỉ so với `now`) |
| `validateProposedScheduledTimes`, `MAX_INTERVIEW_TIME_OPTIONS`, giới hạn lượt đề xuất | IR-71, IR-73 | Giới hạn lấy từ `InterviewProperties` thay vì system setting |
| `validateJobSeekerProposalConflicts`, `validateEmployerScheduleConflict` + `confirmConflict` | `InterviewConflictService` (IR-09, IR-75, IR-80) | Gộp một query cho cả hai phía; trả danh sách buổi trùng có ẩn thông tin công ty khác |
| `Interview.startedAt / endedAt / callingTimeSeconds` | `call_started_at`, `call_ended_at`, `call_duration_seconds` | Thêm thời gian có mặt từng người, đối soát API sessions |
| `Interview.@Version` (và ghi chú lost-update) | `Interview.version` | Webhook / job không đi qua `@Version` |
| `InterviewFeedback` | `InterviewFeedback` | Rút về đúng đặc tả 9.3: 3 điểm + nhận xét + PASS/FAIL; khóa `result` sau khi áp |

### A.2. Không lấy

| Mono | Lý do |
| --- | --- |
| Gói phút, ledger, trừ / hoàn phút (`InterviewMinutes*`, `UserSetting.callMinutesLeft`) | Mô hình kinh doanh của Flexin; SmartHire dùng credit chung |
| Presence Redis + Socket.IO (`InterviewPresenceService`, `InterviewSocketEventHandler`) | Đặc tả loại realtime khỏi phạm vi; dùng nhật ký webhook, xem khi tải lại trang |
| NTD gửi nhiều giờ để ứng viên chọn, mời lại (`otherScheduledTimes`, `RE_INVITED`) | Đợt 1 NTD chốt một giờ; ứng viên đề xuất nếu không hợp |
| Trạng thái hợp đồng (`OFFERED_CONTRACT`, `CREATED_CONTRACT`, `REFUSE_SIGN`) | Thuộc module Offer / hợp đồng |
| SQS, OpenSearch index, push notification, AI tools | Hạ tầng không có ở SmartHire |
| Gọi `createRoom` khi chấp nhận lịch | Đổi sang tạo lười ở `join` (nguyên tắc 4) |

### A.3. Lỗi ở Mono không lặp lại

- Webhook không xác thực nguồn gửi.
- `createRoom()` trả `null` khi lỗi → NPE ở `finalizeInterviewAcceptance`.
- `InterviewStatus.fromString` trả `SCHEDULED` cho chuỗi lạ → che lỗi dữ liệu.
- Gửi thông báo ngay trong transaction (`createInterviewEmployer`, `proposeInterviewTime`).
- `selectInterviewTimeEmployer` không kiểm tra giờ được chọn có nằm trong danh sách ứng viên đề xuất.
- Token không có `version: 2` → `roomId` / `participantId` trong token không có tác dụng.

---

## Phụ lục B — Nhật ký quyết định

| Ngày | Quyết định |
| --- | --- |
| 13/10/2026 | Online dùng VideoSDK (credit $20, trả trước, không bị tính phí bất ngờ). Đã loại: Jitsi công khai (người vào đầu phải đăng nhập, nhúng bị cắt 5 phút), Zoom/Google OAuth (phải được duyệt app; Zoom free giới hạn 40 phút và 1 cuộc họp/tài khoản cùng lúc), Daily.co (free 10.000 phút/tháng nhưng tự tính phí khi vượt) |
| 13/10/2026 | **Không làm link họp ngoài (`EXTERNAL_LINK`)**: `ONLINE` luôn là VideoSDK; bỏ cột `meeting_provider`, `meeting_url` |
| 13/10/2026 | **Ứng viên được đề xuất giờ khác**: 1–3 giờ, tối đa 2 lần / buổi; NTD chọn một giờ (→ `CONFIRMED`), từ chối (→ `SCHEDULED` giờ cũ) hoặc dời sang giờ khác. Thêm trạng thái `RESCHEDULE_REQUESTED` và bảng `interview_reschedule_requests` |
| 13/10/2026 | Tạo được buổi phỏng vấn từ `APPLIED`, `REVIEWING`, `INTERVIEW` (không bắt buộc `REVIEWING` như ghi chú 12/10 của application-design), vì `ApplicationStatus.employerTargets()` đã cho `APPLIED → INTERVIEW` |
| 13/10/2026 | Phòng VideoSDK tạo ở lần `join` đầu tiên, không tạo lúc lập lịch |
| 13/10/2026 | Feedback PASS/FAIL đẩy đơn sang `OFFER`/`REJECTED` khi `applyToApplication = true` (thay bằng `nextStep` ngày 14/10) |
| 14/10/2026 | **Giữ webhook** để theo dõi rời phòng / rớt mạng (`interview_call_events`), xác thực bằng chữ ký `videosdk-signature` + secret trên path; bổ sung đối soát bằng `GET /v2/sessions` sau khi kết thúc / đóng phòng |
| 14/10/2026 | **Chặn đổi trạng thái đơn đi vòng**: không chuyển `→ OFFER` khi còn buổi đang mở (IR-100); bỏ `INTERVIEW` khỏi chuyển tay, chỉ vào qua "Mời phỏng vấn" (IR-101) |
| 14/10/2026 | **NTD được biết ứng viên bị trùng lịch, chỉ rõ buổi nào**: buổi của chính NTD hiện đầy đủ; buổi của ứng viên ở công ty khác chỉ hiện khung giờ, không lộ công ty / vị trí (5.9) |
| 14/10/2026 | **Gộp "từ chối" và "hủy" của ứng viên** thành một hành động "Từ chối tham gia" → `DECLINED`; bỏ API `cancel` của ứng viên; `CANCELLED` chỉ do NTD / SYSTEM |
| 14/10/2026 | **Có email nhắc lịch** trước `reminder-minutes-before` (mặc định 60 phút), job `InterviewScheduler` mỗi 5 phút; cùng job đóng phòng quá giờ |
| 14/10/2026 | Sửa sau rà soát: token `version:2` + `roles`; `autoCloseConfig` (token hết hạn không đá người trong phòng); tạo phòng ngoài transaction bằng UPDATE có điều kiện; đổi giờ thì tạo phòng mới; request của ứng viên mang `version`; khóa `result` đánh giá sau khi áp vào đơn; bộ lọc `needsAction`; `serverTime` cho FE; thêm bước 0 spike VideoSDK |
| 14/10/2026 | **Vòng phỏng vấn**: không có bảng vòng riêng, mỗi buổi là một dòng `interviews` có `round_no` (mục 4.4). `round_no` = số buổi `COMPLETED` + 1 — buổi từ chối / hủy / vắng mặt tạo lại vẫn cùng vòng. Thêm `round_title` tùy chọn. Thay cờ `applyToApplication` bằng `nextStep` (`NEXT_ROUND` / `OFFER` / `REJECT` / `DECIDE_LATER`) |
| 14/10/2026 | **Đơn chờ bước tiếp theo** (mục 5.12): đơn `INTERVIEW` không còn buổi mở được gắn `pendingInterviewAction` (`GIVE_FEEDBACK` / `CREATE_NEXT_ROUND` / `DECIDE` / `REINVITE`), lọc được ở danh sách đơn của NTD — tránh đơn treo giữa các vòng. Thêm flow nhiều vòng step by step (mục 4.5) |
| 14/10/2026 | **Triển khai** (bước 1–11). Khác thiết kế: thêm cột `ends_at`; to-one trong module dùng `EAGER` (Hibernate không cho `LAZY` tới entity `@SoftDelete` như `User`, `Application`); `Interview` dùng `@DynamicUpdate` để REST không ghi đè cột do webhook / job cập nhật; đánh giá chỉ đổi trạng thái đơn khi là **buổi mới nhất** của đơn (đánh giá muộn cho vòng cũ không đẩy đơn sang `OFFER`/`REJECTED`); `VIDEOSDK_WEBHOOK_URL` là URL không kèm secret, server tự nối `/{webhook-secret}`; bỏ `ConfirmInterviewRequest` (dùng `VersionRequest`); `cancelled_by` và `CallEventResponse.participant` dùng lại `ApplicationActorType`. Đã chạy E2E trên PostgreSQL thật (migration, validate schema, luồng nhiều vòng, đề xuất giờ, IR-60, IR-100/101, webhook, job nhắc lịch / đóng phòng) với VideoSDK giả lập lỗi |
| 15/10/2026 | **Vòng sau phải có đánh giá `NEXT_ROUND`** (IR-14): trước đây tạo được vòng sau khi vòng trước chưa đánh giá, rồi đánh giá muộn `OFFER` / `REJECT` trả thành công nhưng không đổi đơn (IR-58) — NTD tưởng đã loại / gửi offer. Chặn ở `create`, khớp với `pendingInterviewAction = CREATE_NEXT_ROUND` FE đang dùng. Không theo cách ATS lớn (không chặn, đánh giá tách khỏi đổi trạng thái) vì mỗi tin chỉ có một NTD, không có hiring team |
| 15/10/2026 | Sửa sau rà soát: địa điểm `ONSITE` dùng `addresses` (tỉnh / phường / chi tiết) như công ty và tin tuyển dụng thay cho chuỗi `location`; bỏ `note = "INTERVIEW#<id>"` trong lịch sử đơn; bỏ try-catch `DataIntegrityViolationException` ở service — kiểm tra trước vẫn trả mã lỗi riêng, còn request chạy song song vi phạm unique index thì `GlobalExceptionHandler` trả 409 `COMMON_CONFLICT` |
| 15/10/2026 | **Bỏ `version` ở request**: client không gửi `version`, server chỉ kiểm tra trạng thái hiện tại của buổi; bỏ `VersionRequest`, gộp `CreateInterviewRequest` / `UpdateInterviewRequest` thành `InterviewRequest`; `InterviewResponse` không trả `version`. Giữ `@Version` trên entity cho hai transaction chạy đúng cùng lúc (409 `INTERVIEW_MODIFIED`). Trường hợp màn hình cũ sẽ xử lý bằng thông báo realtime ở bước sau |
| 15/10/2026 | **Bỏ "đơn chờ bước tiếp theo"** (mục 5.12, IR-110 … IR-114): bỏ enum `PendingInterviewAction`, bộ lọc `awaitingNextStep` / `pendingInterviewActions` và số đếm `awaitingNextStep` ở overview. NTD lọc đơn / buổi theo trạng thái là đủ; `interviewSummary` chỉ trả dữ liệu thô `{ currentRoundNo, completedRounds, openInterviewId, latestInterviewId, latestInterviewStatus }` |
| 01/11/2026 | **IR-100 mở rộng**: sang `OFFER` (chuyển tay hoặc gửi offer) ngoài việc không còn buổi mở còn cần buổi `COMPLETED` gần nhất có đánh giá `PASS` (400 `APPLICATION_OFFER_REQUIRES_PASSED_INTERVIEW`). IR-55 không đổi vì đánh giá được lưu trước khi đổi trạng thái. Module Offer xem `docs/application-api.md` mục 5.8, 6.8 |
