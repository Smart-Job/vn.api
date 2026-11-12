# Đánh giá CV bằng AI — hướng dẫn ghép FE job seeker

Tài liệu này dành cho màn **Đơn ứng tuyển của tôi** và **Chi tiết đơn** phía job seeker (JS). Backend chấm bản CV đã nộp theo tin tuyển dụng sau khi ứng tuyển hoặc đổi CV trong đơn. JS và employer đọc cùng một kết quả đã lưu; FE không cần gọi AI trực tiếp.

Tất cả endpoint dưới đây có tiền tố `/api/v1`, yêu cầu `Authorization: Bearer <jobSeekerAccessToken>` và role `JOB_SEEKER`. Backend chỉ trả đơn thuộc tài khoản đang đăng nhập.

## 1. Luồng FE

```text
Nộp đơn / đổi CV đã nộp
  → backend lưu snapshot CV và xếp lượt chấm AI
  → PENDING → COMPLETED / FAILED / UNAVAILABLE

Trang danh sách đơn
  → POST /applications/search
  → hiện trạng thái chấm, điểm và nhận xét tổng quan

Trang chi tiết đơn
  → GET /applications/{applicationId}
  → hiện thêm reviews cho từng mục CV
  → GET /applications/{applicationId}/resume nếu cần đặt nhận xét cạnh CV đã nộp
```

Response của thao tác nộp/đổi CV có thể chưa có `aiAssessment` vì lượt chấm được xếp khi giao dịch lưu đơn hoàn tất. Sau đó FE tải lại danh sách hoặc chi tiết. Không dùng API employer với token JS.

## 2. Danh sách đơn của tôi

```http
POST /api/v1/applications/search
Authorization: Bearer <jobSeekerAccessToken>
Content-Type: application/json

{"page":0,"size":20}
```

Request có thể thêm `statuses`, `keyword`, `appliedFrom`, `appliedTo`, `postId` và `recruitmentRound` theo [API ứng tuyển](application-api.md). `page` bắt đầu từ `0`; `size` mặc định `20`, tối đa `100`. FE không cần gửi `candidateId`; backend luôn lấy id người đăng nhập.

Response là `ApiResponse<PageResponse<ApplicationResponse>>`. Ví dụ rút gọn cho phần AI:

```json
{
  "success": true,
  "statusCode": 200,
  "data": {
    "items": [
      {
        "id": 31,
        "postId": 9,
        "postTitle": "Backend Java Developer",
        "status": "APPLIED",
        "aiAssessment": {
          "status": "COMPLETED",
          "score": 82,
          "note": "Kinh nghiệm Java/Spring phù hợp; CV chưa thể hiện AWS.",
          "scoredAt": "2026-11-05T08:00:00Z"
        }
      }
    ],
    "page": 0,
    "size": 20,
    "totalItems": 1,
    "totalPages": 1,
    "first": true,
    "last": true
  }
}
```

`status` ở cấp đơn (`APPLIED`, `REVIEWING`...) là tiến trình tuyển dụng. `aiAssessment.status` là tiến trình **chấm CV**, độc lập với trạng thái đơn. Danh sách không trả `reviews` để giữ response nhỏ.

## 3. Chi tiết đơn và nhận xét từng mục

```http
GET /api/v1/applications/31
Authorization: Bearer <jobSeekerAccessToken>
```

Khi chấm xong, `data.aiAssessment` có thêm `reviews`:

```json
{
  "data": {
    "id": 31,
    "status": "APPLIED",
    "aiAssessment": {
      "status": "COMPLETED",
      "score": 82,
      "note": "Kinh nghiệm Java/Spring phù hợp; CV chưa thể hiện AWS.",
      "scoredAt": "2026-11-05T08:00:00Z",
      "reviews": [
        {
          "key": "skills:0",
          "section": "SKILL",
          "title": "Java",
          "score": 90,
          "strengths": "Java phù hợp yêu cầu chính của tin tuyển dụng.",
          "gaps": "Mục này chưa thể hiện mức độ thành thạo.",
          "suggestion": "Bổ sung phiên bản Java và ví dụ dự án đã áp dụng."
        }
      ]
    }
  }
}
```

Đây là response rút gọn; `ApplicationResponse` còn thông tin đơn, công ty, trạng thái và lịch sử. `GET /applications/{id}` không đánh dấu employer đã xem đơn. Đơn không thuộc JS đăng nhập trả `404 APPLICATION_NOT_FOUND`.

## 4. Trạng thái và cách hiển thị

| `aiAssessment` | Gợi ý FE hiển thị |
| --- | --- |
| Vắng mặt | “Chưa có đánh giá AI”. Thường là đơn cũ chưa có lượt chấm; không polling liên tục. |
| `PENDING` | “Đang đánh giá CV”. Ẩn điểm và nhận xét khi chưa có. |
| `COMPLETED` | Hiện `score` dạng `82/100`, `note`; ở chi tiết hiện các `reviews`. |
| `UNAVAILABLE` | “Tạm chưa có đánh giá AI”. |
| `FAILED` | “Không thể đánh giá CV”. Đơn ứng tuyển vẫn hợp lệ. |

`score`, `note`, `scoredAt` và `reviews` có thể vắng mặt. FE kiểm tra `aiAssessment?.status` trước khi đọc các trường này. `FAILED` và `UNAVAILABLE` hiện chưa có API chấm lại. Điểm AI chỉ để tham khảo; backend không tự từ chối hoặc chuyển trạng thái đơn dựa trên điểm.

Không có SSE riêng cho kết quả chấm. Khi màn danh sách/chi tiết đang mở và có đơn `PENDING`, FE có thể tải lại sau khoảng 5–10 giây; dừng khi không còn `PENDING` hoặc người dùng rời màn. CV dài có thể cần nhiều lượt AI nên không đặt giới hạn polling quá ngắn.

Khi JS đổi CV đã nộp, đánh giá cũ được xóa và chấm lại từ `PENDING`. Sau thao tác đổi CV, FE tải lại đánh giá và snapshot CV; không ghép `reviews` cũ vào CV mới.

## 5. Ghép nhận xét với bản CV đã nộp

```http
GET /api/v1/applications/31/resume
Authorization: Bearer <jobSeekerAccessToken>
```

Endpoint này trả snapshot CV trong đơn, là bản AI đã chấm. CV gốc của JS có thể đã thay đổi sau khi nộp; không dùng `GET /resumes/{resumeId}` để ghép `reviews`.

`reviews[].key` dùng chỉ số mảng bắt đầu từ `0` trong snapshot:

| `key` | Vị trí trong response `/resume` |
| --- | --- |
| `profile:headline` | `profile.headline` |
| `profile:summary` | `profile.summary` |
| `skills:0` | `skills[0]` |
| `experiences:0` | `experiences[0]` |
| `educations:0` | `educations[0]` |
| `projects:0` | `projects[0]` |
| `certificates:0` | `certificates[0]` |
| `languages:0` | `languages[0]` |
| `links:0` | `links[0]` |
| `sectionItems:0:1` | `sectionItems[0].items[1]` |

`section` có thể là `PROFILE`, `SKILL`, `EXPERIENCE`, `EDUCATION`, `PROJECT`, `CERTIFICATE`, `LANGUAGE`, `LINK` hoặc `sectionCode` của nhóm CV bổ sung. Nếu FE chỉ hiển thị HTML hoặc sắp xếp lại nội dung CV, có thể nhóm nhận xét trong panel riêng theo `section` và `title`; không tính lại `key` theo thứ tự mới.

## 6. Kiểu dữ liệu gợi ý

```ts
type AiStatus = 'PENDING' | 'COMPLETED' | 'UNAVAILABLE' | 'FAILED';

interface CvReview {
  key: string;
  section: string;
  title: string;
  score: number;
  strengths: string;
  gaps: string;
  suggestion: string;
}

interface AiAssessment {
  status: AiStatus;
  score?: number;
  note?: string;
  scoredAt?: string;
  reviews?: CvReview[]; // chỉ có ở API chi tiết khi đã chấm xong
}

interface ApplicationWithAi {
  id: number;
  postId: number;
  status: string; // trạng thái tuyển dụng, không phải AiStatus
  aiAssessment?: AiAssessment;
}
```

Kết quả AI lưu trước lần cập nhật này có thể có `suggestion` viết theo góc nhìn nhà tuyển dụng, ví dụ “Hỏi ứng viên…”. FE có thể hiển thị nguyên văn dưới nhãn **Điểm cần làm rõ**. Lượt chấm mới yêu cầu gợi ý để JS cải thiện CV hoặc chuẩn bị phỏng vấn.

Tham khảo thêm: [API ứng tuyển](application-api.md), [API CV](resume-api.md), [hướng dẫn FE employer](application-ai-fe-integration.md).
