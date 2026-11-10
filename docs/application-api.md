# API Ứng tuyển (`application`) — Tổng hợp để rà soát

Tài liệu này mô tả **những gì đã được code** ở đợt 1 của chức năng ứng tuyển. Thiết kế và lý do các quyết định nằm ở `docs/application-design.md`. Tất cả đường dẫn có tiền tố `/api/v1`.

Mục 10 là danh sách các điểm bạn cần xác nhận.

---

## 1. Tóm tắt nghiệp vụ đã chốt

| Chủ đề | Đã làm |
| --- | --- |
| Nguồn CV | Chỉ CV tạo bằng builder (`BUILDER`). Chưa làm CV tải lên dạng PDF |
| CV snapshot | Lúc nộp, đơn chụp lại toàn bộ nội dung CV vào `resume_snapshot` (JSONB). Ứng viên sửa hoặc xóa CV gốc thì đơn vẫn giữ nguyên bản đã nộp |
| Số đơn trên một tin | Mỗi ứng viên chỉ có **1 đơn đang xử lý** trên một tin. Chặn ở DB, gửi 2 request cùng lúc chỉ tạo 1 đơn |
| Nộp lại | Rút đơn thì nộp lại được ngay. Bị từ chối thì phải chờ **14 ngày** (cấu hình được). Đã trúng tuyển thì không nộp lại |
| NTD mở đơn lần đầu | Hệ thống đánh dấu "đã xem" và tự chuyển `APPLIED → REVIEWING`, rồi gửi email cho ứng viên |
| Lý do từ chối | NTD bắt buộc chọn lý do. Mặc định **không** chia sẻ với ứng viên; NTD tick thì ứng viên mới thấy |
| Đổi CV đã nộp | Chỉ khi đơn còn `APPLIED` và NTD chưa xem |
| Rút đơn | Rút được ở mọi trạng thái chưa kết thúc |
| Thông báo | Chỉ email, gửi sau khi lưu xong và chạy nền. Gửi lỗi không làm hỏng đơn |
| Lịch sử | Mọi thay đổi đều ghi vào `application_status_histories` |
| Ghi chú nội bộ | Chỉ NTD dùng. Ứng viên không bao giờ thấy |

---

## 2. Trạng thái đơn

### 2.1. Danh sách

| Trạng thái | Ý nghĩa | Chữ trong email (vi) | (en) | Kết thúc |
| --- | --- | --- | --- | --- |
| `APPLIED` | Vừa nộp, NTD chưa xem | Đã nộp hồ sơ | Applied | |
| `REVIEWING` | NTD đã mở đơn | NTD đã xem hồ sơ | Viewed by employer | |
| `INTERVIEW` | Vòng phỏng vấn | Mời phỏng vấn | Interview | |
| `OFFER` | Đã gửi đề nghị làm việc | Nhận đề nghị làm việc | Offer received | |
| `HIRED` | Trúng tuyển | Trúng tuyển | Hired | ✓ |
| `REJECTED` | NTD từ chối | Hồ sơ chưa phù hợp | Not selected | ✓ |
| `WITHDRAWN` | Ứng viên rút | Đã rút hồ sơ | Withdrawn | ✓ |

API chỉ trả enum `status`, không trả nhãn hiển thị; FE tự map enum sang chữ. Cột "Chữ trong email" chỉ dùng khi gửi email (dịch theo ngôn ngữ người nhận).

### 2.2. Luật chuyển trạng thái

Luật nằm trong enum `ApplicationStatus` (`employerTargets()`, `isTerminal()`).

| Từ | NTD được chuyển tới | Ứng viên |
| --- | --- | --- |
| `APPLIED` | `REVIEWING`, `REJECTED` | Rút (`WITHDRAWN`) |
| `REVIEWING` | `REJECTED` | Rút |
| `INTERVIEW` | `OFFER` (khi đủ điều kiện, xem dưới), `REJECTED` | Rút |
| `OFFER` | `REJECTED` | Chấp nhận offer (`HIRED`), từ chối offer (`REJECTED`), rút |
| `HIRED`, `REJECTED`, `WITHDRAWN` | — | — |

- Hệ thống tự chuyển `APPLIED → REVIEWING` (tác nhân `SYSTEM`) khi chủ tin mở chi tiết đơn lần đầu.
- Khi NTD đổi trạng thái một đơn chưa từng mở, đơn cũng được đánh dấu "đã xem".
- Đơn chỉ vào `INTERVIEW` khi NTD tạo lịch phỏng vấn (`POST /employer/applications/{id}/interviews`, xem `docs/interview-api.md`); dropdown không còn `INTERVIEW` (IR-101).
- Sang `OFFER` (chuyển tay, gửi offer, hay đánh giá `nextStep = OFFER`) cần: không còn buổi phỏng vấn đang mở (409 `APPLICATION_HAS_OPEN_INTERVIEW`, IR-100) **và** buổi `COMPLETED` gần nhất có đánh giá `PASS` (400 `APPLICATION_OFFER_REQUIRES_PASSED_INTERVIEW`). Hủy lịch / ứng viên từ chối lịch / vắng mặt không tính là đã phỏng vấn. `allowedNextStatuses` đã bỏ `OFFER` khi chưa đủ điều kiện, FE không cần tự suy luận.
- Đơn chuyển `REJECTED` / `WITHDRAWN` / `HIRED` thì buổi phỏng vấn đang mở tự hủy (`cancelledBy = SYSTEM`).
- NTD **không** tự chuyển `OFFER → HIRED`: đơn chỉ `HIRED` khi ứng viên chấp nhận offer (đặc tả 9.4). Ứng viên từ chối → `REJECTED` với lý do `CANDIDATE_DECLINED_OFFER` (mục 5.8, 6.8).
- Không có trạng thái "Hồ sơ phù hợp" (`SHORTLISTED`): NTD mời phỏng vấn thẳng từ `APPLIED`/`REVIEWING`.

---

## 3. Quy ước chung của API

- Đăng nhập bằng JWT (`Authorization: Bearer <token>`), trừ 2 API tin công khai ở mục 4.
- Thao tác thành công đều trả HTTP `200`, body dạng `ApiResponse`:

```json
{ "data": { }, "message": "Nộp hồ sơ thành công", "statusCode": 200, "success": true }
```

- Thao tác lỗi:

```json
{ "message": "Bạn có thể ứng tuyển lại từ ngày 23/10/2026", "statusCode": 400, "success": false }
```

- API danh sách ứng tuyển dùng `POST .../search` và trả `PageResponse`: `items`, `page`, `size`, `totalItems`, `totalPages`, `first`, `last`. Mặc định `page = 0`, `size = 20`, tối đa `100`. Sắp xếp cố định: mới nộp trước.
- Các API sửa đơn (đổi CV, rút đơn, đổi trạng thái) **bắt buộc gửi `version`**, lấy từ response gần nhất. Nếu đơn đã bị người khác sửa trước đó, API trả `409 APPLICATION_MODIFIED` và FE cần tải lại đơn.
- Đơn, CV hoặc ghi chú không thuộc quyền của người gọi đều trả `404`, không phải `403`, để không lộ dữ liệu tồn tại.
- Mọi thời gian trả theo ISO-8601 UTC. Riêng ngày trong message lỗi và email dùng định dạng `dd/MM/yyyy` theo giờ Việt Nam.

---

## 4. Tin tuyển dụng công khai (tiền đề)

Không cần đăng nhập. Code nằm ở `PublicPostController` và `EmployerPostServiceImpl`.

| Method | Endpoint | Tác dụng |
| --- | --- | --- |
| `POST` | `/posts/search` | Tìm các tin **đang nhận đơn** |
| `GET` | `/posts/{id}` | Xem chi tiết tin. Tin `DRAFT` trả 404; tin `CLOSED`/`EXPIRED` vẫn xem được |
| `GET` | `/posts/{id}/similar?limit=6` | Gợi ý việc tương tự cho trang chi tiết tin; mặc định 6, tối đa 12 |

Tin **đang nhận đơn** (`EmployerPost.isOpenForApplications`) phải thỏa đủ: `status = ACTIVE`; `activeDate` trống hoặc đã tới; `expireDate` trống hoặc chưa qua; công ty `VERIFIED`. Hệ thống không dựa vào scheduler: tin quá hạn mà vẫn `ACTIVE` vẫn bị coi là đã đóng.

### `POST /posts/search`

Request (mọi trường đều tùy chọn):

```json
{
  "keyword": "java",
  "jobPositionCode": "BACKEND_DEVELOPER",
  "experienceLevelCode": "FRESHER",
  "workType": "FULL_TIME",
  "jobType": "ONSITE",
  "page": 0,
  "size": 20
}
```

- `keyword` tìm trong tiêu đề tin và tên công ty.
- Sắp xếp: `activeDate` mới nhất trước.

Response: `data` là `Page<EmployerPostResponse>`, cùng định dạng với `/employer/posts/search` đang có:

```json
{
  "data": {
    "content": [
      {
        "id": 1,
        "employerId": 4,
        "company": { "id": 1, "name": "Cong ty ABC", "tradeName": null, "logoUrl": null, "verificationStatus": "VERIFIED" },
        "title": "Backend Java Intern",
        "description": "Spring Boot",
        "salary": { "salaryMode": "NEGOTIABLE", "currency": "VND", "salaryTarget": "PERSON" },
        "positions": 1,
        "status": "ACTIVE",
        "activeDate": "2026-10-09T10:09:00Z",
        "expireDate": "2026-11-08T10:09:00Z"
      }
    ],
    "totalElements": 1,
    "totalPages": 1,
    "number": 0,
    "size": 20
  },
  "message": "Lấy danh sách việc làm thành công",
  "statusCode": 200,
  "success": true
}
```

### `GET /posts/{id}`

Response: `data` là một `EmployerPostResponse`, cùng cấu trúc như trên.

`data.company` là thông tin tóm tắt (`id`, `name`, `tradeName`, `logoUrl`, `verificationStatus`). FE dùng `company.id` gọi `GET /companies/{id}` và `GET /companies/{id}/posts` để hiển thị [trang công ty](company-page-api.md).

> Lưu ý: dùng lại `EmployerPostResponse` nên response công khai có cả `employerId`, `receiveNotifyNewApplication`, `showContactInformation`. Xem mục 10.

### `GET /posts/{id}/similar`

API công khai cho khối **Việc làm tương tự** ở cuối trang chi tiết. FE truyền `id` của tin đang xem, có thể thêm `limit` (1–12; mặc định 6). `data` là mảng `EmployerPostResponse`, cùng cấu trúc thẻ việc từ `/posts/search`; không có phân trang. Ví dụ: `GET /api/v1/posts/42/similar?limit=6`.

Tin đang xem phải truy cập công khai được như `GET /posts/{id}`, nếu không API trả 404 `EMPLOYER_POST_NOT_FOUND`. Kết quả loại chính tin đó, chỉ chứa tin đang nhận đơn của công ty đã xác minh và không bị Admin ẩn. Thứ tự ưu tiên vị trí công việc, kỹ năng chung, cấp kinh nghiệm, tỉnh/thành và hình thức làm việc. Khi điểm tương đồng bằng nhau, ưu tiên gói hiển thị và tin mới hơn. Danh sách rỗng khi không còn tin nào khác. FE có thể ẩn khối khi `data` rỗng.

---

## 5. API ứng viên

Yêu cầu role `JOB_SEEKER`. Code nằm ở `ApplicationController` và `ApplicationServiceImpl`.

| Method | Endpoint | Tác dụng |
| --- | --- | --- |
| `GET` | `/posts/{postId}/apply-eligibility` | Kiểm tra có được nộp không, kèm dữ liệu điền sẵn |
| `POST` | `/posts/{postId}/applications` | Nộp đơn |
| `POST` | `/applications/search` | Danh sách việc đã ứng tuyển |
| `GET` | `/applications/{id}` | Chi tiết đơn và lịch sử |
| `GET` | `/applications/{id}/resume` | Xem CV đã nộp (snapshot) |
| `PATCH` | `/applications/{id}/resume` | Đổi CV đã nộp |
| `POST` | `/applications/{id}/withdraw` | Rút đơn |

### 5.1. `GET /posts/{postId}/apply-eligibility`

FE gọi API này khi mở Job Detail để quyết định hiển thị nút Ứng tuyển và điền sẵn modal.

Response — được phép nộp:

```json
{
  "data": {
    "canApply": true,
    "reason": null,
    "existingApplicationId": null,
    "reapplyAvailableAt": null,
    "resumes": [
      { "id": 1, "title": "CV Backend", "primary": true, "templateCode": "basic",
        "lastSavedAt": "2026-10-09T10:10:30Z" }
    ],
    "fullName": "Nguyễn Văn A",
    "email": "a@mail.local",
    "phone": "0912345678"
  },
  "message": "Kiểm tra điều kiện ứng tuyển thành công",
  "statusCode": 200,
  "success": true
}
```

Response — đang trong thời gian chờ nộp lại:

```json
{
  "data": {
    "canApply": false,
    "reason": "REAPPLY_COOLDOWN",
    "existingApplicationId": 3,
    "reapplyAvailableAt": "2026-10-23T10:11:27Z",
    "resumes": [
      { "id": 2, "title": "CV B", "primary": true, "templateCode": "basic",
        "lastSavedAt": "2026-10-09T10:10:31Z" }
    ],
    "fullName": "Trần Văn B",
    "email": "b@mail.local",
    "phone": "0912345678"
  }
}
```

| `reason` | Khi nào | Gợi ý cho FE |
| --- | --- | --- |
| `POST_NOT_OPEN` | Tin không còn nhận đơn | Ẩn nút, hiện "Tin đã ngừng nhận hồ sơ" |
| `POSITIONS_FILLED` | Đợt hiện tại đã tuyển đủ `positions` | Ẩn nút, hiện "Tin đã tuyển đủ người" |
| `ALREADY_APPLIED` | Đang có đơn chưa kết thúc | "Đã ứng tuyển" + link tới `existingApplicationId` |
| `ALREADY_HIRED` | Đơn gần nhất đã `HIRED` | "Bạn đã trúng tuyển vị trí này" |
| `REAPPLY_COOLDOWN` | Bị từ chối, chưa đủ 14 ngày | "Bạn có thể ứng tuyển lại từ `reapplyAvailableAt`" |
| `NO_READY_RESUME` | Tài khoản chưa có CV nào (giữ mã cũ để tương thích FE) | Nút "Tạo CV" |
| `null` | `canApply = true` | Hiện nút Ứng tuyển |

- `resumes` gồm **mọi CV chưa xóa của ứng viên**, kể cả CV mới tạo/import có `html = null`.
- `fullName`, `email`, `phone` lấy từ nội dung hiện tại của CV chính. Nếu thiếu thì lấy từ tài khoản (riêng `phone` có thể `null`).
- CV chưa lưu HTML vẫn được chọn để ứng tuyển. Với CV builder, đơn chụp profile/các mục và ID revision template; khi xem đơn, backend trả `templateHtml` nếu chưa có HTML riêng. Với CV upload, đơn giữ `resumeSource` và `sourceFileId` của tệp PDF/DOCX gốc đã nộp; response không trả HTML CV. Cần thông báo rõ cho ứng viên trước khi nộp rằng nhà tuyển dụng của tin này sẽ xem được tệp gốc.

### 5.2. `POST /posts/{postId}/applications`

Request:

```json
{
  "resumeSource": "BUILDER",
  "resumeId": 1,
  "fullName": "Nguyễn Văn A",
  "email": "a@mail.local",
  "phone": "0912345678",
  "coverLetter": "Em xin ứng tuyển vị trí Backend Java Intern..."
}
```

| Trường | Ràng buộc |
| --- | --- |
| `resumeSource` | Tùy chọn, mặc định `BUILDER` |
| `resumeId` | Bắt buộc. CV của chính người gọi, chưa bị xóa |
| `fullName` | Bắt buộc, tối đa 100 ký tự |
| `email` | Bắt buộc, đúng định dạng, tối đa 100 ký tự |
| `phone` | Bắt buộc, khớp `^(0\|\+84)[0-9]{9,10}$` |
| `coverLetter` | Tùy chọn, tối đa 3000 ký tự, text thuần. FE phải hiển thị dạng text, không render HTML |

Response: `ApplicationResponse` dạng chi tiết (xem 5.4).

Lỗi:

| HTTP | Mã | Khi nào |
| --- | --- | --- |
| 404 | `EMPLOYER_POST_NOT_FOUND` | Tin không tồn tại hoặc đang `DRAFT` |
| 400 | `APPLICATION_POST_NOT_OPEN` | Tin không còn nhận đơn |
| 400 | `APPLICATION_POSITIONS_FILLED` | Đợt hiện tại đã tuyển đủ người |
| 409 | `APPLICATION_ALREADY_EXISTS` | Đang có đơn chưa kết thúc, hoặc request trùng gửi cùng lúc |
| 400 | `APPLICATION_ALREADY_HIRED` | Đã trúng tuyển tin này |
| 400 | `APPLICATION_REAPPLY_TOO_SOON` | "Bạn có thể ứng tuyển lại từ ngày 23/10/2026" |
| 404 | `APPLICATION_RESUME_NOT_FOUND` | CV không thuộc người gọi hoặc đã bị xóa |
| 400 | `APPLICATION_VALID_*` | Lỗi validate từng trường |
| 403 | `COMMON_FORBIDDEN` | Tài khoản không phải `JOB_SEEKER` |

Tác dụng phụ:
- Ghi lịch sử `SUBMITTED`.
- Sau khi lưu xong, gửi email cho ứng viên. Gửi thêm email cho NTD nếu tin bật `receiveNotifyNewApplication`.

### 5.3. `POST /applications/search`

Request (mọi trường đều tùy chọn):

```json
{
  "statuses": ["APPLIED", "REVIEWING"],
  "keyword": "backend",
  "appliedFrom": "2026-10-01T00:00:00Z",
  "appliedTo": "2026-10-31T23:59:59Z",
  "page": 0,
  "size": 20
}
```

- `keyword` tìm (không phân biệt hoa thường) trong họ tên, email, số điện thoại trên đơn, tiêu đề tin và tên công ty.
- Kết quả luôn giới hạn trong đơn của người gọi: service ghi đè `candidateId` bằng id người đăng nhập, client gửi `candidateId` khác cũng bị bỏ qua.

Response: mỗi phần tử là `ApplicationResponse` dạng rút gọn:

```json
{
  "data": {
    "items": [
      {
        "id": 5,
        "status": "REVIEWING",
        "appliedAt": "2026-10-09T10:12:40Z",
        "statusChangedAt": "2026-10-09T10:12:41Z",
        "viewed": true,
        "version": 1,
        "postId": 1,
        "postTitle": "Backend Java Intern",
        "postStatus": "ACTIVE",
        "company": { "id": 1, "name": "Cong ty ABC", "tradeName": null, "logoUrl": null, "verificationStatus": "VERIFIED" },
        "candidateId": 3,
        "fullName": "TranB",
        "email": "b@mail.local",
        "phone": "0912345678",
        "resumeId": 2,
        "aiAssessment": {
          "status": "COMPLETED", "score": 82,
          "note": "Kinh nghiệm Java phù hợp; CV chưa thể hiện AWS.",
          "scoredAt": "2026-11-05T08:00:00Z"
        }
      }
    ],
    "page": 0, "size": 20, "totalItems": 3, "totalPages": 1, "first": true, "last": true
  },
  "message": "Lấy danh sách đơn ứng tuyển thành công",
  "statusCode": 200,
  "success": true
}
```

### 5.4. `GET /applications/{id}`

Response — `ApplicationResponse` dạng chi tiết. Field `null` không được trả.

```json
{
  "data": {
    "id": 3,
    "status": "REJECTED",
    "appliedAt": "2026-10-09T10:10:48Z",
    "statusChangedAt": "2026-10-09T10:11:27Z",
    "viewed": true,
    "version": 1,
    "postId": 1,
    "postTitle": "Backend Java Intern",
    "postStatus": "ACTIVE",
    "company": { "id": 1, "name": "Cong ty ABC", "tradeName": null, "logoUrl": null, "verificationStatus": "VERIFIED" },
    "candidateId": 3,
    "fullName": "TranB",
    "email": "b@mail.local",
    "phone": "0912345678",
    "resumeId": 2,
    "coverLetter": "Xin ứng tuyển vị trí này",
    "rejectionReasonCode": "SKILLS_NOT_MATCH",
    "rejectionNote": "Cần kinh nghiệm Spring Boot",
    "reapplyAvailableAt": "2026-10-23T10:11:27Z",
    "canChangeResume": false,
    "canWithdraw": false,
    "aiAssessment": {
      "status": "COMPLETED", "score": 82,
      "note": "Kinh nghiệm Java phù hợp; CV chưa thể hiện AWS.",
      "scoredAt": "2026-11-05T08:00:00Z",
      "reviews": [
        { "key": "skills:0", "section": "SKILL", "title": "Java", "score": 90,
          "strengths": "Có kỹ năng Java phù hợp.", "gaps": "Chưa thể hiện mức độ thành thạo.",
          "suggestion": "Bổ sung phiên bản Java và dự án đã áp dụng." }
      ]
    },
    "histories": [
      { "id": 2, "action": "SUBMITTED", "toStatus": "APPLIED", "actorType": "CANDIDATE",
        "createdAt": "2026-10-09T10:10:48Z" },
      { "id": 5, "action": "STATUS_CHANGED", "fromStatus": "APPLIED", "toStatus": "REJECTED",
        "actorType": "EMPLOYER", "reasonCode": "SKILLS_NOT_MATCH", "note": "Cần kinh nghiệm Spring Boot",
        "createdAt": "2026-10-09T10:11:27Z" }
    ]
  }
}
```

| Field | Ý nghĩa |
| --- | --- |
| `viewed` | NTD đã mở đơn hay chưa. Không trả thời điểm xem |
| `rejectionReasonCode`, `rejectionNote` | Chỉ trả khi NTD chọn chia sẻ. Không chia sẻ thì cả hai vắng mặt, kể cả trong `histories` |
| `reapplyAvailableAt` | Chỉ có khi đơn `REJECTED` |
| `canChangeResume` | `true` khi đơn `APPLIED` và NTD chưa xem |
| `canWithdraw` | `true` khi đơn chưa kết thúc |
| `offer` | Đề nghị làm việc (`ApplicationOfferResponse`, mục 5.8), có khi NTD đã gửi |
| `canRespondOffer` | `true` khi đơn `OFFER`, offer `SENT` và chưa hết hạn: hiện nút Chấp nhận / Từ chối |
| `aiAssessment` | Kết quả AI của CV đã nộp. Danh sách chỉ có trạng thái, điểm, nhận xét tổng quan và thời điểm chấm; chi tiết có thêm `reviews` từng mục. Đơn cũ chưa chấm không có trường này |
| `histories[].actorName` | Không trả cho ứng viên |

Đổi mã lý do sang tên: `GET /api/v1/lookups/APPLICATION_REJECTION_REASON` (API lookup có sẵn, công khai).

Lỗi: `404 APPLICATION_NOT_FOUND`.

### 5.5. `GET /applications/{id}/resume`

Response: `ResumeContentResponse` dựng từ snapshot của **bản đã nộp**, cùng DTO với trường `version` của `GET /resumes/{id}`:

```json
{
  "data": {
    "templateRevisionId": 2,
    "html": "<div class=\"cv-page\" data-cv-format=\"1\">...</div>",
    "resumeSource": "BUILDER",
    "sourceFile": null,
    "sectionDefinitions": [ { "code": "PERSONAL", "name": "Thông tin cá nhân" } ],
    "profile": { "fullName": "NguyenA", "email": "a@mail.local", "phone": "0912345678" },
    "links": [], "experiences": [], "educations": [], "skills": [],
    "projects": [], "certificates": [], "languages": [], "sectionItems": []
  },
  "message": "Lấy CV đã nộp thành công"
}
```

Không đọc bảng CV nên vẫn xem được sau khi ứng viên sửa hoặc xóa CV gốc.
Với bản chụp CV upload, `resumeSource` là `UPLOADED` và `sourceFile` có `id`, `fileName`, `type`, `filePath` của tệp đã nộp; `html`, `templateHtml`, `templateRevisionId` đều là `null`. Ứng viên dùng `filePath` để xem hoặc tải tệp của mình. Bản chụp cũ thiếu `resumeSource` được coi là `BUILDER` và tiếp tục dựng HTML.

### 5.6. `PATCH /applications/{id}/resume`

Request:

```json
{ "resumeId": 1, "version": 0 }
```

- Có thể chọn CV khác, hoặc chính CV đó (ví dụ sau khi đã sửa). Lần nào cũng chụp lại snapshot mới từ nội dung hiện tại của CV.

Response: `ApplicationResponse` chi tiết. Đơn được chụp snapshot mới, cập nhật `resumeId`, `version` tăng 1, và lịch sử thêm một dòng:

```json
{ "action": "RESUME_CHANGED", "fromStatus": "APPLIED", "toStatus": "APPLIED", "actorType": "CANDIDATE", "note": null }
```

Lỗi:

| HTTP | Mã | Khi nào |
| --- | --- | --- |
| 400 | `APPLICATION_RESUME_CHANGE_NOT_ALLOWED` | Đơn không còn `APPLIED`, hoặc NTD đã xem |
| 404 | `APPLICATION_RESUME_NOT_FOUND` | CV không thuộc ứng viên hoặc đã bị xóa |
| 409 | `APPLICATION_MODIFIED` | `version` cũ |

Thao tác này không gửi email, vì NTD chưa xem đơn.

### 5.7. `POST /applications/{id}/withdraw`

Request:

```json
{ "withdrawReason": "Đã nhận việc ở công ty khác", "version": 0 }
```

`withdrawReason` tùy chọn, tối đa 500 ký tự.

Response: `ApplicationResponse` chi tiết với `"status": "WITHDRAWN"`, `"withdrawReason": "..."`, `"canWithdraw": false`.

Lỗi: `400 APPLICATION_WITHDRAW_NOT_ALLOWED` khi đơn đã kết thúc; `409 APPLICATION_MODIFIED`.

Tác dụng phụ: ghi lịch sử `WITHDRAWN` và gửi email cho NTD. Ứng viên nộp lại tin này được ngay. Rút khi đang `OFFER` thì offer chuyển `CANCELLED` (nên dùng "Từ chối offer" ở 5.8 để NTD biết lý do).

### 5.8. Phản hồi đề nghị làm việc

`POST /applications/{id}/offer/accept` và `POST /applications/{id}/offer/decline`.

```json
{ "offerVersion": 1 }
{ "offerVersion": 1, "reason": "Đã nhận việc ở công ty khác" }
```

`offerVersion` = `offer.version` lấy từ chi tiết đơn: NTD sửa offer thì version tăng, ứng viên phải tải lại trước khi phản hồi. `reason` chỉ dùng khi từ chối, tùy chọn, ≤ 500 ký tự.

`ApplicationOfferResponse`:

```json
{
  "id": 1, "position": "Backend Developer", "salary": 20000000, "startDate": "2026-12-01",
  "note": "Thử việc 2 tháng", "expiresAt": "2026-11-10T10:00:00Z",
  "status": "SENT", "expired": false, "sentAt": "2026-11-01T09:30:00Z", "version": 1
}
```

| Field | Ý nghĩa |
| --- | --- |
| `salary` | VND / tháng |
| `status` | `SENT` (chờ phản hồi), `ACCEPTED`, `DECLINED`, `CANCELLED` (NTD từ chối đơn hoặc ứng viên rút trước khi phản hồi) |
| `expired` | `SENT` nhưng đã quá `expiresAt`: không chấp nhận được, vẫn từ chối được; NTD gửi lại với hạn mới |
| `respondedAt`, `declineReason` | Có sau khi ứng viên phản hồi |

| Hành động | Kết quả |
| --- | --- |
| Chấp nhận | Đơn `HIRED`, offer `ACCEPTED`. Response có `positionsFilled`; khi đợt hiện tại đủ `positions`, bài tự chuyển `CLOSED` và ngừng nhận đơn mới. NTD nhận email + thông báo `OFFER_ACCEPTED` |
| Từ chối | Đơn `REJECTED`, `rejectionReasonCode = CANDIDATE_DECLINED_OFFER`, `rejectionNote = reason`, chia sẻ với ứng viên; offer `DECLINED`. Ứng viên **không** nhận email "hồ sơ chưa phù hợp"; NTD nhận email + thông báo `OFFER_DECLINED`. Nộp lại sau 14 ngày như mọi đơn `REJECTED` |

Lịch sử ghi `STATUS_CHANGED` với `actorType = CANDIDATE`.

Lỗi: `404 APPLICATION_OFFER_NOT_FOUND`, `400 APPLICATION_OFFER_NOT_PENDING` (đơn không còn `OFFER` hoặc đã phản hồi), `400 APPLICATION_OFFER_EXPIRED` (chỉ khi chấp nhận), `409 APPLICATION_OFFER_MODIFIED`.

---

## 6. API nhà tuyển dụng

Yêu cầu role `EMPLOYER`. Chỉ thao tác được trên đơn thuộc **tin của chính mình** (`employer_posts.employer_id`). Code nằm ở `EmployerApplicationController` và `EmployerApplicationServiceImpl`.

| Method | Endpoint | Tác dụng |
| --- | --- | --- |
| `POST` | `/employer/applications/search` | Danh sách đơn |
| `GET` | `/employer/applications/posts/{postId}?page=0&size=20` | Danh sách đơn của một bài đăng |
| `GET` | `/employer/applications/overview?postId=` | Đếm số đơn theo trạng thái |
| `GET` | `/employer/posts/{postId}/recruitment-rounds` | Các đợt tuyển của một bài đăng |
| `GET` | `/employer/applications/{id}` | Chi tiết đơn (lần đầu mở sẽ đánh dấu đã xem) |
| `GET` | `/employer/applications/{id}/resume` | Xem CV đã nộp |
| `GET` | `/employer/applications/{id}/resume/source-file?download=false` | Xem hoặc tải tệp CV gốc đã nộp |
| `PATCH` | `/employer/applications/{id}/status` | Đổi trạng thái |
| `GET` | `/employer/applications/{id}/histories` | Lịch sử đầy đủ |
| `GET` | `/employer/applications/{id}/notes` | Danh sách ghi chú nội bộ |
| `POST` | `/employer/applications/{id}/notes` | Thêm ghi chú |
| `PUT` | `/employer/applications/{id}/notes/{noteId}` | Sửa ghi chú của mình |
| `DELETE` | `/employer/applications/{id}/notes/{noteId}` | Xóa ghi chú của mình (xóa mềm) |

### 6.1. `POST /employer/applications/search`

Request (mọi trường đều tùy chọn):

```json
{
  "postId": 1,
  "recruitmentRound": 2,
  "statuses": ["APPLIED"],
  "keyword": "nguyen",
  "appliedFrom": "2026-10-01T00:00:00Z",
  "appliedTo": "2026-10-31T23:59:59Z",
  "page": 0,
  "size": 20
}
```

- `postId` để trống thì lấy đơn của mọi tin.
- `recruitmentRound` để trống thì lấy tất cả đợt; gửi số đợt để xem riêng hồ sơ của lần tuyển đó. `GET /employer/applications/posts/{postId}?recruitmentRound=2&page=0&size=20` dùng cùng bộ lọc.
- `GET /employer/posts/{postId}/recruitment-rounds` trả đợt mới trước, gồm `number`, `openedAt`, `closedAt`, `closeReason`, `positions`, `legacy`, `current`. `EmployerPostResponse.recruitmentRound` là đợt hiện tại. FE nên mặc định chọn đợt này và gửi cùng `recruitmentRound` vào danh sách và overview; cho phép chọn đợt cũ hoặc tất cả.
- Mỗi `ApplicationResponse` có `recruitmentRound`. Đơn của đợt trước vẫn xem và xử lý được sau khi bài đóng. Mở lại tạo đợt mới; kiểm tra trùng đơn và thời gian chờ nộp lại chỉ áp dụng trong cùng đợt.
- Khi số đơn `HIRED` của đợt hiện tại đạt `positions`, bài tự chuyển `CLOSED`, đợt có `closeReason = FILLED`, và không nhận thêm đơn. Tin `CLOSED` hoặc hết hạn cũng không nhận đơn mới. FE vẫn xem các đơn cũ theo đợt. Giảm `positions` xuống bằng hoặc dưới số `HIRED` hiện tại cũng đóng bài.
- Bài/đơn trước migration được gán đợt 1 (`legacy: true`); các đợt mở lại trước đó không thể tách chính xác vì chưa lưu lịch sử. `openedAt`/`closedAt` của đợt legacy có thể là `null`. Bài cũ đang `ACTIVE` mà tổng số `HIRED` đã đủ `positions` được đóng khi migration chạy; nếu đó thực ra là các lần tuyển trước, NTD mở lại bài để bắt đầu đợt mới.
- Mỗi đơn ở danh sách và chi tiết nhà tuyển dụng, cũng như API ứng viên ở mục 5.3–5.4, có `aiAssessment`:

```json
"aiAssessment": {
  "status": "COMPLETED",
  "score": 82,
  "note": "Phù hợp Java và Spring; CV chưa thể hiện kinh nghiệm AWS.",
  "scoredAt": "2026-11-05T08:00:00Z"
}
```

  `status` là `PENDING`, `COMPLETED`, `UNAVAILABLE` (AI chưa cấu hình/tắt) hoặc `FAILED`. Khi chưa hoàn thành, các trường `score`, `note`, `scoredAt` có thể vắng mặt. Đơn cũ chưa được chấm sẽ không có trường `aiAssessment`. Kết quả AI là gợi ý tham khảo, không tự đổi trạng thái đơn.

  `GET /employer/applications/{id}` và `GET /applications/{id}` trả thêm `aiAssessment.reviews` sau khi chấm xong. Mỗi phần tử tương ứng đúng một mục CV đã nộp; danh sách phân trang chỉ trả điểm và nhận xét tổng quan để giữ payload nhỏ:

```json
"reviews": [
  {
    "key": "experiences:0",
    "section": "EXPERIENCE",
    "title": "Backend Developer — Công ty A",
    "score": 84,
    "strengths": "Mục này thể hiện kinh nghiệm xây API bằng Java và Spring Boot, phù hợp yêu cầu chính của tin.",
    "gaps": "Chưa thấy bằng chứng về AWS hoặc xử lý tải lớn trong kinh nghiệm này.",
    "suggestion": "Hỏi ứng viên về môi trường triển khai và quy mô lưu lượng của dự án."
  }
]
```

  Các `section` gồm `PROFILE`, `SKILL`, `EXPERIENCE`, `EDUCATION`, `PROJECT`, `CERTIFICATE`, `LANGUAGE`, `LINK` và mã mục bổ sung của CV. `key` là vị trí ổn định trong bản CV đã nộp (`experiences:0`, `sectionItems:0:1`...), giúp FE gắn nhận xét cạnh mục tương ứng. AI chấm theo nhóm tối đa 6 mục mỗi lượt và backend chỉ chấp nhận kết quả khi đủ nhận xét cho mọi mục được yêu cầu. Vì vậy CV dài có thể ở `PENDING` lâu hơn.

  Khi nộp đơn hoặc đổi CV đã nộp, hệ thống ghi `PENDING` cùng giao dịch lưu đơn rồi chấm nền bằng `app.llm` hiện có. Lỗi AI không làm hỏng đơn; FE tải lại danh sách để nhận trạng thái mới. Kết quả từ CV cũ không thể ghi đè lượt chấm của CV mới. `APP_APPLICATION_AI_ENABLED=false` tắt chấm điểm; cần cấu hình `LLM_BASE_URL` và `LLM_API_KEY` để gọi model.

  Hướng dẫn ghép FE riêng: [`docs/application-ai-fe-integration.md`](application-ai-fe-integration.md).
- Mỗi đơn trong danh sách (và ở chi tiết 6.3) có `interviewSummary` nếu đơn đã từng có buổi phỏng vấn hoặc đang `INTERVIEW`:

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
- `keyword` tìm (không phân biệt hoa thường) trong họ tên, email, số điện thoại trên đơn, tiêu đề tin và tên công ty.
- Service ghi đè `employerId` bằng id người đăng nhập, nên NTD chỉ thấy đơn thuộc tin của mình.

Response: `PageResponse<ApplicationResponse>` dạng rút gọn, giống 5.3.

### 6.2. `GET /employer/applications/overview?postId=1`

`postId` để trống thì đếm trên mọi tin. Thêm `recruitmentRound=2` để chỉ đếm đợt 2 của tin. Có thể truyền thêm `keyword`, `appliedFrom`, `appliedTo` giống API tìm đơn để số đếm khớp bộ lọc từ khóa/khoảng ngày; thời gian là `createdAt` của đơn và hai mốc đều được tính. `statuses` không áp dụng vì response cần số đếm của mọi cột. "Chưa xem" chính là số đơn `APPLIED`.

```json
{
  "data": {
    "total": 2,
    "byStatus": { "APPLIED": 2, "REVIEWING": 0, "INTERVIEW": 0,
                  "OFFER": 0, "HIRED": 0, "REJECTED": 0, "WITHDRAWN": 0 }
  },
  "message": "Lấy thống kê đơn ứng tuyển thành công"
}
```

### 6.3. `GET /employer/applications/{id}`

Lần đầu chủ tin mở:
- Ghi `employer_viewed_at`.
- Nếu đơn đang `APPLIED` thì chuyển `REVIEWING`, ghi lịch sử với tác nhân `SYSTEM`, và gửi email "NTD đã xem hồ sơ" cho ứng viên.

Response — `ApplicationResponse` chi tiết, gồm thêm các trường riêng cho NTD:

```json
{
  "data": {
    "id": 5,
    "status": "REVIEWING",
    "appliedAt": "2026-10-09T10:12:40Z",
    "statusChangedAt": "2026-10-09T10:12:41Z",
    "viewed": true,
    "version": 1,
    "postId": 1, "postTitle": "Backend Java Intern", "postStatus": "ACTIVE",
    "company": { "id": 1, "name": "Cong ty ABC" },
    "candidateId": 3, "fullName": "TranB", "email": "b@mail.local", "phone": "0912345678",
    "resumeId": 2,
    "coverLetter": "Xin ứng tuyển vị trí này",
    "allowedNextStatuses": ["REJECTED"],
    "previousApplications": [
      { "id": 4, "status": "WITHDRAWN", "appliedAt": "2026-10-09T10:12:30Z" },
      { "id": 3, "status": "REJECTED", "appliedAt": "2026-10-09T10:10:48Z" }
    ],
    "histories": [
      { "id": 9, "action": "SUBMITTED", "toStatus": "APPLIED", "actorType": "CANDIDATE", "actorName": "Ung vien b" },
      { "id": 10, "action": "STATUS_CHANGED", "fromStatus": "APPLIED", "toStatus": "REVIEWING", "actorType": "SYSTEM" }
    ]
  }
}
```

| Field | Ý nghĩa |
| --- | --- |
| `allowedNextStatuses` | FE chỉ hiện nút cho các trạng thái trong danh sách này. Đã bỏ `OFFER` khi còn buổi mở hoặc chưa có buổi hoàn thành đạt |
| `canSendOffer` | Hiện nút "Gửi đề nghị": đơn `INTERVIEW` đủ điều kiện sang `OFFER`, hoặc đơn `OFFER` chưa được phản hồi (sửa / gửi lại) |
| `offer` | Đề nghị đã gửi (mục 5.8) |
| `previousApplications` | Các đơn cũ của cùng ứng viên trên cùng tin, dùng làm ngữ cảnh khi ứng viên nộp lại |
| `rejectionReasonCode`, `rejectionNote`, `rejectionShared` | Luôn trả đầy đủ cho NTD khi đơn `REJECTED` |
| `withdrawReason` | Có khi ứng viên đã rút |
| `histories[].actorName` | Tên người thao tác |


### 6.4. `GET /employer/applications/{id}/resume`

Giống 5.5. Gọi API này **không** đánh dấu đã xem; chỉ API chi tiết ở 6.3 mới đánh dấu.
Hướng dẫn ghép màn FE: [employer-cv-source-fe-integration.md](employer-cv-source-fe-integration.md).
Với CV upload, `sourceFile.filePath` trỏ đến `/api/v1/employer/applications/{id}/resume/source-file`, không phải URL tải tệp chung. Chỉ `resumeSource = BUILDER` mới dựng CV từ HTML.

`GET /employer/applications/{id}/resume/source-file` trả PDF/DOCX đã nộp; `download=true` đặt `Content-Disposition: attachment`, mặc định là `inline`. Chỉ tài khoản `EMPLOYER` sở hữu tin của đơn đó được truy cập; đơn không có tệp, tệp không còn tồn tại, hoặc không đúng chủ tệp đều trả `404`. URL `/files/{id}/download` chỉ cho chủ tệp truy cập tệp CV nguồn. Tệp của đơn cũ không được suy ra từ `resumeId`.

### 6.5. `PATCH /employer/applications/{id}/status`

Request — nhận đề nghị làm việc (đơn `INTERVIEW`, không còn buổi phỏng vấn đang mở):

```json
{ "toStatus": "OFFER", "version": 4 }
```

Mời phỏng vấn không còn đi qua API này: dùng `POST /employer/applications/{id}/interviews`.

Request — từ chối:

```json
{
  "toStatus": "REJECTED",
  "rejectionReasonCode": "SKILLS_NOT_MATCH",
  "rejectionNote": "Vị trí cần kinh nghiệm Spring Boot thực tế.",
  "shareReasonWithCandidate": true,
  "version": 1
}
```

| Trường | Ràng buộc |
| --- | --- |
| `toStatus` | Bắt buộc, phải nằm trong `allowedNextStatuses` |
| `rejectionReasonCode` | Bắt buộc khi `REJECTED`. Phải là mã đang active trong lookup `APPLICATION_REJECTION_REASON`; viết thường cũng được |
| `rejectionNote` | Tối đa 1000 ký tự. Bắt buộc khi mã là `OTHER` |
| `shareReasonWithCandidate` | Mặc định `false` |
| `version` | Bắt buộc |

Response: `ApplicationResponse` chi tiết.

Lỗi riêng khi chuyển `OFFER`: 409 `APPLICATION_HAS_OPEN_INTERVIEW` (còn buổi mở), 400 `APPLICATION_OFFER_REQUIRES_PASSED_INTERVIEW` (chưa có buổi hoàn thành đạt). `toStatus = HIRED` luôn bị 400 `APPLICATION_INVALID_STATUS_TRANSITION`. Nên dùng 6.8 thay cho chuyển tay sang `OFFER` để ứng viên nhận luôn nội dung offer.

`positionsFilled = true` nằm trong response chấp nhận offer của ứng viên (mục 5.8) khi số đơn `HIRED` trong đợt hiện tại ≥ `positions`; bài tự đóng. NTD nhận thông báo `OFFER_ACCEPTED`.

Lỗi:

| HTTP | Mã | Ví dụ message |
| --- | --- | --- |
| 400 | `APPLICATION_INVALID_STATUS_TRANSITION` | "Không thể chuyển từ REVIEWING sang HIRED" |
| 400 | `APPLICATION_REJECTION_REASON_REQUIRED` | "Vui lòng chọn lý do từ chối" |
| 400 | `APPLICATION_REJECTION_REASON_INVALID` | "Lý do từ chối không hợp lệ" |
| 400 | `APPLICATION_REJECTION_NOTE_REQUIRED` | "Vui lòng nhập lý do cụ thể" |
| 409 | `APPLICATION_MODIFIED` | "Đơn vừa được cập nhật, vui lòng tải lại" |
| 404 | `APPLICATION_NOT_FOUND` | Đơn không thuộc tin của NTD |

Tác dụng phụ: ghi lịch sử `STATUS_CHANGED` và gửi email cho ứng viên.

### 6.6. `GET /employer/applications/{id}/histories`

```json
{
  "data": [
    { "id": 1, "action": "SUBMITTED", "toStatus": "APPLIED", "actorType": "CANDIDATE", "actorName": "Ung vien a", "createdAt": "..." },
    { "id": 3, "action": "RESUME_CHANGED", "fromStatus": "APPLIED", "toStatus": "APPLIED", "actorType": "CANDIDATE", "actorName": "Ung vien a", "note": "v3", "createdAt": "..." },
    { "id": 4, "action": "STATUS_CHANGED", "fromStatus": "APPLIED", "toStatus": "REVIEWING", "actorType": "SYSTEM", "createdAt": "..." },
    { "id": 6, "action": "STATUS_CHANGED", "fromStatus": "REVIEWING", "toStatus": "INTERVIEW", "actorType": "EMPLOYER", "actorName": "HR ABC", "createdAt": "..." }
  ]
}
```

### 6.7. Ghi chú nội bộ

Request tạo hoặc sửa:

```json
{ "content": "Ứng viên phù hợp, hẹn phỏng vấn tuần sau" }
```

`content` bắt buộc, tối đa 2000 ký tự.

Response của tạo/sửa (`ApplicationNoteResponse`):

```json
{
  "data": {
    "id": 1,
    "content": "Ứng viên phù hợp, hẹn phỏng vấn tuần sau",
    "authorId": 4,
    "authorName": "HR ABC",
    "createdAt": "2026-10-09T10:11:29Z",
    "lastModifiedAt": "2026-10-09T10:11:29Z"
  },
  "message": "Lưu ghi chú thành công"
}
```

- `GET .../notes` trả mảng các phần tử như trên, mới nhất trước.
- `DELETE` không có `data`.
- Sửa hoặc xóa ghi chú không phải của mình trả `404 APPLICATION_NOTE_NOT_FOUND`.

---

### 6.8. `PUT /employer/applications/{id}/offer`

Gửi / gửi lại đề nghị làm việc (đặc tả 9.5).

```json
{
  "position": "Backend Developer",
  "salary": 20000000,
  "startDate": "2026-12-01",
  "note": "Thử việc 2 tháng",
  "expiresAt": "2026-11-10T10:00:00Z",
  "version": 4
}
```

| Field | Luật |
| --- | --- |
| `position` | Bắt buộc, ≤ 200 ký tự. FE gợi ý sẵn tiêu đề tin |
| `salary` | Bắt buộc, > 0, VND / tháng |
| `startDate` | Bắt buộc, không trước hôm nay (giờ Việt Nam) |
| `expiresAt` | Bắt buộc, sau hiện tại và không muộn hơn hết ngày `startDate` |
| `note` | Tùy chọn, ≤ 2000 ký tự |
| `version` | `version` của **đơn** |

- Đơn `INTERVIEW`: kiểm tra điều kiện sang `OFFER` (mục 2.2) rồi chuyển luôn; lịch sử có `STATUS_CHANGED INTERVIEW → OFFER` và `OFFER_SENT`. Ứng viên chỉ nhận một email/thông báo `OFFER_SENT` (không kèm email đổi trạng thái).
- Đơn `OFFER` (offer chưa có, hoặc đang `SENT`): ghi đè offer, `sentAt` = lúc gửi lại, `offer.version` tăng; dùng để sửa lương hoặc gia hạn khi đã hết hạn. Ứng viên nhận lại `OFFER_SENT`.
- Đơn đã vào `OFFER` qua đánh giá phỏng vấn (`nextStep = OFFER`) chưa có offer: ứng viên thấy trạng thái nhưng `offer` vắng mặt, NTD cần gọi API này.

Response: `ApplicationResponse` chi tiết có `offer`.

Lỗi: `400 APPLICATION_OFFER_NOT_ALLOWED` (đơn không ở `INTERVIEW` / `OFFER`), `409 APPLICATION_HAS_OPEN_INTERVIEW`, `400 APPLICATION_OFFER_REQUIRES_PASSED_INTERVIEW`, `400 APPLICATION_OFFER_START_DATE_INVALID`, `400 APPLICATION_OFFER_EXPIRES_AT_INVALID`, `409 APPLICATION_MODIFIED`, validation.

## 7. Danh mục lý do từ chối

Lookup type `APPLICATION_REJECTION_REASON`, seed trong migration `0027`. Đọc qua `GET /api/v1/lookups/APPLICATION_REJECTION_REASON`.

| code | Tiếng Việt | English |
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
| `OTHER` | Lý do khác (bắt buộc nhập lời nhắn) | Other |

---

## 8. Email

Email được gửi sau khi lưu xong và chạy nền. Ngôn ngữ theo cài đặt của **người nhận** (`user_settings.language`), gửi tới email **tài khoản** chứ không phải email liên hệ trên đơn. Mọi giá trị chèn vào email đều được escape HTML.

| Template | Khi nào | Người nhận | Tiêu đề (vi) |
| --- | --- | --- | --- |
| `APPLICATION_SUBMITTED` | Nộp đơn | Ứng viên | Bạn đã ứng tuyển {postTitle} |
| `APPLICATION_NEW_CANDIDATE` | Nộp đơn, nếu tin bật `receiveNotifyNewApplication` | NTD | Ứng viên mới cho {postTitle} |
| `APPLICATION_STATUS_CHANGED` | Chuyển sang `REVIEWING`, `INTERVIEW`, `OFFER`, `HIRED`, `REJECTED` | Ứng viên | Cập nhật hồ sơ {postTitle}: {statusLabel} |
| `APPLICATION_WITHDRAWN` | Ứng viên rút đơn | NTD | Ứng viên đã rút hồ sơ {postTitle} |
| `OFFER_SENT` | NTD gửi / gửi lại offer | Ứng viên | Đề nghị làm việc vị trí {position} |
| `OFFER_ACCEPTED` | Ứng viên chấp nhận offer | NTD | {candidateName} đã chấp nhận đề nghị {postTitle} |
| `OFFER_DECLINED` | Ứng viên từ chối offer | NTD | {candidateName} đã từ chối đề nghị {postTitle} |

Thông báo trong ứng dụng cùng tên (`OFFER_SENT`, `OFFER_ACCEPTED`, `OFFER_DECLINED`, `targetType = APPLICATION`, `targetId` = id đơn) đi kèm 3 email trên.

- Email từ chối có thêm "Lý do: … - lời nhắn." (chỉ khi NTD chia sẻ), và **luôn** có dòng "Bạn có thể ứng tuyển lại vị trí này từ ngày dd/MM/yyyy."
- Nút "Xem hồ sơ" trỏ tới `APP_APPLICATION_CANDIDATE_URL/{id}` (ứng viên) hoặc `APP_APPLICATION_EMPLOYER_URL/{id}` (NTD).

---

## 9. Dữ liệu, cấu hình và file thay đổi

### 9.1. Bảng (migration `0027-create-applications.yaml`, `0028-remove-resume-versions.yaml`)

| Bảng | Nội dung chính |
| --- | --- |
| `applications` | `post_id`, `candidate_id`, `resume_source`, `resume_id`, `resume_snapshot` (JSONB, từ `0028`), `full_name`, `email`, `phone`, `cover_letter`, `status`, `status_changed_at`, `employer_viewed_at`, `rejection_reason_code`, `rejection_note`, `rejection_shared`, `withdraw_reason`, `version`, audit, `is_deleted` |
| `application_status_histories` | `application_id`, `action`, `from_status`, `to_status`, `actor_type`, `actor_user_id`, `reason_code`, `note`, audit. Chỉ thêm, không sửa |
| `application_notes` | `application_id`, `author_id`, `content`, audit, `is_deleted` |
| `application_ai_assessments` | `application_id`, dấu vết bản CV/request được chấm, `status`, `score` (0–100), `note`, `reviews_json` (từ migration `0048`), `scored_at` |

Chống trùng trong từng đợt bằng index: `UNIQUE (post_id, recruitment_round, candidate_id) WHERE status NOT IN ('WITHDRAWN','REJECTED') AND NOT is_deleted`.

### 9.2. Cấu hình mới

| Biến môi trường | Mặc định | Ý nghĩa |
| --- | --- | --- |
| `APP_APPLICATION_REAPPLY_COOLDOWN_DAYS` | `14` | Số ngày chờ nộp lại sau khi bị từ chối. `0` = nộp lại ngay (tiện khi demo) |
| `APP_APPLICATION_CANDIDATE_URL` | `https://web.phhjob.click/applications` | Link trang chi tiết đơn phía ứng viên trong email |
| `APP_APPLICATION_EMPLOYER_URL` | `https://web.phhjob.click/employer/applications` | Link trang chi tiết đơn phía NTD trong email |

### 9.3. File mới

- `application/**`: 2 controller, 2 service kèm impl, 3 entity, 3 repository, 5 enum, 6 request DTO, 5 response DTO, `ApplicationEvent`, `ApplicationEmailListener`, `ApplicationProperties`.
- `post/controller/PublicPostController.java`, `post/dto/request/PublicPostFilterRequest.java`.
- `db/changelog/changes/0027-create-applications.yaml`.
- `src/test/java/org/backend/application/service/ApplicationServiceTest.java`.

### 9.4. File sửa ngoài module

| File | Thay đổi |
| --- | --- |
| `post/entity/EmployerPost.java` | Thêm `isOpenForApplications(now)` |
| `post/service/EmployerPostService(Impl).java` | Thêm `searchPublicPosts`, `getPublicPost`; chặn xóa tin đã có đơn |
| `resume/service/ResumeService(Impl).java` | `snapshot(resume)` chụp nội dung CV thành JSON; `renderSnapshot(json)` dựng lại `ResumeContentResponse` (thay cho `versionSnapshot(versionId)` trước `0028`) |
| `notification/email/enums/EmailTemplateCode.java` | Thêm 4 template, dùng chung `layout(...)` |
| `common/config/SecurityConfig.java` | Mở công khai `POST /posts/search`, `GET /posts/*` |
| `common/exception/ErrorMessage.java`, `GlobalExceptionHandler.java` | Thêm 18 mã lỗi; lỗi optimistic lock trả 409 |
| `SmartJobApplication.java` | Thêm `@EnableAsync` |
| `lookup/constant/LookupTypes.java` | Thêm hằng lookup `APPLICATION_REJECTION_REASON` |
| `application.yml`, `.env.example` | Thêm 3 biến ở 9.2 |
| `i18n/messages-vi/en.properties` | Message lỗi, nhãn trạng thái, nội dung email |
| `postman/smart-job-api.postman_collection.json` | Thêm 3 folder: Public - Posts, Job Seeker - Applications, Employer - Applications |

---

## 10. Điểm cần bạn xác nhận

| # | Điểm | Hiện tại | Lựa chọn khác |
| --- | --- | --- | --- |
| 1 | URL trong email | Mặc định `https://web.phhjob.click/applications` và `/employer/applications` (đã chốt 12/10) | Frontend cần có 2 trang `/applications/:id` và `/employer/applications/:id`; chạy local thì ghi đè trong `.env` |
| 2 | API tin công khai trả `EmployerPostResponse` | Có cả `employerId`, `receiveNotifyNewApplication`, `showContactInformation` | Tạo DTO công khai riêng để ẩn các trường này |
| 3 | API tin công khai trả Spring `Page` (`content`, `totalElements`) | Giống `/employer/posts/search` | Đổi sang `PageResponse` (`items`, `totalItems`) giống API CV và ứng tuyển |
| 4 | Số đơn trên từng tin trong danh sách tin của NTD | Chưa làm, FE gọi `overview?postId=` | Thêm `applicationCount`, `newApplicationCount` vào `EmployerPostResponse` |
| 5 | Email "NTD đã xem hồ sơ" | Có gửi | Bỏ nếu thấy nhiều email quá |
| 6 | NTD đổi trạng thái thẳng từ danh sách | Đơn tự được đánh dấu đã xem | Bắt buộc mở chi tiết trước |
| 7 | Ứng viên rút đơn khi đang `OFFER` | Cho phép (offer → `CANCELLED`); đã có "từ chối offer" riêng (01/11) | Chặn rút khi đang `OFFER`, bắt buộc dùng "từ chối offer" |
| 8 | Nộp lại sau khi bị từ chối | Không giới hạn số lần, chỉ chờ 14 ngày | Thêm giới hạn, ví dụ tối đa 3 đơn trên một tin |
| 9 | Tài khoản bị khóa / ứng viên bị xóa | Không xử lý riêng | Ẩn đơn của tài khoản bị xóa khỏi danh sách NTD |
