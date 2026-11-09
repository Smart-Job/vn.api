# Ghép dashboard doanh nghiệp

BE bổ sung ba API đọc. Prefix `/api/v1`, Bearer access token của EMPLOYER. JSON bọc trong `{success,statusCode,message,data}`. Ngày hiển thị theo giờ Việt Nam. Thời điểm trả về là UTC ISO-8601, FE chuyển sang giờ Việt Nam để hiển thị.

## Bắt đầu

Gọi API hiện có `GET /employer/dashboard/overview` để lấy companyId, companyName và companyVerificationStatus. Nếu companyId=null, hiển thị hướng dẫn tạo công ty. Các API chi tiết và API gói yêu cầu tài khoản đã có công ty, giống luồng thanh toán hiện có.

Khi đã có công ty, FE gọi song song bốn request:

1. `GET /employer/dashboard/tasks?previewLimit=5` cho phần việc cần xử lý.
2. `GET /employer/dashboard/applications?groupBy=DAY` cho tổng hồ sơ nhận được và biểu đồ.
3. `GET /employer/dashboard/posts?page=0&size=20` cho bảng tin và đợt tuyển.
4. `GET /employer/subscription` là API đã có cho gói và hạn mức còn lại.

Chỉ chart ở request 2 dùng khoảng ngày. Request 1, 3 và 4 phản ánh hiện tại hoặc tổng của cả đợt được chọn. Khi một request lỗi, hiển thị lỗi ở phần tương ứng; không đổi lỗi thành số 0.

## 1. Việc cần xử lý hiện tại

`GET /employer/dashboard/tasks?previewLimit=5`

- `newApplications` là số đơn còn ở trạng thái APPLIED. Đây là số hồ sơ cần xem hiện tại, kể cả đơn của đợt đã đóng nhưng còn được xử lý.
- `recentApplications[]` là một số hồ sơ mới nhất: applicationId, postId, postTitle, recruitmentRound, candidateName, appliedAt, status.
- `upcomingInterviews` đếm lịch có thời gian bắt đầu từ hiện tại trở đi, trạng thái SCHEDULED, CONFIRMED hoặc RESCHEDULE_REQUESTED.
- `nextInterviews[]` gồm interviewId, applicationId, postId, postTitle, candidateName, recruitmentRound, interviewRoundNo, scheduledAt, endsAt, status. **recruitmentRound là đợt tuyển của bài; interviewRoundNo là vòng phỏng vấn của đơn.**
- `expiringPosts` đếm tin đang nhận hồ sơ và sẽ hết hạn trong 7 ngày tiếp theo. Thời hạn là mốc sớm hơn giữa expireDate và paidUntil nếu có. Tin bị ẩn, chưa đến ngày đăng hoặc đã đủ người không được tính.
- `soonExpiringPosts[]` gồm postId, title, recruitmentRound, expiresAt.
- Số đếm là tổng chính xác; previewLimit chỉ giới hạn mỗi danh sách xem trước, từ 1 đến 20. FE tính thời gian còn lại từ expiresAt và generatedAt.

**Bấm để xử lý**

- Thẻ hồ sơ mới: mở danh sách hồ sơ với `POST /employer/applications/search`, body `{"statuses":["APPLIED"],"page":0,"size":20}`. Bỏ lọc ngày và bỏ lọc đợt để vẫn thấy các hồ sơ đang cần xem ở đợt cũ.
- Một hồ sơ: mở bằng applicationId qua `GET /employer/applications/{id}`.
- Một buổi phỏng vấn: mở chi tiết qua `GET /employer/interviews/{interviewId}`. Danh sách lịch dùng `POST /employer/interviews/search` hiện có. API dashboard không tạo phòng gọi.
- Một tin sắp hết hạn: mở chi tiết tin qua `GET /employer/posts/{postId}`.

## 2. Hồ sơ nhận được theo thời gian

`GET /employer/dashboard/applications?from=2026-10-01&to=2026-10-31&groupBy=DAY`

from/to là ngày YYYY-MM-DD, tính đủ cả hai ngày theo Asia/Ho_Chi_Minh. Bỏ cả hai để dùng 30 ngày gần nhất. Khoảng tối đa 366 ngày và không kết thúc sau hôm nay. groupBy là DAY hoặc MONTH.

Các bộ lọc thêm:

- Bỏ postId và recruitmentRound: tất cả bài và đợt của doanh nghiệp.
- Chọn `postId=42`: tất cả đợt của bài 42.
- Chọn `postId=42&recruitmentRound=2`: riêng đợt 2 của bài 42.
- Khi đổi bài, FE xóa lựa chọn đợt cũ. Danh sách đợt lấy từ `GET /employer/posts/{postId}/recruitment-rounds`.
- recruitmentRound phải >=1 và phải có postId. Bài không thuộc doanh nghiệp hoặc đợt không tồn tại trả 404.

Response data:

```json
{
  "generatedAt": "2026-11-09T03:00:00Z",
  "companyId": 3,
  "postId": 42,
  "recruitmentRound": 2,
  "period": {
    "from": "2026-10-01", "to": "2026-10-31",
    "zoneId": "Asia/Ho_Chi_Minh", "groupBy": "DAY",
    "fromInclusive": "2026-09-30T17:00:00Z",
    "toExclusive": "2026-10-31T17:00:00Z"
  },
  "total": 5,
  "series": [
    {"bucketStart":"2026-10-01","bucketEndExclusive":"2026-10-02","count":0}
  ]
}
```

Ví dụ rút gọn series. Thực tế trả đủ các ngày/tháng, có số 0 khi không phát sinh. Tổng các count luôn bằng total. Đếm theo thời điểm nộp đơn, bao gồm đơn đã rút/từ chối; một người nộp ở hai đợt được tính hai lượt. Không hiển thị total thành “số người”.

## 3. Hiệu quả từng tin và đợt

`GET /employer/dashboard/posts?page=0&size=20`

data là PageResponse: items, page, size, totalItems, totalPages, first, last. page bắt đầu từ 0; size từ 1 đến 100. Tin sửa gần đây được xếp trước, id giảm dần khi trùng thời điểm.

Mỗi items[] gồm:

- postId, title và postStatus hiện tại của bài.
- round có cấu trúc giống RecruitmentRoundResponse đang dùng: number, positions, openedAt, closedAt, closeReason, legacy, current. null khi tin chưa có đợt tuyển, ví dụ bản nháp chưa đăng.
- applications là số đơn của **cả đợt** đang xem.
- hired là số đơn có trạng thái HIRED của đợt đó.
- remainingPositions = max(0, chỉ tiêu đợt − hired).
- acceptingApplications cho biết đợt đang nhận hồ sơ theo trạng thái bài, thời hạn, xác minh, quyết định ẩn tin và chỉ tiêu. Điều kiện riêng của từng ứng viên vẫn dùng API apply-eligibility hiện có.
- expiresAt là thời hạn hiệu lực của đợt hiện tại. Khi xem đợt cũ, expiresAt=null; lấy closedAt của đợt để hiển thị ngày đóng. Thông tin lịch sử legacy có thể thiếu openedAt/closedAt.

Ví dụ một dòng: **Thiết kế đồ họa · Đợt 2 · 5 hồ sơ · Đã tuyển 1/2 người · Đang nhận hồ sơ**.

Bảng mặc định hiện đợt mới nhất của mỗi bài. Khi mở chi tiết một bài để chọn đợt cũ, gọi cùng API với `?postId=42&recruitmentRound=1&page=0&size=20`. postStatus/title vẫn là thông tin hiện tại của bài. Hiển thị tình trạng đợt bằng closedAt/closeReason/current/acceptingApplications. closeReason có thể là FILLED, MANUAL, EXPIRED.

Ví dụ: cả đợt 2 đã có 5 hồ sơ, tuần này nhận 2 hồ sơ. Bảng ghi 5; chart lọc tuần này ghi 2. Cả hai số đều đúng.

Lượt xem giữ ở màn chi tiết bài qua API hiện có `GET /employer/posts/{postId}/stats`. Dữ liệu lượt xem hiện lưu theo bài và ngày; không gán số lượt xem toàn bài vào một đợt để tính tỷ lệ chuyển đổi của đợt đó.

## 4. Gói dịch vụ

Dùng `GET /employer/subscription`. Hiển thị planName, endsAt, cycleEnd, posts, featured, interviewMinutes. Mỗi hạn mức có limit, used, remaining và reserved khi có.

- limit=null là không giới hạn; remaining có thể bị lược khỏi JSON. Hiển thị “Không giới hạn”.
- reserved là số phút đang được giữ cho các cuộc gọi; remaining đã trừ cả used và reserved, FE không trừ lần nữa.
- cycleEnd là lúc cấp lại hạn mức, endsAt là lúc gói hết hiệu lực.
- Có thể hiện gói miễn phí khi công ty chưa có gói trả phí.

## Swagger và Bruno

Ba API dashboard có schema và tham số trong Swagger `/v3/api-docs`, nhóm `[Employer] [Dashboard] APIs`. Bruno đặt tại `Employer - Dashboard`. Gói dịch vụ dùng request `Employer - Subscription/Get Current Subscription`. Các request đọc dùng token EMPLOYER của tài khoản cần xem. Dashboard tự xác định công ty và tài khoản đăng nhập.
