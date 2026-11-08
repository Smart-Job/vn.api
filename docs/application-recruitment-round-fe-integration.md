# API design: Đợt tuyển và danh sách ứng tuyển

Cập nhật: 08/11/2026. Tài liệu mô tả contract backend đã triển khai cho FE và QA. API có tiền tố `/api/v1`, gửi Bearer token theo vai trò `EMPLOYER` hoặc `JOB_SEEKER`. Response bọc trong `ApiResponse`; các ví dụ dưới đây chỉ ghi phần `data` khi không cần phần bọc.

FE dùng các API/field mới sau khi backend đã chạy migration `0051-post-recruitment-rounds`.

## 1. Quy tắc cần thể hiện trên giao diện

Một bài đăng có thể mở tuyển nhiều lần. Mỗi lần mở lại sau khi đã đóng/hết hạn là một **đợt tuyển** mới, đánh số `1`, `2`, ... Đơn tháng 6 thuộc đợt 1, đơn tháng 9 thuộc đợt 2, dù có cùng `postId`.

| Tình huống | Nhận đơn mới | Đơn đã nộp |
| --- | --- | --- |
| Bài `ACTIVE`, còn hạn, đợt hiện tại chưa đủ `positions` | Có, nếu ứng viên đủ điều kiện | Xem và xử lý bình thường |
| Số đơn `HIRED` của đợt hiện tại đạt `positions` | Không. Backend tự chuyển bài sang `CLOSED`, `closeReason = FILLED` | Vẫn xem và xử lý được |
| NTD đóng bài thủ công trước hạn | Không, `closeReason = MANUAL` | Vẫn xem và xử lý được |
| Bài quá `expireDate` | Không; đợt hiện tại có thể hiển thị `closeReason = EXPIRED` dù `post.status` còn `ACTIVE` | Vẫn xem và xử lý được |
| NTD mở lại bài | Có trong **đợt mới** nếu còn hạn và chưa đủ người | Đơn đợt trước giữ nguyên |

`recruitmentRound` là **đợt tuyển của bài**, khác với `interviewSummary.currentRoundNo` là **vòng phỏng vấn của một đơn**. Không dùng hai số này thay cho nhau.

## 2. Contract chung

Tất cả path trong tài liệu này có tiền tố `/api/v1`. Request dùng `Authorization: Bearer <token>`; các request có body JSON dùng `Content-Type: application/json`. API thành công trả HTTP `200`:

```json
{
  "data": {},
  "message": "Thông báo theo ngôn ngữ hiện tại",
  "statusCode": 200,
  "success": true
}
```

Lỗi trả HTTP status tương ứng và cùng wrapper với `success: false`. `data`/`errors` có thể không xuất hiện. `message` được dịch theo locale. **Payload lỗi không có trường mã lỗi ổn định**: các mã `APPLICATION_*` viết bên dưới là khóa nội bộ backend để đối chiếu log/test, không phải field FE đọc được. FE nên dựa vào `canApply`/`reason` từ eligibility; khi request ghi thất bại, dùng HTTP status và `message` rồi tải lại trạng thái.

`PageResponse<ApplicationResponse>` trong `data` có `items`, `page`, `size`, `totalItems`, `totalPages`, `first`, `last`. `page` bắt đầu từ 0; mặc định `page = 0`, `size = 20`, tối đa `size = 100`. Danh sách đơn sắp theo thời điểm tạo giảm dần rồi `id` giảm dần. Thời gian là ISO-8601 UTC.

## 3. API design cho nhà tuyển dụng

### 3.1. Bài đăng và đợt tuyển

| Method + path | Request | `data` | Ghi chú |
| --- | --- | --- | --- |
| `GET /employer/posts/{postId}` | Path `postId` | `EmployerPostResponse` | Có `id`, `status`, `positions`, `recruitmentRound`, `activeDate`, `expireDate`, `paidUntil` và các trường bài đăng hiện có. |
| `GET /employer/posts/{postId}/recruitment-rounds` | Path `postId` | `RecruitmentRoundResponse[]` | Chỉ bài thuộc công ty của NTD; số đợt giảm dần. |
| `POST /employer/posts/search` | Filter bài đăng hiện có | Spring `Page<EmployerPostResponse>` | Từng bài có `recruitmentRound`. Response phân trang này khác `PageResponse` của API đơn. |

Ví dụ response đầy đủ của `GET /api/v1/employer/posts/42/recruitment-rounds`:

```json
{
  "data": [
    {
      "number": 2,
      "openedAt": "2026-09-01T08:00:00Z",
      "closedAt": null,
      "closeReason": null,
      "positions": 1,
      "legacy": false,
      "current": true
    },
    {
      "number": 1,
      "openedAt": "2026-06-01T08:00:00Z",
      "closedAt": "2026-06-20T09:00:00Z",
      "closeReason": "FILLED",
      "positions": 1,
      "legacy": false,
      "current": false
    }
  ],
  "message": "Lấy thông tin bài đăng thành công",
  "statusCode": 200,
  "success": true
}
```

`number` là số đợt bắt đầu từ 1. `openedAt`/`closedAt` có thể `null` với dữ liệu `legacy`. `positions` là chỉ tiêu đợt; khi sửa chỉ tiêu lúc bài đang mở, chỉ tiêu đợt hiện tại cũng đổi. `closeReason` nhận `FILLED`, `MANUAL`, `EXPIRED` hoặc `null`. `current` chỉ đánh dấu đợt mới nhất. Bài chưa từng đăng có `recruitmentRound = 0` và trả `[]`.

### 3.2. Tìm đơn với bộ lọc

**`POST /employer/applications/search`** nhận body tùy chọn:

```http
POST /api/v1/employer/applications/search
Content-Type: application/json

{
  "postId": 42,
  "recruitmentRound": 2,
  "statuses": ["APPLIED", "REVIEWING"],
  "keyword": "Nguyễn",
  "appliedFrom": "2026-09-01T00:00:00Z",
  "appliedTo": "2026-09-30T23:59:59Z",
  "page": 0,
  "size": 20
}
```

| Field | Kiểu | Ý nghĩa |
| --- | --- | --- |
| `postId` | integer, tùy chọn | Chỉ đơn của một bài. |
| `recruitmentRound` | integer, tùy chọn | Chỉ một đợt; **bỏ field = tất cả đợt**, kể cả khi có `postId`. |
| `statuses` | enum[], tùy chọn | `APPLIED`, `REVIEWING`, `INTERVIEW`, `OFFER`, `HIRED`, `REJECTED`, `WITHDRAWN`. |
| `keyword` | string, tối đa 150 ký tự | Tên/email/điện thoại ứng viên, tiêu đề bài hoặc tên công ty. |
| `appliedFrom`, `appliedTo` | ISO-8601, tùy chọn | Lọc thời điểm tạo đơn, bao gồm hai đầu mút. |
| `page`, `size` | integer, tùy chọn | Mặc định 0/20, tối đa 100 dòng/trang. |

Backend tự giới hạn theo NTD đăng nhập; gửi `employerId` từ client không mở rộng quyền xem. Body có thể bỏ qua.

**`GET /employer/applications/posts/{postId}?recruitmentRound=2&page=0&size=20`** dùng khi chỉ lọc bài/đợt/phân trang. Query `recruitmentRound`, `page`, `size` đều tùy chọn; response và cách sắp xếp giống API search. Bỏ `recruitmentRound` vẫn trả tất cả đợt của bài.

Ví dụ `data` của cả hai API:

```json
{
  "items": [
    {
      "id": 801,
      "status": "APPLIED",
      "appliedAt": "2026-09-02T08:00:00Z",
      "statusChangedAt": "2026-09-02T08:00:00Z",
      "viewed": false,
      "version": 0,
      "postId": 42,
      "recruitmentRound": 2,
      "postTitle": "Lập trình viên",
      "postStatus": "ACTIVE",
      "company": {"id": 7, "name": "Công ty ABC", "verificationStatus": "VERIFIED"},
      "candidateId": 100,
      "fullName": "Nguyễn A",
      "email": "a@example.com",
      "phone": "0900000000",
      "resumeId": 18
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 1,
  "totalPages": 1,
  "first": true,
  "last": true
}
```

Ví dụ chỉ ghi field chính; `company` thực tế có dữ liệu công ty. `ApplicationResponse` bỏ field `null` khỏi JSON. `postTitle`/`postStatus` phản ánh **bài hiện tại**, không phải bản chụp lúc đơn được nộp. Dùng `recruitmentRound` của đơn để hiện nhãn đợt.

### 3.3. Thống kê cùng đợt

**`GET /employer/applications/overview?postId=42&recruitmentRound=2&keyword=Nguyen&appliedFrom=2026-09-01T00:00:00Z&appliedTo=2026-09-30T23:59:59Z`** không có body. `postId` tùy chọn; bỏ là toàn bộ bài của NTD. `recruitmentRound` tùy chọn; bỏ là gộp mọi đợt. `keyword`, `appliedFrom`, `appliedTo` lọc giống API tìm đơn; FE nên truyền cùng các giá trị này để số đếm khớp danh sách.

```json
{
  "total": 3,
  "byStatus": {
    "APPLIED": 1,
    "REVIEWING": 1,
    "INTERVIEW": 0,
    "OFFER": 0,
    "HIRED": 1,
    "REJECTED": 0,
    "WITHDRAWN": 0
  }
}
```

Đây là ví dụ phần `data`. `total` đếm **đơn**, còn `byStatus.HIRED` là số người đã nhận offer trong phạm vi lọc. Các trạng thái không có đơn vẫn trả 0. Chỉ `statuses` của API search không áp dụng cho overview vì cần số đếm của mọi cột.

### 3.4. Đóng/mở lại bài và xem đơn cũ

| Method + path | Body | Response / tác động |
| --- | --- | --- |
| `PATCH /employer/posts/{postId}/status` | `{"status":"CLOSED"}` | Đóng bài thủ công, đợt hiện tại có `MANUAL`. |
| `PATCH /employer/posts/{postId}/status` | `{"status":"ACTIVE"}` | Mở lại bài đã đóng/hết hạn, response `EmployerPostResponse.recruitmentRound` tăng 1. |
| `GET /employer/applications/{id}` | Không | Mở chi tiết đơn bất kỳ đợt nào nếu thuộc NTD. Lần xem đầu chuyển `APPLIED` sang `REVIEWING` và đặt `viewed = true`. |
| `PUT /employer/posts/{postId}` | Toàn bộ `EmployerPostRequest` | Sửa bài, gồm `title`, `description`, `salary`, `positions` bắt buộc; không dùng như PATCH một field. |

`PATCH` với `ACTIVE` khi bài vẫn mở và còn hạn không tạo đợt mới. `EXPIRED` không phải status đích hợp lệ. Mở lại vẫn chịu điều kiện xác minh công ty, nội dung bài và lượt đăng/gói hiện có. Sửa bài đang mở không tự tạo đợt mới; nếu giảm `positions` xuống bằng/dưới số `HIRED` của đợt hiện tại thì bài tự đóng với `FILLED`. Sau khi xem chi tiết đơn lần đầu, FE tải lại danh sách/overview vì status có thể thay đổi.

Ví dụ mở lại:

```http
PATCH /api/v1/employer/posts/42/status
Content-Type: application/json

{"status":"ACTIVE"}
```

Response `data` có `id: 42`, `status: "ACTIVE"`, `positions: 1`, `recruitmentRound: 2` cùng các field bài đăng khác. FE lấy lại danh sách đợt và chọn số đợt response vừa trả.

## 4. API design cho ứng viên

### 4.1. Kiểm tra điều kiện

**`GET /posts/{postId}/apply-eligibility`** trả `ApplyEligibilityResponse`. Ví dụ phần `data` khi đã tuyển đủ:

```json
{
  "canApply": false,
  "recruitmentRound": 1,
  "reason": "POSITIONS_FILLED",
  "existingApplicationId": null,
  "reapplyAvailableAt": null,
  "resumes": [],
  "fullName": "Nguyễn B",
  "email": "b@example.com",
  "phone": "0910000000"
}
```

Các giá trị `reason` và cách hiển thị ở mục 3. Với bài không công khai/không còn được phép hiển thị, endpoint có thể trả `404` thay vì một `reason`. `existingApplicationId` chỉ xét đơn của **đợt hiện tại**. Thứ tự ưu tiên: đơn đã `HIRED`/đang xử lý → đủ `positions` → bài không mở → cooldown sau `REJECTED` → chưa có CV. Do đó ứng viên đã nộp có thể thấy `ALREADY_APPLIED` dù bài đã đóng.

### 4.2. Nộp đơn

**`POST /posts/{postId}/applications`**:

```http
POST /api/v1/posts/42/applications
Content-Type: application/json

{
  "resumeSource": "BUILDER",
  "resumeId": 18,
  "fullName": "Nguyễn B",
  "email": "b@example.com",
  "phone": "0910000000",
  "coverLetter": "Tôi quan tâm đến vị trí này."
}
```

`resumeSource` mặc định là `BUILDER` nếu không gửi và hiện chỉ có giá trị này. `resumeId`, `fullName`, `email`, `phone` bắt buộc; `coverLetter` tùy chọn, tối đa 3000 ký tự. Thành công HTTP `200` trả `ApplicationResponse` với `status = APPLIED`, `postId` và `recruitmentRound` của đợt hiện tại. FE **không gửi** số đợt lúc nộp; backend khóa bài, kiểm tra điều kiện/quota và gắn đợt khi lưu.

| Tình huống khi nộp | HTTP | Khóa nội bộ backend / cách xử lý FE |
| --- | --- | --- |
| Đủ `HIRED` trong đợt hiện tại | 400 | `APPLICATION_POSITIONS_FILLED`; tải lại eligibility, báo tuyển đủ. |
| Bài đóng/hết `expireDate` | 400 | `APPLICATION_POST_NOT_OPEN`; tải lại eligibility. |
| Đã `HIRED` trong đợt hiện tại | 400 | `APPLICATION_ALREADY_HIRED`; mở đơn cũ. |
| Đơn đang xử lý trong đợt hiện tại | 409 | `APPLICATION_ALREADY_EXISTS`; mở đơn cũ. |
| Còn thời gian chờ sau `REJECTED` | 400 | `APPLICATION_REAPPLY_TOO_SOON`; lấy `reapplyAvailableAt` từ eligibility. |
| Bài không công khai/không tồn tại | 404 | `EMPLOYER_POST_NOT_FOUND`; rời form. |

FE vẫn cần xử lý lỗi nộp dù eligibility vừa có `canApply = true`: người khác có thể nhận offer giữa hai request.

### 4.3. Danh sách đơn và nhận offer

- `POST /applications/search`: body `ApplicationFilterRequest`, ví dụ `{"postId":42,"page":0,"size":20}`. Backend chỉ trả đơn của ứng viên đăng nhập. Bỏ `recruitmentRound` để thấy mọi đợt; cùng `postId` có thể có nhiều `id`/`recruitmentRound`.
- `GET /applications/{id}`: xem chi tiết đơn của chính ứng viên. Có `recruitmentRound`, `offer`, `canRespondOffer`.
- `POST /applications/{id}/offer/accept`: body `{"offerVersion":3}`. Lấy số từ **`data.offer.version`**, không lấy `data.version` của đơn. Thành công chuyển đơn sang `HIRED`; response có `positionsFilled: true` nếu đợt hiện tại đạt chỉ tiêu. Với offer thuộc đợt cũ, `positionsFilled: false` và bài đợt mới không bị đóng. Offer đổi phiên bản, hết hạn hoặc không còn chờ sẽ bị từ chối theo contract offer.

Ví dụ phần `data` của response chấp nhận offer cuối cùng:

```json
{
  "id": 801,
  "postId": 42,
  "recruitmentRound": 2,
  "status": "HIRED",
  "positionsFilled": true
}
```

Ví dụ lược bỏ các field khác của `ApplicationResponse`. Sau khi nhận offer cuối cùng, FE NTD tải lại bài/đợt/overview; FE ứng viên tải lại bài/eligibility nếu đang ở màn chi tiết.

## 5. Luồng tích hợp FE

FE màn NTD lấy bài và danh sách đợt trước, mặc định chọn đợt `current: true`, đồng thời cho chọn **Tất cả đợt**. Chọn đợt N thì gửi `recruitmentRound=N` vào **cả** API danh sách lẫn overview; chọn tất cả thì bỏ tham số ở cả hai. Khi đổi bài/đợt, đặt `page=0`. Sau đóng/mở, sửa `positions`, nhận offer hoặc xem đơn lần đầu, tải lại dữ liệu liên quan.

## 6. Checklist FE và QA

Chuẩn bị một bài có `positions = 1`, ít nhất hai tài khoản ứng viên có CV và luồng gửi/chấp nhận offer. Kiểm tra bằng response API, không chỉ bằng nhãn trên màn hình.

- [ ] Bài mới mở có `recruitmentRound = 1`; API đợt trả đúng một đợt `current: true`. Ứng viên chưa nộp có `canApply = true`.
- [ ] Nộp đơn khi bài đang mở: đơn trong danh sách và chi tiết có `recruitmentRound = 1`; overview đợt 1 tăng.
- [ ] Có nhiều đơn `APPLIED`/`OFFER` hơn `positions` nhưng chưa có ai `HIRED`: bài vẫn nhận đơn. Chỉ `HIRED` mới tính vào chỉ tiêu.
- [ ] Ứng viên chấp nhận offer cuối cùng: response có `positionsFilled = true`; bài thành `CLOSED`, đợt 1 có `closeReason = FILLED`; bài biến khỏi tìm kiếm việc đang nhận đơn.
- [ ] Ứng viên mới mở bài đã tuyển đủ: không thấy nút nộp; `reason = POSITIONS_FILLED`. Nếu gọi nộp trực tiếp, nhận `400 APPLICATION_POSITIONS_FILLED`.
- [ ] Đơn đã có trước khi bài đóng vẫn mở chi tiết và xử lý được. Bài đóng thủ công trước khi đủ người cho ứng viên mới `POST_NOT_OPEN` / `APPLICATION_POST_NOT_OPEN`.
- [ ] Mở lại bài: `recruitmentRound = 2`, danh sách đợt có cả 2 và đợt 2 là `current`. Danh sách/overview đợt 2 không chứa đơn đợt 1; chọn “Tất cả đợt” thì thấy cả hai.
- [ ] Cùng ứng viên đã có đơn ở đợt 1 có thể nộp đơn mới ở đợt 2; hai đơn có `id` và `recruitmentRound` khác nhau.
- [ ] Chấp nhận offer của đơn đợt 1 sau khi bài đã mở đợt 2 không làm đóng đợt 2.
- [ ] Giảm `positions` của đợt đang mở xuống bằng số đã `HIRED`: bài ngừng nhận đơn.
- [ ] Bài hết hạn nhận đơn nhưng vẫn `ACTIVE`: ứng viên không nộp được; đợt hiện tại có thể trả `closeReason = EXPIRED`.
- [ ] Kiểm tra riêng khi chỉ `paidUntil` hết hạn: đối chiếu `closeReason` của đợt với eligibility trước khi quyết định hành vi FE; xem giới hạn contract ở mục 7.
- [ ] Với dữ liệu `legacy: true`, FE hiển thị “Đợt 1” dù `openedAt`/`closedAt` thiếu; không suy đoán tháng tuyển cũ từ mốc hiện tại của bài.

## 7. Giới hạn dữ liệu cũ và thời hạn gói

Migration gắn toàn bộ đơn cũ vào đợt 1. Nếu bài đã đóng/mở nhiều lần **trước** migration, hệ thống không thể khôi phục ranh giới từng đợt cũ; `legacy: true` đánh dấu nhóm lịch sử này. Bài cũ đang mở nhưng đã đủ `HIRED` được đóng trong migration.

**Trường hợp cần QA riêng:** `paidUntil` hết hạn có thể khiến API danh sách đợt suy ra `closeReason = EXPIRED` dù bài vẫn `ACTIVE`. Hiện kiểm tra nhận đơn dựa trên `status`, `expireDate`, tính công khai và quota `HIRED`; `paidUntil` không trực tiếp được kiểm tra trong `isOpenForApplications`. FE dùng eligibility làm nguồn quyết định nút nộp. Nếu sản phẩm muốn hết thời hạn gói cũng lập tức dừng nhận đơn, đây là điểm cần thống nhất và bổ sung backend.

Chi tiết các thao tác đơn khác: [`application-api.md`](application-api.md). Contract offer: [`offer-fe-integration.md`](offer-fe-integration.md).
