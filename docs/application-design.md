# Ứng tuyển (Application) — Đặc tả nghiệp vụ & thiết kế kỹ thuật

| Mục | Nội dung |
| --- | --- |
| Phiên bản | 1.0 — đợt 1 |
| Ngày chốt | 09/10/2026 |
| Trạng thái | Đã triển khai đợt 1 — xem mục 18 cho các điểm khác thiết kế ban đầu |
| Luồng nghiệp vụ | SmartHire Luồng 5 (Ứng tuyển) + Luồng 7 (ATS Pipeline) ở mức tối thiểu |
| Module liên quan | `post`, `resume`, `company`, `user`, `lookup`, `notification/email`, `file` |
| Tài liệu liên quan | `docs/resume-document-architecture.md`, `docs/resume-api.md` |

---

## 1. Tổng quan

### 1.1. Mục tiêu

Tạo bản ghi **đơn ứng tuyển (application)** chính thức giữa ứng viên và một tin tuyển dụng, **cố định nội dung CV tại thời điểm nộp**, và cho nhà tuyển dụng (NTD) xử lý đơn qua các vòng tuyển dụng có trạng thái và lịch sử, tới kết quả cuối cùng (trúng tuyển / từ chối / ứng viên rút).

### 1.2. Phạm vi đợt 1

| Trong phạm vi | Ngoài phạm vi (làm sau) |
| --- | --- |
| Nộp đơn bằng CV tạo bằng builder (`BUILDER`) | CV tải lên dạng file PDF (`UPLOADED`) |
| Kiểm tra điều kiện nộp đơn (eligibility) | AI Screening / điểm phù hợp (Luồng 6) |
| Chống trùng, nộp lại sau khi rút / sau 14 ngày bị từ chối | Module Interview, Offer tự đẩy trạng thái (Luồng 8) |
| Ứng viên: xem danh sách/chi tiết đơn, xem CV đã nộp, đổi CV, rút đơn | Thông báo trong web (chuông, danh sách thông báo) |
| NTD: danh sách, đếm theo trạng thái, chi tiết, đổi trạng thái theo luật, lịch sử, ghi chú nội bộ | Lưu / chặn ứng viên, talent pool, tag |
| Tự đánh dấu "NTD đã xem" và chuyển `REVIEWING` | Thao tác hàng loạt (bulk) |
| Email cho các sự kiện chính | Chat ứng viên ↔ NTD |
| — | Thống kê / dashboard tuyển dụng |

### 1.3. Nguyên tắc

1. **Đơn là bất biến về nội dung đã nộp**: CV, thông tin liên hệ, thư giới thiệu được lưu tại thời điểm nộp; sửa CV gốc không ảnh hưởng đơn.
2. **Trạng thái đi theo luật**: mọi thay đổi trạng thái đi qua một state machine duy nhất và được ghi lịch sử.
3. **NTD quyết định, hệ thống không tự loại**: không có trạng thái nào bị hệ thống tự đẩy sang `REJECTED`.
4. **Không lộ dữ liệu chéo**: NTD chỉ thấy đơn của tin mình sở hữu; ứng viên chỉ thấy đơn của mình; truy cập sai trả `404`.
5. **Tác dụng phụ sau commit**: email (và sau này AI, thông báo) chạy sau khi transaction commit; lỗi gửi không làm hỏng đơn.

---

## 2. Thuật ngữ & quy ước đặt tên

| Thuật ngữ | Nghĩa |
| --- | --- |
| Đơn / application | Một lần ứng viên nộp hồ sơ vào một tin tuyển dụng |
| Tin / post | `EmployerPost` |
| Ứng viên / candidate | User role `JOB_SEEKER` |
| NTD / employer | User role `EMPLOYER`, chủ tin (`employer_posts.employer_id`) |
| CV snapshot | Bản sao JSON toàn bộ nội dung CV (`ResumeSnapshot`) lưu trong đơn — bất biến |
| Đơn đang hiệu lực | Đơn có trạng thái chưa kết thúc: `APPLIED`, `REVIEWING`, `INTERVIEW`, `OFFER` |
| Thời gian chờ nộp lại | Số ngày sau khi bị từ chối mới được nộp lại cùng tin (mặc định 14) |

Quy ước đặt tên:

- Code, DB, API, enum dùng **`resume`**, thống nhất với module hiện có (`Resume`, `ResumeSnapshot`, `RESUME_AVATAR`). Không dùng `cv` trong định danh.
- Đơn ứng tuyển dùng **`application`**: `Application`, bảng `applications`, `ApplicationStatus`. Không dùng `apply`, `post_application`.
- Chữ "CV" chỉ dùng trong text hiển thị cho người dùng (i18n, email, FE).
- Package: `org.backend.application`, cấu trúc giống các module hiện có:

```
org.backend.application
├── config        ApplicationProperties
├── controller    ApplicationController, EmployerApplicationController
├── dto/request   ApplicationFilterRequest (extends BaseFilter, dùng chung 3 vai trò),
│                 SubmitApplicationRequest, ChangeApplicationResumeRequest, WithdrawApplicationRequest,
│                 UpdateApplicationStatusRequest, ApplicationNoteRequest
├── dto/response  ApplicationResponse (dùng cho cả danh sách và chi tiết, bỏ field null),
│                 ApplyEligibilityResponse, ApplicationOverviewResponse,
│                 ApplicationHistoryResponse, ApplicationNoteResponse
├── entity        Application, ApplicationStatusHistory, ApplicationNote
├── enums         ApplicationStatus (chứa luật chuyển trạng thái), ApplicationResumeSource,
│                 ApplicationHistoryAction, ApplicationActorType, ApplyIneligibleReason
├── event         ApplicationEvent, ApplicationEmailListener
├── permissions   ApplicationPermission
├── repository    ApplicationRepository, ApplicationStatusHistoryRepository, ApplicationNoteRepository
└── service       ApplicationService, EmployerApplicationService (+ impl)
```

---

## 3. Tác nhân & phân quyền

| Thao tác | Ứng viên (chủ đơn) | NTD (chủ tin) | Khác |
| --- | --- | --- | --- |
| Kiểm tra điều kiện nộp | ✓ | — | — |
| Nộp đơn | ✓ (role `JOB_SEEKER`) | ✗ 403 | ✗ |
| Xem danh sách / chi tiết đơn | Đơn của mình | Đơn thuộc tin của mình | 404 |
| Xem CV đã nộp | ✓ | ✓ | 404 |
| Đổi CV đã nộp | ✓ (có điều kiện) | ✗ | 404 |
| Rút đơn | ✓ | ✗ | 404 |
| Đổi trạng thái | ✗ | ✓ | 404 |
| Xem lịch sử | ✓ (bản rút gọn) | ✓ (đầy đủ) | 404 |
| Ghi chú nội bộ | ✗ (không thấy) | ✓ CRUD ghi chú của mình | 404 |

- Controller dùng `@PreAuthorize("hasRole('JOB_SEEKER')")`, `@PreAuthorize("hasRole('EMPLOYER')")` như các module hiện có.
- Kiểm tra quyền sở hữu nằm ở service/repository (query luôn kèm `candidate_id` hoặc `post.employer_id`), không chỉ dựa vào role.
- Vì `companies.owner_user_id` là unique (1 công ty = 1 tài khoản NTD), "chủ tin" = `employer_posts.employer_id == currentUser.id`.

---

## 4. Tiền đề phải làm trước

| Mã | Việc | Lý do |
| --- | --- | --- |
| P-01 | **API tin tuyển dụng phía ứng viên**: `POST /api/v1/posts/search`, `GET /api/v1/posts/{id}` — chỉ trả tin "đang nhận đơn" (BR-02) | Hiện chỉ có `/api/v1/employer/posts`, ứng viên chưa có màn Job Detail để nộp đơn. Cho phép truy cập không đăng nhập (`permitAll`) |
| P-02 | **Cấm xóa tin đã có đơn**: `DELETE /api/v1/employer/posts/{id}` trả `400 EMPLOYER_POST_HAS_APPLICATIONS` nếu tồn tại đơn (mọi trạng thái); NTD dùng `CLOSED` thay thế | Tin bị xóa mềm làm đơn trỏ tới bản ghi bị lọc → danh sách "việc đã ứng tuyển" lỗi |
| P-03 | **Đọc snapshot CV không đi qua entity `Resume`** và test xóa CV sau khi nộp | `@SoftDelete` làm CV đã xóa mềm không load được. Từ `0028`, snapshot là cột JSON `applications.resume_snapshot` nên không cần đọc bảng CV |
| P-04 | **Bật xử lý bất đồng bộ**: `@EnableAsync` + `ThreadPoolTaskExecutor` có giới hạn | Gửi email sau commit, không chặn request |
| P-05 | **Cấu hình URL FE** `app.application.candidate-url`, `app.application.employer-url` | Link "Xem đơn" trong email (`<url>/<applicationId>`) |

---

## 5. Vòng đời đơn ứng tuyển

### 5.1. Trạng thái

| Trạng thái | Ý nghĩa | Kết thúc? |
| --- | --- | --- |
| `APPLIED` | Ứng viên vừa nộp, NTD chưa xem | |
| `REVIEWING` | NTD đã mở đơn / đang xem xét | |
| `INTERVIEW` | Đang ở vòng phỏng vấn | |
| `OFFER` | Đã gửi đề nghị làm việc | |
| `HIRED` | Trúng tuyển | ✓ |
| `REJECTED` | NTD từ chối (ở bất kỳ vòng nào) | ✓ |
| `WITHDRAWN` | Ứng viên tự rút | ✓ |

Ghi chú: đặc tả SmartHire dùng `SCREENING`; đổi thành `REVIEWING` để không trùng với trạng thái AI Screening (`PENDING/PROCESSING/COMPLETED/FAILED`) sẽ có ở Luồng 6 — hai khái niệm khác nhau, lưu ở hai nơi khác nhau.

### 5.2. Sơ đồ

```mermaid
stateDiagram-v2
    [*] --> APPLIED: Ứng viên nộp đơn
    APPLIED --> REVIEWING: NTD mở đơn lần đầu (SYSTEM) / NTD chuyển
    APPLIED --> INTERVIEW
    REVIEWING --> INTERVIEW
    INTERVIEW --> OFFER
    OFFER --> HIRED

    APPLIED --> REJECTED
    REVIEWING --> REJECTED
    INTERVIEW --> REJECTED
    OFFER --> REJECTED

    APPLIED --> WITHDRAWN: Ứng viên rút
    REVIEWING --> WITHDRAWN
    INTERVIEW --> WITHDRAWN
    OFFER --> WITHDRAWN

    HIRED --> [*]
    REJECTED --> [*]
    WITHDRAWN --> [*]
```

### 5.3. Bảng chuyển trạng thái

| Từ | Tới | Tác nhân | Điều kiện / dữ liệu bắt buộc |
| --- | --- | --- | --- |
| — | `APPLIED` | Ứng viên | BR-01 … BR-12 |
| `APPLIED` | `REVIEWING` | SYSTEM (NTD mở chi tiết lần đầu) hoặc NTD | — |
| `APPLIED`, `REVIEWING` | `INTERVIEW` | NTD | — |
| `INTERVIEW` | `OFFER` | NTD | — |
| `OFFER` | `HIRED` | NTD | — |
| `APPLIED`, `REVIEWING`, `INTERVIEW`, `OFFER` | `REJECTED` | NTD | `rejectionReasonCode` bắt buộc; `rejectionNote` bắt buộc nếu code = `OTHER` |
| `APPLIED`, `REVIEWING`, `INTERVIEW`, `OFFER` | `WITHDRAWN` | Ứng viên | `withdrawReason` tuỳ chọn |
| `HIRED`, `REJECTED`, `WITHDRAWN` | bất kỳ | — | Không cho phép |

Mọi trường hợp khác → `400 APPLICATION_INVALID_STATUS_TRANSITION` kèm danh sách trạng thái được phép từ trạng thái hiện tại.

Toàn bộ bảng trên nằm trong enum `ApplicationStatus` (`employerTargets()`, `isTerminal()`). Service không tự so sánh status rời rạc.

Đợt 1 chưa có module Interview/Offer nên NTD chuyển tay `INTERVIEW → OFFER → HIRED`. Khi làm Luồng 8, các module đó dùng cùng luật trong `ApplicationStatus` (tác nhân SYSTEM) — không sửa luật.

Ứng viên từ chối offer ngoài hệ thống (gọi điện, email) ở đợt 1: NTD chuyển `REJECTED` với lý do `CANDIDATE_DECLINED_OFFER`, hoặc ứng viên tự rút đơn.

### 5.4. Cờ "NTD đã xem"

- `employer_viewed_at` là **cờ**, không phải trạng thái.
- Set lần đầu khi **chủ tin** gọi `GET /api/v1/employer/applications/{id}`.
- Cùng lúc, nếu đơn đang `APPLIED` → tự chuyển `REVIEWING` (tác nhân SYSTEM, ghi lịch sử), gửi email "NTD đã xem hồ sơ" cho ứng viên.
- NTD đổi trạng thái đơn chưa xem từ danh sách (không mở chi tiết) → cũng set `employer_viewed_at`.
- Đơn đã có `employer_viewed_at` thì ứng viên **không được đổi CV** (BR-15).

### 5.5. Chữ hiển thị của trạng thái

API chỉ trả enum `status`, không trả nhãn; FE tự map enum sang chữ (gợi ý theo bảng dưới). BE chỉ dùng bảng này khi gửi email (key i18n `APPLICATION_STATUS_<STATUS>`, dịch theo ngôn ngữ người nhận).

| Trạng thái | Nhãn (vi) | Nhãn (en) |
| --- | --- | --- |
| `APPLIED` | Đã nộp hồ sơ | Applied |
| `REVIEWING` | NTD đã xem hồ sơ | Viewed by employer |
| `INTERVIEW` | Mời phỏng vấn | Interview |
| `OFFER` | Nhận đề nghị làm việc | Offer received |
| `HIRED` | Trúng tuyển | Hired |
| `REJECTED` | Hồ sơ chưa phù hợp | Not selected |
| `WITHDRAWN` | Đã rút hồ sơ | Withdrawn |

Ứng viên **không** thấy: ghi chú nội bộ, lý do/lời nhắn từ chối khi NTD không chia sẻ (BR-21), tên người thao tác phía NTD.

---

## 6. Quy tắc nghiệp vụ

### 6.1. Nộp đơn

| Mã | Quy tắc | Vi phạm |
| --- | --- | --- |
| BR-01 | Người nộp có role `JOB_SEEKER`, tài khoản `active` | 403 |
| BR-02 | Tin **đang nhận đơn**: tồn tại, chưa xóa, `status = ACTIVE`, (`expireDate` null hoặc > now), (`activeDate` null hoặc ≤ now), công ty `VERIFIED`, và số `HIRED` trong đợt hiện tại chưa đủ `positions` | `400 APPLICATION_POST_NOT_OPEN` hoặc `APPLICATION_POSITIONS_FILLED` (tin không tồn tại → 404) |
| BR-03 | Không dựa vào scheduler: tin quá `expireDate` mà vẫn `ACTIVE` được coi là không nhận đơn | như BR-02 |
| BR-04 | `resumeId` thuộc ứng viên và chưa bị xóa | `404 APPLICATION_RESUME_NOT_FOUND` |
| BR-05 | Có CV thuộc ứng viên, chưa bị xóa; `html` có thể `null` với CV mới tạo/import | Không có CV: eligibility trả `NO_READY_RESUME`; ID CV không hợp lệ: `404 APPLICATION_RESUME_NOT_FOUND` |
| BR-07 | Đơn lưu `resume_snapshot` = JSON toàn bộ nội dung CV tại lúc nộp; nộp xong sửa CV gốc không ảnh hưởng đơn | — |
| BR-08 | Thông tin liên hệ: `fullName` bắt buộc ≤ 100; `email` bắt buộc, đúng định dạng, ≤ 100; `phone` bắt buộc, `^(0\|\+84)[0-9]{9,10}$` | `400 COMMON_VALIDATION_FAILED` |
| BR-09 | `coverLetter` tuỳ chọn, text thuần, ≤ 3000 ký tự; FE hiển thị dạng text (không render HTML) | 400 validation |
| BR-10 | Đơn mới có `status = APPLIED`, `resume_source = BUILDER`, `status_changed_at = now`; ghi lịch sử `SUBMITTED` | — |
| BR-11 | Email xác thực: hệ thống đã chặn đăng nhập khi chưa xác thực (`AUTH_EMAIL_NOT_VERIFIED`), không cần kiểm tra lại | — |
| BR-12 | Sau commit: gửi email cho ứng viên; gửi email cho NTD **chỉ khi** `post.receiveNotifyNewApplication = true` | Lỗi gửi chỉ log |

### 6.2. Chống trùng & nộp lại

| Mã | Quy tắc |
| --- | --- |
| BR-13 | Mỗi ứng viên tối đa **1 đơn đang hiệu lực hoặc `HIRED`** trên một tin trong cùng đợt tuyển. Bảo đảm ở DB bằng partial unique index (mục 7.1). Request trùng (double-click, 2 tab) → `409 APPLICATION_ALREADY_EXISTS` |
| BR-14 | Nộp lại dựa trên **đơn gần nhất trong đợt hiện tại** của ứng viên cho tin đó; đơn của đợt cũ không chặn nộp ở đợt mới: |

| Đơn gần nhất | Kết quả |
| --- | --- |
| Không có | Được nộp |
| `WITHDRAWN` | Được nộp ngay |
| `REJECTED` | Được nộp khi `now ≥ status_changed_at + reapply-cooldown-days`; trước đó → `400 APPLICATION_REAPPLY_TOO_SOON` (kèm ngày được nộp lại) |
| `HIRED` | `400 APPLICATION_ALREADY_HIRED` |
| Đang hiệu lực | `409 APPLICATION_ALREADY_EXISTS` |

- Nộp lại luôn tạo **đơn mới**; đơn cũ giữ nguyên trạng thái và lịch sử.
- Cấu hình:

```yaml
app:
  application:
    reapply-cooldown-days: ${APP_APPLICATION_REAPPLY_COOLDOWN_DAYS:14}
```

  `@Min(0)`; `0` = nộp lại ngay (dùng khi demo). Tính theo khoảng thời gian tuyệt đối: `reapplyAvailableAt = rejectedAt + N × 24h`.
- Lý do chọn 14 ngày: đủ để ứng viên sửa CV và thử lại trong thời gian tin còn mở (tin thường mở khoảng 30 ngày), nhưng không đủ ngắn để spam NTD.

### 6.3. Đổi CV đã nộp

| Mã | Quy tắc | Vi phạm |
| --- | --- | --- |
| BR-15 | Chỉ khi đơn `APPLIED` **và** `employer_viewed_at` null | `400 APPLICATION_RESUME_CHANGE_NOT_ALLOWED` |
| BR-16 | CV mới phải thoả BR-04, BR-05 (có thể là CV khác hoặc chính CV đó); luôn chụp lại snapshot mới | như BR-04, BR-05 |
| BR-18 | Ghi lịch sử `RESUME_CHANGED` (from = to = `APPLIED`, note = "v3 → v5"); **không** gửi email (NTD chưa xem nên không cần báo) | — |

Chi tiết đơn không báo CV gốc đã đổi sau khi nộp; FE hiện nút cập nhật CV khi `canChangeResume = true` (BR-15).

### 6.4. Rút đơn

| Mã | Quy tắc | Vi phạm |
| --- | --- | --- |
| BR-19 | Rút được ở mọi trạng thái chưa kết thúc | `400 APPLICATION_WITHDRAW_NOT_ALLOWED` |
| BR-20 | `withdrawReason` tuỳ chọn ≤ 500; ghi lịch sử `WITHDRAWN`; gửi email cho NTD | — |

### 6.5. Xử lý của NTD

| Mã | Quy tắc |
| --- | --- |
| BR-21 | Từ chối: `rejectionReasonCode` bắt buộc, thuộc lookup `APPLICATION_REJECTION_REASON` đang active (`400 APPLICATION_REJECTION_REASON_INVALID`); `rejectionNote` ≤ 1000, bắt buộc khi code = `OTHER` (`400 APPLICATION_REJECTION_NOTE_REQUIRED`); `shareReasonWithCandidate` mặc định `false` |
| BR-22 | `shareReasonWithCandidate = false` → API ứng viên và email chỉ hiện "Hồ sơ chưa phù hợp", không trả `rejectionReasonCode`, `rejectionNote`. `true` → trả cả hai; FE đổi mã sang tên qua `GET /api/v1/lookups/APPLICATION_REJECTION_REASON` |
| BR-23 | Email từ chối luôn ghi ngày được nộp lại (theo BR-14), không phụ thuộc BR-22 |
| BR-24 | Đổi trạng thái gửi kèm `version` (optimistic lock). Lệch → `409 APPLICATION_MODIFIED`, FE tải lại đơn |
| BR-25 | Đơn vẫn xử lý được khi tin `CLOSED`/`EXPIRED`, hoặc công ty chưa/không còn `VERIFIED` — chỉ chặn đơn **mới** |
| BR-26 | Khi ứng viên chấp nhận offer và số đơn `HIRED` trong đợt hiện tại ≥ `positions`, bài chuyển `CLOSED`, ngừng nhận đơn mới và response trả `positionsFilled = true` |
| BR-27 | Ghi chú nội bộ ≤ 2000 ký tự; chỉ tác giả sửa/xóa (xóa mềm); ứng viên không bao giờ thấy |

### 6.6. Dữ liệu tin và CV sau khi nộp

| Mã | Quy tắc |
| --- | --- |
| BR-28 | NTD sửa nội dung tin sau khi có đơn: cho phép; đơn hiển thị nội dung tin hiện tại (không snapshot tin) |
| BR-29 | Tin đã có đơn không xóa được (P-02) |
| BR-30 | Ứng viên xóa CV gốc: cho phép; đơn vẫn xem được CV đã nộp (P-03) |
| BR-31 | Ảnh đại diện trong CV là `RESUME_AVATAR` có thể tải bằng file API. FE editor **phải nhúng ảnh** (data URI đã thu nhỏ) vào HTML khi lưu version để snapshot không phụ thuộc file gốc, đúng như `resume-document-architecture.md` |

---

## 7. Mô hình dữ liệu

### 7.1. Bảng `applications`

| Cột | Kiểu | Ràng buộc | Ghi chú |
| --- | --- | --- | --- |
| `id` | `BIGSERIAL` | PK | |
| `post_id` | `BIGINT` | NOT NULL, FK `employer_posts(id)` | |
| `candidate_id` | `BIGINT` | NOT NULL, FK `users(id)` | |
| `resume_source` | `VARCHAR(20)` | NOT NULL, DEFAULT `'BUILDER'` | Đợt 1 chỉ `BUILDER` |
| `resume_id` | `BIGINT` | NOT NULL, FK `resumes(id)` | Tên CV, gợi ý "có bản mới" |
| `resume_snapshot` | `JSONB` | NOT NULL | **Snapshot** nội dung CV (từ `0028`, thay cho `resume_version_id`) |
| `full_name` | `VARCHAR(100)` | NOT NULL | Snapshot liên hệ |
| `email` | `VARCHAR(100)` | NOT NULL | |
| `phone` | `VARCHAR(20)` | NOT NULL | |
| `cover_letter` | `TEXT` | NULL | ≤ 3000 (validate ở DTO) |
| `status` | `VARCHAR(30)` | NOT NULL, CHECK thuộc enum | |
| `status_changed_at` | `TIMESTAMPTZ` | NOT NULL | Sort, tính thời gian chờ nộp lại |
| `employer_viewed_at` | `TIMESTAMPTZ` | NULL | Cờ "NTD đã xem" |
| `rejection_reason_code` | `VARCHAR(50)` | NULL | Lookup `APPLICATION_REJECTION_REASON` |
| `rejection_note` | `TEXT` | NULL | ≤ 1000 |
| `rejection_shared` | `BOOLEAN` | NOT NULL, DEFAULT `FALSE` | BR-22 |
| `withdraw_reason` | `TEXT` | NULL | ≤ 500 |
| `version` | `BIGINT` | NOT NULL, DEFAULT 0 | `@Version` |
| `created_by`, `created_at`, `last_modified_by`, `last_modified_at` | | | `AbstractAuditingEntity`; `created_at` = thời điểm nộp |
| `is_deleted` | `BOOLEAN` | NOT NULL, DEFAULT `FALSE` | `SoftDeleteEntity`; nghiệp vụ không xóa đơn |

Index:

| Tên | Định nghĩa | Dùng cho |
| --- | --- | --- |
| `uk_applications_live_post_round_candidate` | `UNIQUE (post_id, recruitment_round, candidate_id) WHERE status NOT IN ('WITHDRAWN', 'REJECTED') AND NOT is_deleted` | BR-13 |
| `idx_applications_post_status` | `(post_id, status)` | Danh sách / đếm của NTD |
| `idx_applications_post_candidate_created` | `(post_id, candidate_id, created_at DESC)` | Tìm đơn gần nhất (BR-14) |
| `idx_applications_post_round_created` | `(post_id, recruitment_round, created_at DESC)` | Danh sách theo đợt tuyển |
| `idx_applications_candidate_created` | `(candidate_id, created_at DESC)` | "Việc đã ứng tuyển" |

### 7.2. Bảng `application_status_histories`

| Cột | Kiểu | Ràng buộc | Ghi chú |
| --- | --- | --- | --- |
| `id` | `BIGSERIAL` | PK | |
| `application_id` | `BIGINT` | NOT NULL, FK `applications(id)` | |
| `action` | `VARCHAR(30)` | NOT NULL | `SUBMITTED`, `STATUS_CHANGED`, `RESUME_CHANGED`, `WITHDRAWN` |
| `from_status` | `VARCHAR(30)` | NULL | null khi `SUBMITTED` |
| `to_status` | `VARCHAR(30)` | NOT NULL | |
| `actor_type` | `VARCHAR(20)` | NOT NULL | `CANDIDATE`, `EMPLOYER`, `SYSTEM` |
| `actor_user_id` | `BIGINT` | NULL, FK `users(id)` | null khi `SYSTEM` |
| `reason_code` | `VARCHAR(50)` | NULL | Lý do từ chối |
| `note` | `TEXT` | NULL | Lời nhắn từ chối / lý do rút / "v3 → v5" |
| audit | | | Bản ghi chỉ thêm, không sửa, không xóa |

Index: `(application_id, created_at)`.

Lịch sử ứng viên thấy: mọi dòng, nhưng ẩn `actor_user_id`; ẩn `reason_code`, `note` của dòng từ chối khi `rejection_shared = false`.

### 7.3. Bảng `application_notes`

| Cột | Kiểu | Ràng buộc |
| --- | --- | --- |
| `id` | `BIGSERIAL` | PK |
| `application_id` | `BIGINT` | NOT NULL, FK `applications(id)` |
| `author_id` | `BIGINT` | NOT NULL, FK `users(id)` |
| `content` | `VARCHAR(2000)` | NOT NULL |
| audit, `is_deleted` | | |

Index: `(application_id, created_at)`.

### 7.4. Lookup lý do từ chối

`LookupTypes.APPLICATION_REJECTION_REASON = "APPLICATION_REJECTION_REASON"`, seed trong migration:

| code | name | name_en |
| --- | --- | --- |
| `NOT_ENOUGH_EXPERIENCE` | Chưa đủ kinh nghiệm | Not enough experience |
| `SKILLS_NOT_MATCH` | Kỹ năng chưa phù hợp | Skills do not match |
| `EDUCATION_NOT_MATCH` | Trình độ học vấn chưa phù hợp | Education does not match |
| `SALARY_NOT_MATCH` | Mức lương mong muốn chưa phù hợp | Salary expectation does not match |
| `LOCATION_NOT_MATCH` | Địa điểm làm việc chưa phù hợp | Location does not match |
| `POSITION_FILLED` | Vị trí đã tuyển đủ | Position already filled |
| `FAILED_INTERVIEW` | Chưa đạt vòng phỏng vấn | Did not pass the interview |
| `CANDIDATE_DECLINED_OFFER` | Ứng viên từ chối đề nghị | Candidate declined the offer |
| `CANDIDATE_UNREACHABLE` | Không liên lạc được với ứng viên | Candidate unreachable |
| `OTHER` | Lý do khác | Other |

### 7.5. Migration

File `0027-create-applications.yaml`, cùng phong cách SQL thuần như `0021-create-resumes.yaml`. Sau đó `0028-remove-resume-versions.yaml` thay `resume_version_id` bằng `resume_snapshot JSONB` (mục 7.1):

```sql
CREATE TABLE applications (
id BIGSERIAL PRIMARY KEY,
post_id BIGINT NOT NULL REFERENCES employer_posts(id),
candidate_id BIGINT NOT NULL REFERENCES users(id),
resume_source VARCHAR(20) NOT NULL DEFAULT 'BUILDER',
resume_id BIGINT NOT NULL REFERENCES resumes(id),
resume_version_id BIGINT NOT NULL REFERENCES resume_versions(id),
full_name VARCHAR(100) NOT NULL,
email VARCHAR(100) NOT NULL,
phone VARCHAR(20) NOT NULL,
cover_letter TEXT,
status VARCHAR(30) NOT NULL,
status_changed_at TIMESTAMPTZ NOT NULL,
employer_viewed_at TIMESTAMPTZ,
rejection_reason_code VARCHAR(50),
rejection_note TEXT,
rejection_shared BOOLEAN NOT NULL DEFAULT FALSE,
withdraw_reason TEXT,
version BIGINT NOT NULL DEFAULT 0,
created_by VARCHAR(100),
created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
last_modified_by VARCHAR(100),
last_modified_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
CONSTRAINT ck_applications_status CHECK (status IN
  ('APPLIED','REVIEWING','INTERVIEW','OFFER','HIRED','REJECTED','WITHDRAWN')),
CONSTRAINT ck_applications_resume_source CHECK (resume_source IN ('BUILDER'))
);
CREATE UNIQUE INDEX uk_applications_live_post_candidate ON applications(post_id, candidate_id)
  WHERE status NOT IN ('WITHDRAWN','REJECTED') AND NOT is_deleted;
CREATE INDEX idx_applications_post_status ON applications(post_id, status);
CREATE INDEX idx_applications_post_candidate_created ON applications(post_id, candidate_id, created_at DESC);
CREATE INDEX idx_applications_candidate_created ON applications(candidate_id, created_at DESC);

CREATE TABLE application_status_histories (
id BIGSERIAL PRIMARY KEY,
application_id BIGINT NOT NULL REFERENCES applications(id),
action VARCHAR(30) NOT NULL,
from_status VARCHAR(30),
to_status VARCHAR(30) NOT NULL,
actor_type VARCHAR(20) NOT NULL,
actor_user_id BIGINT REFERENCES users(id),
reason_code VARCHAR(50),
note TEXT,
created_by VARCHAR(100),
created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
last_modified_by VARCHAR(100),
last_modified_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_application_histories_application ON application_status_histories(application_id, created_at);

CREATE TABLE application_notes (
id BIGSERIAL PRIMARY KEY,
application_id BIGINT NOT NULL REFERENCES applications(id),
author_id BIGINT NOT NULL REFERENCES users(id),
content VARCHAR(2000) NOT NULL,
created_by VARCHAR(100),
created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
last_modified_by VARCHAR(100),
last_modified_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
is_deleted BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_application_notes_application ON application_notes(application_id, created_at);
```

Kèm `INSERT` lookup ở 7.4 (changeSet riêng `0027-seed-application-rejection-reasons`).

### 7.6. Entity

- `Application extends SoftDeleteEntity`: `@ManyToOne(EAGER)` tới `EmployerPost`, `User candidate`; `resumeId` giữ dạng `Long` (không map quan hệ, tránh vấn đề P-03); `resumeSnapshot` là `String` map `@JdbcTypeCode(SqlTypes.JSON)` (so sánh chuỗi khi dirty-check, không làm tăng `@Version` ngoài ý muốn); `@Enumerated(STRING)` cho `status`, `resumeSource`; `@Version Long version`.
- Mọi quan hệ to-one tới entity có `@SoftDelete` (User, EmployerPost, Application) dùng `EAGER`: Hibernate 6.6 không cho map `LAZY` (lỗi `cannot be mapped as LAZY as its associated entity is defined with @SoftDelete`), cùng quy ước với `Resume.user`, `ResumeVersion.resume`.
- `ApplicationStatusHistory extends AbstractAuditingEntity` (không xóa mềm).
- `ApplicationNote extends SoftDeleteEntity`.

---

## 8. API

Quy ước chung (giống module hiện có): response bọc `ApiResponse<T>`; danh sách dùng `POST .../search`, body filter có `page` (mặc định 0), `size` (mặc định 20, tối đa 100), trả `ApiResponse<PageResponse<T>>`; thời gian dạng ISO-8601 UTC.

### 8.1. Tiền đề — API tin cho ứng viên (P-01)

| Method | Path | Quyền | Ghi chú |
| --- | --- | --- | --- |
| POST | `/api/v1/posts/search` | Công khai | Chỉ tin đang nhận đơn (BR-02). Filter: `keyword`, `jobPositionCode`, `workType`, `jobType`, `experienceLevelCode`, `skillCodes`, `location`, `salaryMin`; sort mới nhất |
| GET | `/api/v1/posts/{id}` | Công khai | Tin không còn nhận đơn vẫn trả (để ứng viên xem tin đã nộp), kèm `acceptingApplications: false` |

### 8.2. Ứng viên — `ApplicationController` (`hasRole('JOB_SEEKER')`)

#### `GET /api/v1/posts/{postId}/apply-eligibility`

Dùng để FE quyết định hiển thị nút Ứng tuyển và điền sẵn modal.

```json
{
  "canApply": false,
  "reason": "REAPPLY_COOLDOWN",
  "existingApplicationId": 41,
  "reapplyAvailableAt": "2026-10-23T03:00:00Z",
  "resumes": [
    { "id": 12, "title": "CV Backend Java", "primary": true,
      "templateCode": "basic", "resumeSource": "UPLOADED",
      "lastSavedAt": "2026-10-08T10:00:00Z" }
  ],
  "fullName": "Nguyễn Văn A",
  "email": "a@example.com",
  "phone": "0912345678"
}
```

`reason` (`ApplyIneligibleReason`), xét theo thứ tự:

| reason | Khi nào | FE |
| --- | --- | --- |
| `POST_NOT_OPEN` | BR-02 không thoả | Ẩn nút, hiện "Tin đã ngừng nhận hồ sơ" |
| `ALREADY_APPLIED` | Có đơn đang hiệu lực | "Đã ứng tuyển · <ngày>" + link đơn |
| `ALREADY_HIRED` | Đơn gần nhất `HIRED` | "Bạn đã trúng tuyển vị trí này" |
| `REAPPLY_COOLDOWN` | Đơn gần nhất `REJECTED`, chưa hết thời gian chờ | "Bạn có thể ứng tuyển lại từ <ngày>" |
| `NO_READY_RESUME` | Không có CV nào | CTA "Tạo CV" |
| `null` | `canApply = true` | Nút Ứng tuyển |

`fullName`, `email`, `phone` lấy từ nội dung hiện tại của CV chính (nếu có); trường nào thiếu thì lấy từ tài khoản. `phone` có thể là `null` nếu cả CV và tài khoản đều chưa có.

#### `POST /api/v1/posts/{postId}/applications`

```json
{
  "resumeSource": "BUILDER",
  "resumeId": 12,
  "fullName": "Nguyễn Văn A",
  "email": "a@example.com",
  "phone": "0912345678",
  "coverLetter": "Em xin ứng tuyển vị trí Backend Java Intern..."
}
```

Response: `CandidateApplicationDetailResponse`. Lỗi: `APPLICATION_POST_NOT_OPEN`, `APPLICATION_RESUME_NOT_FOUND`, `APPLICATION_ALREADY_EXISTS`, `APPLICATION_ALREADY_HIRED`, `APPLICATION_REAPPLY_TOO_SOON`, validation.

#### `POST /api/v1/applications/search`

Filter: `statuses[]`, `keyword` (tiêu đề tin, tên công ty), `page`, `size`. Sort `created_at DESC`.

`CandidateApplicationSummaryResponse`:

```json
{
  "id": 41,
  "status": "REVIEWING",
  "appliedAt": "2026-10-09T02:00:00Z",
  "statusChangedAt": "2026-10-09T05:30:00Z",
  "post": { "id": 7, "title": "Backend Java Intern", "acceptingApplications": true },
  "company": { "id": 3, "name": "Công ty ABC", "logoUrl": "..." },
  "resume": { "id": 12, "title": "CV Backend Java" }
}
```

#### `GET /api/v1/applications/{id}`

`CandidateApplicationDetailResponse` = summary + `fullName`, `email`, `phone`, `coverLetter`, `employerViewed` (boolean, không trả thời điểm), `canChangeResume`, `canWithdraw`, `rejection` (`{ reasonCode, reasonLabel, note }` — chỉ khi `rejection_shared`), `reapplyAvailableAt` (khi `REJECTED`), `histories[]` (đã lọc theo 7.2), `version`.

#### `GET /api/v1/applications/{id}/resume`

Trả `ResumeContentResponse` (tái dùng DTO module resume) dựng từ `resume_snapshot`.

#### `PATCH /api/v1/applications/{id}/resume`

```json
{ "resumeId": 15, "version": 0 }
```

Lỗi: `APPLICATION_RESUME_CHANGE_NOT_ALLOWED`, các lỗi BR-04, BR-05, `APPLICATION_MODIFIED`.

#### `POST /api/v1/applications/{id}/withdraw`

```json
{ "withdrawReason": "Đã nhận việc ở công ty khác", "version": 2 }
```

Lỗi: `APPLICATION_WITHDRAW_NOT_ALLOWED`, `APPLICATION_MODIFIED`.

### 8.3. Nhà tuyển dụng — `EmployerApplicationController` (`hasRole('EMPLOYER')`)

#### `POST /api/v1/employer/applications/search`

```json
{
  "postId": 7,
  "statuses": ["APPLIED", "REVIEWING"],
  "viewed": false,
  "keyword": "nguyen",
  "appliedFrom": "2026-10-01T00:00:00Z",
  "appliedTo": "2026-10-31T23:59:59Z",
  "sort": "APPLIED_AT_DESC",
  "page": 0,
  "size": 20
}
```

- `postId` null → mọi tin của NTD.
- `keyword` tìm trong `full_name`, `email`, `phone` của đơn.
- Sắp xếp cố định: mới nộp trước (`created_at DESC, id DESC`).

Mỗi phần tử là `ApplicationResponse` rút gọn: `id`, `status`, `appliedAt`, `statusChangedAt`, `viewed`, `version`, `postId`, `postTitle`, `postStatus`, `company`, `candidateId`, `fullName`, `email`, `phone`, `resumeId`.

#### `GET /api/v1/employer/applications/overview?postId=7`

`postId` bỏ trống = mọi tin. "Chưa xem" chính là `byStatus.APPLIED` (mở đơn lần đầu luôn chuyển sang `REVIEWING`). Response:

```json
{
  "total": 12,
  "byStatus": { "APPLIED": 3, "REVIEWING": 4, "INTERVIEW": 3,
                "OFFER": 0, "HIRED": 1, "REJECTED": 1, "WITHDRAWN": 0 }
}
```

FE dùng làm tab: Tất cả / Mới / Đang xem xét / Phỏng vấn / Offer / Trúng tuyển / Từ chối / Đã rút.

#### `GET /api/v1/employer/applications/{id}`

Áp dụng mục 5.4 (set viewed, auto `REVIEWING`). `ApplicationResponse` đầy đủ: phần rút gọn + `coverLetter`, `rejectionReasonCode`, `rejectionNote`, `rejectionShared`, `withdrawReason`, `allowedNextStatuses[]` (để FE chỉ hiện nút hợp lệ), `previousApplications[]` (đơn cũ của cùng ứng viên cho cùng tin), `histories[]`.

#### `GET /api/v1/employer/applications/{id}/resume`

Như 8.2. **Không** set cờ đã xem (cờ chỉ set khi mở chi tiết).

#### `PATCH /api/v1/employer/applications/{id}/status`

```json
{
  "toStatus": "REJECTED",
  "rejectionReasonCode": "SKILLS_NOT_MATCH",
  "rejectionNote": "Vị trí cần kinh nghiệm Spring Boot thực tế.",
  "shareReasonWithCandidate": true,
  "version": 3
}
```

Response: `ApplicationResponse` đầy đủ + `positionsFilled` (BR-26). Lỗi: `APPLICATION_INVALID_STATUS_TRANSITION`, `APPLICATION_REJECTION_REASON_REQUIRED`, `APPLICATION_REJECTION_REASON_INVALID`, `APPLICATION_REJECTION_NOTE_REQUIRED`, `APPLICATION_MODIFIED`.

#### `GET /api/v1/employer/applications/{id}/histories`

Toàn bộ lịch sử, gồm tên người thao tác.

#### Ghi chú nội bộ

| Method | Path | Body |
| --- | --- | --- |
| GET | `/api/v1/employer/applications/{id}/notes` | — (mới nhất trước) |
| POST | `/api/v1/employer/applications/{id}/notes` | `{ "content": "..." }` |
| PUT | `/api/v1/employer/applications/{id}/notes/{noteId}` | `{ "content": "..." }` |
| DELETE | `/api/v1/employer/applications/{id}/notes/{noteId}` | — |

#### Bổ sung cho `EmployerPostResponse`

**Chưa làm ở đợt 1.** FE dùng `overview?postId=` cho từng tin. Khi cần badge trên danh sách tin: thêm `applicationCount`, `newApplicationCount` bằng một query `GROUP BY post_id` cho cả trang.

---

## 9. Mã lỗi

Thêm vào `ErrorMessage` và `messages-vi/en.properties`. `BaseException` đã hỗ trợ `args` cho tham số trong message.

| Mã | HTTP | Khi nào | Message (vi) |
| --- | --- | --- | --- |
| `APPLICATION_NOT_FOUND` | 404 | Không tồn tại hoặc không có quyền | Không tìm thấy đơn ứng tuyển |
| `APPLICATION_POST_NOT_OPEN` | 400 | BR-02 | Tin tuyển dụng không còn nhận hồ sơ |
| `APPLICATION_ALREADY_EXISTS` | 409 | BR-13 | Bạn đã ứng tuyển tin này |
| `APPLICATION_ALREADY_HIRED` | 400 | BR-14 | Bạn đã trúng tuyển vị trí này |
| `APPLICATION_REAPPLY_TOO_SOON` | 400 | BR-14 | Bạn có thể ứng tuyển lại từ ngày {0} |
| `APPLICATION_RESUME_NOT_FOUND` | 404 | BR-04 | Không tìm thấy CV |
| `APPLICATION_RESUME_CHANGE_NOT_ALLOWED` | 400 | BR-15 | Không thể đổi CV vì nhà tuyển dụng đã xem hồ sơ |
| `APPLICATION_WITHDRAW_NOT_ALLOWED` | 400 | BR-19 | Đơn đã kết thúc, không thể rút |
| `APPLICATION_INVALID_STATUS_TRANSITION` | 400 | 5.3 | Không thể chuyển từ {0} sang {1} |
| `APPLICATION_REJECTION_REASON_REQUIRED` | 400 | BR-21 | Vui lòng chọn lý do từ chối |
| `APPLICATION_REJECTION_REASON_INVALID` | 400 | BR-21 | Lý do từ chối không hợp lệ |
| `APPLICATION_REJECTION_NOTE_REQUIRED` | 400 | BR-21 | Vui lòng nhập lý do cụ thể |
| `APPLICATION_MODIFIED` | 409 | BR-24 | Đơn vừa được cập nhật, vui lòng tải lại |
| `APPLICATION_NOTE_NOT_FOUND` | 404 | Ghi chú không tồn tại / không phải của mình | Không tìm thấy ghi chú |
| `EMPLOYER_POST_HAS_APPLICATIONS` | 400 | P-02 | Tin đã có hồ sơ ứng tuyển, chỉ có thể đóng tin |

Kỹ thuật:
- BR-13: insert bằng `saveAndFlush` để bắt `DataIntegrityViolationException` (tên constraint `uk_applications_live_post_candidate`) ngay trong service và đổi thành `APPLICATION_ALREADY_EXISTS`.
- BR-24: bắt `ObjectOptimisticLockingFailureException` trong `GlobalExceptionHandler` → `APPLICATION_MODIFIED`; ngoài ra so `request.version` với `entity.version` trước khi sửa.

---

## 10. Email

Đợt 1 **chỉ dùng email**. Thêm `EmailTemplateCode` (đủ bản vi/en, cùng layout với `EMAIL_VERIFICATION`), gửi theo ngôn ngữ người nhận như email xác thực hiện tại.

| Template | Sự kiện | Người nhận | Placeholder chính |
| --- | --- | --- | --- |
| `APPLICATION_SUBMITTED` | Nộp đơn | Ứng viên | `fullName`, `postTitle`, `companyName`, `appliedAt`, `applicationUrl` |
| `APPLICATION_NEW_CANDIDATE` | Nộp đơn, nếu `receiveNotifyNewApplication = true` | NTD | `employerName`, `candidateName`, `postTitle`, `applicationUrl` |
| `APPLICATION_STATUS_CHANGED` | Chuyển sang `REVIEWING`, `INTERVIEW`, `OFFER`, `HIRED`, `REJECTED` | Ứng viên | `fullName`, `postTitle`, `companyName`, `statusLabel`, `messageBlock`, `applicationUrl` |
| `APPLICATION_WITHDRAWN` | Ứng viên rút đơn | NTD | `employerName`, `candidateName`, `postTitle`, `withdrawReason`, `applicationUrl` |

- `messageBlock` cho `REJECTED`: lý do + lời nhắn nếu `rejection_shared`, và luôn có dòng "Bạn có thể ứng tuyển lại vị trí này từ ngày …" (BR-23).
- `REVIEWING` chỉ gửi **một** email ("NTD đã xem hồ sơ"), dù do SYSTEM hay NTD chuyển.
- Không gửi email khi đổi CV (BR-18).
- Email đến địa chỉ **tài khoản** của ứng viên (`users.email`), không phải email liên hệ trong đơn.
- `applicationUrl` = `app.frontend-url` + đường dẫn FE của đơn (P-05).

---

## 11. Sự kiện nội bộ & xử lý bất đồng bộ

```mermaid
sequenceDiagram
    actor C as Ứng viên
    participant API as ApplicationController
    participant S as ApplicationService
    participant DB as PostgreSQL
    participant L as ApplicationEmailListener (@Async)
    participant M as EmailService

    C->>API: POST /posts/{id}/applications
    API->>S: submit(postId, request)
    S->>DB: load post, company, resume
    S->>S: kiểm tra BR-01..BR-09, BR-13, BR-14
    S->>DB: saveAndFlush(application APPLIED) + history SUBMITTED
    S-->>S: publish ApplicationEvent(SUBMITTED)
    S->>DB: COMMIT
    API-->>C: 200 CandidateApplicationDetailResponse
    DB-->>L: AFTER_COMMIT
    L->>M: APPLICATION_SUBMITTED (ứng viên)
    L->>M: APPLICATION_NEW_CANDIDATE (NTD, nếu bật)
```

| Event | Phát khi | Listener đợt 1 | Listener sau này |
| --- | --- | --- | --- |
| `ApplicationEvent(applicationId, SUBMITTED)` | Nộp đơn | Email | AI Screening (Luồng 6), thông báo trong web |
| `ApplicationEvent(applicationId, STATUS_CHANGED)` | Mọi lần đổi trạng thái (trừ `WITHDRAWN`) | Email | Thông báo trong web, thống kê |
| `ApplicationEvent(applicationId, WITHDRAWN)` | Ứng viên rút | Email | Thông báo trong web |

- Listener dùng `@TransactionalEventListener(phase = AFTER_COMMIT)` + `@Async`; event chỉ mang id, listener tự load dữ liệu (transaction mới, read-only).
- Lỗi trong listener chỉ log, không retry ở đợt 1.
- Thêm kênh mới (thông báo trong web, AI) = thêm listener, **không sửa** service ứng tuyển.

---

## 12. Kịch bản nghiệp vụ

### KB-01 — Nộp đơn thành công

1. Ứng viên mở Job Detail; FE gọi `apply-eligibility` → `canApply = true`.
2. Bấm **Ứng tuyển** → modal: chọn CV (mặc định CV chính, xem trước HTML version hiện tại), thông tin liên hệ điền sẵn, ô thư giới thiệu.
3. Bấm **Nộp hồ sơ** → BE kiểm tra BR-01 … BR-14, tạo đơn `APPLIED` + lịch sử `SUBMITTED`.
4. Sau commit: email xác nhận cho ứng viên; email cho NTD nếu bật.
5. FE: nút chuyển thành "Đã ứng tuyển · 09/10/2026", toast có link "Xem việc đã ứng tuyển".

### KB-02 — Bấm nộp 2 lần / 2 tab

Request đầu tạo đơn; request sau vấp unique index → `409 APPLICATION_ALREADY_EXISTS`. Chỉ có 1 đơn, 1 lượt email.

### KB-03 — Tin hết hạn nhưng vẫn `ACTIVE`

`expireDate` đã qua → eligibility trả `POST_NOT_OPEN`; gọi thẳng API → `400 APPLICATION_POST_NOT_OPEN`.

### KB-04 — CV vừa được sửa ở tab khác

Không chặn: đơn chụp nội dung CV tại thời điểm bấm nộp, kể cả khi tab khác vừa lưu sau lúc xem trước.

### KB-05 — CV chưa lưu HTML

CV mới tạo/import (`html = null`) vẫn xuất hiện trong danh sách `resumes` của eligibility và có thể được nộp. Với CV builder, đơn chụp profile, các mục và revision template; khi xem đơn, BE trả `templateHtml` nếu chưa có HTML riêng. Với CV upload, BE trả file gốc qua `sourceFile` và không trả HTML. `NO_READY_RESUME` chỉ còn nghĩa là ứng viên không có CV nào, giữ mã response cũ để FE tương thích.

### KB-06 — Sửa CV sau khi nộp

1. Ứng viên nộp CV, sau đó sửa CV. NTD vẫn thấy bản đã nộp (snapshot).
2. NTD chưa xem → `canChangeResume = true` → ứng viên bấm **Cập nhật CV đã nộp** → đơn chụp snapshot mới, lịch sử `RESUME_CHANGED`.
3. NTD đã xem → không có nút.

### KB-07 — Xóa CV gốc sau khi nộp

Đơn vẫn mở được CV đã nộp cho cả ứng viên và NTD (P-03). `canChangeResume = false` với CV đã xóa.

### KB-08 — NTD xử lý đơn

1. NTD vào tin → overview: "Mới (3)".
2. Mở đơn A → `employer_viewed_at` được set, `APPLIED → REVIEWING` (SYSTEM), ứng viên nhận email "NTD đã xem hồ sơ".
3. Đọc CV, thư giới thiệu, thêm ghi chú nội bộ.
4. Chuyển `INTERVIEW` → email "Mời phỏng vấn".
5. Màn chỉ hiện nút theo `allowedNextStatuses`.

### KB-09 — Từ chối có / không chia sẻ lý do

- Không chia sẻ: ứng viên thấy "Hồ sơ chưa phù hợp" + "Bạn có thể ứng tuyển lại từ 23/10/2026".
- Có chia sẻ: thấy thêm "Kỹ năng chưa phù hợp — Vị trí cần kinh nghiệm Spring Boot thực tế."
- Chọn `OTHER` mà không nhập lời nhắn → `400 APPLICATION_REJECTION_NOTE_REQUIRED`.

### KB-10 — Nộp lại sau khi bị từ chối

1. Ứng viên bị từ chối ngày 09/10, cấu hình 14 ngày.
2. Trước 23/10: trang tin hiện "Bạn có thể ứng tuyển lại từ 23/10/2026"; gọi thẳng API → `400 APPLICATION_REAPPLY_TOO_SOON`.
3. Từ 23/10, nếu tin vẫn nhận đơn: nộp → **đơn mới** `APPLIED`; đơn cũ giữ `REJECTED`.
4. NTD thấy danh sách đơn cũ của ứng viên (`previousApplications`) trong chi tiết đơn mới.
5. Ứng viên thấy cả 2 đơn trong "Việc đã ứng tuyển".

### KB-11 — Rút đơn và nộp lại

Ứng viên rút đơn đang `INTERVIEW` → `WITHDRAWN`, NTD nhận email. Ứng viên nộp lại ngay được (đơn mới).

### KB-12 — Chuyển trạng thái sai luật

`APPLIED → HIRED`, hoặc đổi trạng thái đơn `WITHDRAWN` → `400 APPLICATION_INVALID_STATUS_TRANSITION`.

### KB-13 — Hai tab NTD cùng đổi trạng thái

Tab 1 chuyển `INTERVIEW` (version 1 → 2). Tab 2 vẫn giữ version 1 và chuyển `REJECTED` → `409 APPLICATION_MODIFIED`.

### KB-14 — NTD đóng tin khi còn đơn

Tin `CLOSED`: ứng viên mới bị chặn (`POST_NOT_OPEN`); đơn cũ vẫn xử lý tới `HIRED`/`REJECTED`.

### KB-15 — Đủ số lượng tuyển

Tin `positions = 1`; ứng viên chấp nhận offer đầu tiên → response `positionsFilled = true`, tin tự chuyển `CLOSED`. Đơn cũ vẫn xử lý được.

### KB-16 — Truy cập trái phép

- NTD B mở đơn / CV / lịch sử của tin thuộc NTD A → `404 APPLICATION_NOT_FOUND`.
- Ứng viên X mở đơn của ứng viên Y → `404`.
- Tài khoản `EMPLOYER` gọi API nộp đơn → `403`.
- NTD sửa/xóa ghi chú không phải của mình → `404 APPLICATION_NOTE_NOT_FOUND`.

### KB-17 — Xóa tin đã có đơn

`DELETE /api/v1/employer/posts/{id}` → `400 EMPLOYER_POST_HAS_APPLICATIONS`; NTD dùng đóng tin.

### KB-18 — Công ty mất xác minh

Tin của công ty không còn nhận đơn mới; NTD vẫn xử lý các đơn đang có (BR-25).

---

## 13. Ca kiểm thử

| # | Loại | Ca | Kỳ vọng |
| --- | --- | --- | --- |
| T-01 | Unit | State machine: toàn bộ cặp (from, to, actor) | Đúng bảng 5.3, còn lại ném `APPLICATION_INVALID_STATUS_TRANSITION` |
| T-02 | Unit | Tính `reapplyAvailableAt` với N = 14 và N = 0 | `rejectedAt + 14 ngày`; N = 0 cho nộp ngay |
| T-03 | Service | Nộp đơn hợp lệ | Đơn `APPLIED`, 1 lịch sử, event được publish |
| T-04 | Service | Nộp 2 lần tuần tự | Lần 2 `409 APPLICATION_ALREADY_EXISTS` |
| T-05 | Integration (DB thật) | Nộp song song 2 thread | Đúng 1 đơn |
| T-06 | Service | Tin quá `expireDate`, tin `CLOSED`, công ty chưa `VERIFIED`, `activeDate` tương lai | `APPLICATION_POST_NOT_OPEN` |
| T-07 | Service | CV của người khác / CV đã xóa | `APPLICATION_RESUME_NOT_FOUND` |
| T-08 | Service | CV `html = null` | Có thể nộp và xem snapshot qua `templateHtml` |
| T-10 | Service | Nộp lại sau `WITHDRAWN` / `REJECTED` < 14 ngày / ≥ 14 ngày / `HIRED` | Được / `REAPPLY_TOO_SOON` / Được / `ALREADY_HIRED` |
| T-11 | Integration | Sửa hoặc xóa CV gốc rồi NTD mở CV đã nộp | Trả đúng HTML hoặc `templateHtml` cùng dữ liệu lúc nộp |
| T-12 | Service | NTD mở chi tiết lần đầu / lần 2 | Lần đầu set cờ + `REVIEWING` + 1 event; lần 2 không đổi |
| T-13 | Service | Đổi CV khi đã xem / chưa xem / cùng CV | `CHANGE_NOT_ALLOWED` / thành công / thành công, snapshot mới |
| T-14 | Service | Từ chối thiếu lý do / code sai / `OTHER` không note | 3 mã lỗi tương ứng |
| T-15 | Service | `rejection_shared = false` | API ứng viên không có `rejection`, lịch sử ẩn note |
| T-16 | Service | Version cũ khi đổi trạng thái / rút / đổi CV | `APPLICATION_MODIFIED` |
| T-17 | Controller | NTD khác, ứng viên khác, `EMPLOYER` nộp đơn | 404 / 404 / 403 |
| T-18 | Service | Xóa tin có đơn | `EMPLOYER_POST_HAS_APPLICATIONS` |
| T-19 | Service | `HIRED` đủ `positions` trong đợt hiện tại | `positionsFilled = true`, tin chuyển `CLOSED` |
| T-20 | Integration | Email listener ném lỗi | Đơn vẫn được lưu, request trả 200 |

---

## 14. Kịch bản demo bảo vệ (5–7 phút)

Chuẩn bị:
- NTD "Công ty ABC" đã xác minh, tin "Backend Java Intern" `ACTIVE`, `positions = 1`, bật nhận email ứng viên mới.
- 3 ứng viên A (khớp tốt), B (trung bình), C (không khớp), mỗi người có CV đã lưu.
- Chạy với `APP_APPLICATION_REAPPLY_COOLDOWN_DAYS=0` nếu muốn diễn bước nộp lại; giữ 14 nếu muốn diễn thông báo ngày.

| Bước | Vai | Thao tác | Điều cần chỉ ra |
| --- | --- | --- | --- |
| 1 | A | Mở tin → xem trước CV → nộp kèm thư giới thiệu; bấm lại | Nút đổi "Đã ứng tuyển"; không tạo đơn trùng; email xác nhận |
| 2 | A | Sửa CV (thêm dự án) → vào đơn → "CV có bản mới" → cập nhật | Snapshot + đổi CV khi NTD chưa xem |
| 3 | B, C | Nộp đơn | |
| 4 | NTD | Mở tin → tab "Mới (3)" → mở đơn A | CV đúng bản đã cập nhật; A chuyển "NTD đã xem" |
| 5 | NTD | Ghi chú nội bộ → `INTERVIEW` | Chỉ hiện nút hợp lệ; A nhận email |
| 6 | A | Mở "Việc đã ứng tuyển" | Nhãn "Mời phỏng vấn" + timeline; không thấy ghi chú |
| 7 | NTD | Từ chối C, bật chia sẻ lý do | C thấy lý do + ngày được nộp lại |
| 8 | B | Rút đơn | NTD nhận email, tab "Đã rút (1)" |
| 9 | A | Chấp nhận offer, số `HIRED` đủ `positions` | `positionsFilled = true`, tin tự đóng |
| 10 | NTD | Mở lịch sử đơn A | Activity Log: ai, khi nào, từ → tới |
| 11 | NTD | Thử xóa tin | Bị chặn, chỉ cho đóng |

---

## 15. Kế hoạch triển khai

| Bước | Nội dung | Kết quả kiểm tra |
| --- | --- | --- |
| 1 | P-01 … P-05 | API tin công khai chạy; xóa tin có đơn bị chặn; T-11 qua |
| 2 | Migration `0027` + lookup seed + entity + repository | App khởi động, Liquibase chạy sạch |
| 3 | Luật chuyển trạng thái trong `ApplicationStatus` + `ApplicationProperties` | T-01, T-02 |
| 4 | API ứng viên: eligibility, nộp, search, detail, xem CV, đổi CV, rút | T-03 … T-11, T-13, T-16 |
| 5 | API NTD: search, overview, detail (viewed + auto `REVIEWING`), xem CV, đổi trạng thái, lịch sử, ghi chú; count trên `EmployerPostResponse` | T-12, T-14, T-15, T-17 … T-19 |
| 6 | Event + `ApplicationEmailListener` + 4 email template | T-20, kiểm tra email thật với `MAIL_ENABLED=true` |
| 8 | Postman collection (thư mục `postman/`), i18n vi/en, cập nhật `docs/` | Chạy lại kịch bản demo mục 14 |

---

## 16. Mở rộng sau (không thuộc đợt 1)

| Tính năng | Thay đổi dự kiến |
| --- | --- |
| CV tải lên (`UPLOADED`) | Thêm `resume_file_id` (FK `common_files`), bỏ NOT NULL `resume_snapshot`, CHECK theo `resume_source`; `FileType.RESUME_DOCUMENT` riêng tư (chỉ chủ file và NTD có đơn dùng file); chỉ nhận PDF ≤ 5MB; không cho xóa file đang gắn đơn chưa kết thúc. Đồng thời sửa `ensureDownloadAllowed` vì hiện mọi user đã đăng nhập đều tải được file loại tài liệu |
| AI Screening (Luồng 6) | Listener `ApplicationEvent(SUBMITTED)`; bảng `application_screenings` (điểm thành phần, điểm mạnh/thiếu); thêm `ai_screening_status`, `ai_match_score` vào `applications` để sort; **không** tự từ chối theo điểm |
| Interview / Offer (Luồng 8) | Tạo interview → `INTERVIEW` (SYSTEM); feedback PASS → `OFFER`; ứng viên chấp nhận → `HIRED`, từ chối → `REJECTED` (`CANDIDATE_DECLINED_OFFER`) — dùng chung luật trong `ApplicationStatus` |
| Thông báo trong web | Bảng `notifications (user_id, type, title, payload, read_at)` + listener các event ở mục 11 |
| Lưu / chặn ứng viên | Học theo Mono: `employer_saved_candidates`, `employer_blocked_candidates`; ứng viên bị chặn không thấy tin của NTD đó |
| Thao tác hàng loạt | Từ chối hàng loạt đơn chưa xử lý khi đóng tin |
| Giới hạn số lần nộp lại | Ví dụ tối đa 3 đơn / tin / ứng viên |

---

## 17. Rủi ro & lưu ý

| Rủi ro | Cách xử lý |
| --- | --- |
| `@SoftDelete` làm snapshot không load được khi CV gốc bị xóa | P-03: snapshot nằm trong cột JSON của đơn, không đọc bảng CV; test T-11 |
| Ảnh đại diện trong CV không hiển thị với NTD | BR-31: FE nhúng ảnh vào HTML khi lưu version |
| Tin quá hạn vẫn `ACTIVE` | BR-03: kiểm tra `expireDate` mỗi lần nộp/hiển thị |
| Email chậm hoặc lỗi làm hỏng nộp đơn | Gửi sau commit, bất đồng bộ, chỉ log lỗi |
| Double-click tạo đơn trùng | Partial unique index + `saveAndFlush` |
| Hai người cùng sửa đơn | `@Version` + `APPLICATION_MODIFIED` |
| NTD dùng đơn để thu thập dữ liệu ứng viên | Chỉ thấy đơn của tin mình |
| Cover letter chứa HTML/script | Lưu text thuần, FE hiển thị dạng text |

---

---

## 18. Ghi chú triển khai đợt 1

### 18.1. Khác thiết kế ban đầu

| Thiết kế | Thực tế | Lý do |
| --- | --- | --- |
| Class `ApplicationStateMachine` riêng | Luật chuyển nằm trong enum `ApplicationStatus` | Ít file, một chỗ duy nhất |
| 3 event riêng | Một record `ApplicationEvent(applicationId, action)` | Listener switch theo `action` |
| DTO summary/detail riêng cho từng vai trò | Một `ApplicationResponse` (`@JsonInclude(NON_NULL)`, `toBuilder`) | Tránh nhân bản mapping |
| 3 filter request | Một `ApplicationFilterRequest extends BaseFilter<Application>`; service ghi đè `candidateId`/`employerId` theo người đăng nhập rồi gọi `toSpecification()`, `toPageable()` | Theo mẫu filter của Mono; client không vượt được phạm vi |
| `keyword` khác nhau theo vai trò | Một `keyword` chung: họ tên, email, SĐT trên đơn, tiêu đề tin, tên công ty | Filter không phụ thuộc vai trò |
| Tham số `sort`, filter `viewed`, field `unviewed`, `previousApplicationCount` | Bỏ | "Chưa xem" = `APPLIED`; đơn cũ xem trong chi tiết |
| Response trả tên lý do từ chối | Chỉ trả mã | FE dùng API lookup có sẵn; tên chỉ dịch trong email |
| Overview `POST` | `GET ?postId=` | Không cần body |
| `POST_HAS_APPLICATIONS` | `EMPLOYER_POST_HAS_APPLICATIONS` | Theo tiền tố mã lỗi module post |
| `app.frontend-url` | `app.application.candidate-url`, `employer-url` | Hai giao diện có đường dẫn khác nhau |
| Count trên `EmployerPostResponse` | Chưa làm | Dùng `overview?postId=` |
| Đơn gắn `resume_version_id` (CV lưu nhiều version bất biến) | Đơn lưu `resume_snapshot` JSONB; CV chỉ giữ bản hiện tại, không số version (`0028`, `0029`) | Mỗi lần lưu CV tạo một version và chép lại toàn bộ bảng con, trong khi chỉ bản đã nộp cần giữ. Số snapshot giờ bằng số đơn. API bỏ `resumeVersionId`, `hasNewerResumeVersion`; request bỏ `versionNo`/`baseVersionNo` |

### 18.2. Thay đổi ngoài module application

| File | Thay đổi |
| --- | --- |
| `post/entity/EmployerPost` | `isOpenForApplications(now)` — một chỗ cho BR-02 |
| `post/service/EmployerPostServiceImpl` | `searchPublicPosts`, `getPublicPost`; chặn xóa tin có đơn |
| `post/controller/PublicPostController` | `POST /api/v1/posts/search`, `GET /api/v1/posts/{id}` (công khai) |
| `common/config/SecurityConfig` | `permitAll` cho 2 API trên |
| `resume/service/ResumeService` | `snapshot(resume)` → JSON, `renderSnapshot(json)` → `ResumeContentResponse` (từ `0028`; trước đó là `versionSnapshot(versionId)`) — không kiểm tra chủ sở hữu, nơi gọi tự kiểm tra |
| `notification/email/enums/EmailTemplateCode` | 4 template mới dùng chung `layout(...)` |
| `common/exception/GlobalExceptionHandler` | `ObjectOptimisticLockingFailureException` → `409 APPLICATION_MODIFIED` |
| `SmartJobApplication` | `@EnableAsync` |
| `common/dto/BaseFilter`, `common/specification/*` | Hạ tầng filter chung theo Mono: `BaseFilter<T>` (`page`, `size`, `toPageable()`, `sort()`, `toSpecification()`), `Condition`/`Where`/`Operator`, `SpecificationUtil` (bỏ qua giá trị rỗng, hỗ trợ đường dẫn `post.company.id`, `likeIgnoreCase` OR nhiều trường) |
| `post/dto/request/EmployerPostFilterRequest`, `PublicPostFilterRequest` | Chuyển `Specification` từ `EmployerPostServiceImpl` vào filter; bỏ `toSpecification`, `toPublicSpecification`, `resolvePage`, `resolveSize` khỏi service |

### 18.3. Đã kiểm tra

- Unit test `ApplicationServiceTest`: luật chuyển trạng thái, chặn nộp lại trong 14 ngày, đổi lỗi trùng đơn đồng thời thành 409, NTD không nhảy cóc trạng thái.
- Chạy thật trên PostgreSQL local (DB tạm, Liquibase chạy sạch): KB-01 … KB-17, gồm 2 request nộp đơn song song (1 thành công, 1 nhận 409), nộp lại sau 14 ngày, rút đơn rồi nộp lại, xóa CV gốc rồi xem CV đã nộp, phân quyền NTD/ứng viên, tiêu đề email tiếng Việt.

## Phụ lục A — Tham khảo & bài học

### A.1. Flexin Mono

| Điểm | Mono | Smart Job |
| --- | --- | --- |
| Snapshot CV | Copy cả resume khi nộp, xóa snapshot khi rút | Copy nội dung CV thành JSON trong đơn (từ `0028`); giữ snapshot khi rút |
| Đổi CV đã nộp | Khi `APPLY`; cờ `canUpdateResume` | Khi `APPLIED` **và** NTD chưa xem |
| Trạng thái | `String` tự do, không kiểm tra luật | Enum `ApplicationStatus` chứa luật chuyển |
| Lịch sử | Không có | `application_status_histories` |
| Rút đơn | Xóa cứng | Trạng thái `WITHDRAWN` |
| Chống trùng | Kiểm tra bằng query trước insert | Partial unique index ở DB |
| "Đã xem" | Bảng `t_resume_views` + subquery | Cột `employer_viewed_at` |
| Từ chối | `rejectionReason` text | Lookup lý do + lời nhắn + cờ chia sẻ |
| Email NTD | Bỏ qua `receiveNotifyNewApplication` | Tôn trọng cờ này |
| Tab đếm số lượng | Overview theo category | `overview` theo status |
| Gửi thông báo | Trong transaction | Sau commit (giống tinh thần SQS AfterCommit của Mono) |

### A.2. TopCV / ITviec

- TopCV: nộp bằng CV online hoặc CV tải lên (.doc/.docx/.pdf dưới 5MB), có thư giới thiệu, theo dõi hành trình ứng tuyển — https://www.topcv.vn/cach-tao-cv-online-tren-topcv, https://apps.apple.com/app/id1455928592
- ITviec: có trạng thái "Gửi hồ sơ không thành công" và cho ứng tuyển lại từ một ngày cụ thể ghi trong email — https://itviec.com/blog/cau-hoi-thuong-gap/
- Nhãn "NTD đã xem hồ sơ" lấy theo trải nghiệm phổ biến trên các trang tuyển dụng Việt Nam; không có tài liệu chính thức của TopCV mô tả.

## Phụ lục B — Nhật ký quyết định

| Ngày | Quyết định |
| --- | --- |
| 09/10/2026 | Định danh dùng `resume`, không dùng `cv`; nguồn CV `BUILDER` / `UPLOADED` |
| 09/10/2026 | Đợt 1 chỉ CV tạo bằng builder; CV tải lên làm sau |
| 09/10/2026 | Tự động `APPLIED → REVIEWING` khi chủ tin mở đơn lần đầu |
| 09/10/2026 | NTD chọn có chia sẻ lý do từ chối với ứng viên hay không (mặc định không) |
| 09/10/2026 | Nộp lại: sau `WITHDRAWN` được ngay; sau `REJECTED` chờ **14 ngày** (cấu hình được); sau `HIRED` không |
| 09/10/2026 | Thông báo đợt 1 chỉ qua email; thông báo trong web làm sau |
| 12/10/2026 | Bỏ toàn bộ API admin cho đơn ứng tuyển và quyền `application_view` — phần admin không thuộc phạm vi của người phụ trách module này |
| 14/10/2026 | Bổ sung lại API admin read-only cho đơn ứng tuyển với quyền `application_admin_read`: search, detail, CV snapshot, histories, notes; search hỗ trợ `candidateId`, `employerId`, `companyId`, `postId`. Admin chỉ quan sát toàn hệ thống, không đổi trạng thái thay NTD |
| 12/10/2026 | API không trả `statusLabel`, chỉ trả enum `status`; FE tự map sang chữ. Nhãn i18n chỉ còn dùng trong email |
| 12/10/2026 | Bỏ lịch sử version của CV: lưu CV là ghi đè; đơn ứng tuyển tự giữ bản sao JSON của CV đã nộp. Bỏ 3 API xem/khôi phục version |
| 12/10/2026 | Bỏ luôn số `versionNo`: FE không phải gửi `baseVersionNo`/`versionNo`; bỏ `hasNewerResumeVersion`, `APPLICATION_RESUME_VERSION_CHANGED`, `APPLICATION_RESUME_UNCHANGED`. Lưu CV cùng lúc thì lần sau thắng; nộp đơn chụp nội dung tại lúc bấm nộp |
| 12/10/2026 | Bỏ trạng thái `SHORTLISTED`: bước bắt buộc nhưng không kéo theo hành động nào, trùng ý nghĩa với `REVIEWING`. NTD mời phỏng vấn thẳng từ `APPLIED`/`REVIEWING`. Nhu cầu đánh dấu ứng viên tiềm năng để sau (lưu/tag ứng viên). Luồng 8: tạo lịch phỏng vấn yêu cầu đơn `REVIEWING` thay cho `SHORTLISTED` |
| 01/11/2026 | **Module Offer tối thiểu** (đặc tả 9.4 – 9.5): bảng `application_offers` (vị trí, lương, ngày bắt đầu, ghi chú, hạn phản hồi), NTD `PUT /employer/applications/{id}/offer`, ứng viên `POST /applications/{id}/offer/accept` → `HIRED`, `/decline` → `REJECTED` + `CANDIDATE_DECLINED_OFFER`. Bỏ `OFFER → HIRED` khỏi chuyển tay của NTD. Sang `OFFER` cần buổi `COMPLETED` gần nhất đạt `PASS` (trước đây hủy lịch xong vẫn offer được); `allowedNextStatuses` bỏ `OFFER` khi chưa đủ điều kiện. Chi tiết: `docs/application-api.md` mục 2.2, 5.8, 6.8 |
