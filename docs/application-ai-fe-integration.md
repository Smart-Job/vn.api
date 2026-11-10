# Chấm CV bằng AI — hướng dẫn ghép FE nhà tuyển dụng

Áp dụng cho web **nhà tuyển dụng**. Tất cả endpoint dưới đây có tiền tố `/api/v1`, yêu cầu `Authorization: Bearer <employerAccessToken>` và role `EMPLOYER`. Backend chỉ trả đơn thuộc bài đăng của employer đang đăng nhập.

## 1. Luồng FE cần triển khai

```text
Ứng viên nộp đơn → backend lưu đơn và bản CV đã nộp
                 → AI chấm nền: PENDING → COMPLETED / FAILED / UNAVAILABLE

Employer mở danh sách đơn của bài đăng
  → GET /employer/applications/posts/{postId}?page=0&size=20
  → hiện điểm + nhận xét tổng quan trên mỗi dòng
  → nếu PENDING, tải lại danh sách sau một khoảng ngắn

Employer mở một đơn
  → GET /employer/applications/{applicationId}
  → hiện aiAssessment.reviews: nhận xét cho từng mục CV
  → GET /employer/applications/{applicationId}/resume nếu cần hiển thị CV đã nộp
```

FE không gọi dịch vụ AI trực tiếp. Việc chấm tự bắt đầu khi ứng viên nộp đơn hoặc đổi CV đã nộp. Sau `POST /posts/{postId}/applications`, response ứng viên có thể chưa chứa trạng thái chấm vì việc này chạy sau khi đơn được lưu.

## 2. Danh sách đơn theo bài đăng

```http
GET /api/v1/employer/applications/posts/9?page=0&size=20
Authorization: Bearer <employerAccessToken>
```

`page` bắt đầu từ `0`; `size` mặc định `20`, tối đa `100`. Response là `ApiResponse<PageResponse<ApplicationResponse>>`:

```json
{
  "success": true,
  "statusCode": 200,
  "message": "Lấy danh sách đơn ứng tuyển thành công",
  "data": {
    "items": [
      {
        "id": 31,
        "postId": 9,
        "postTitle": "Backend Java Developer",
        "status": "APPLIED",
        "fullName": "Nguyễn Văn A",
        "viewed": false,
        "aiAssessment": {
          "status": "COMPLETED",
          "score": 82,
          "note": "Kinh nghiệm Java/Spring phù hợp; CV chưa thể hiện AWS và kết quả định lượng.",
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

Ví dụ chỉ liệt kê các trường FE cần cho phần AI; `ApplicationResponse` còn các trường khác. `status` ở cấp đơn (`APPLIED`, `REVIEWING`...) là trạng thái tuyển dụng. `aiAssessment.status` là trạng thái **chấm AI**, độc lập với trạng thái đơn.

Nếu cần lọc thêm theo trạng thái đơn, từ khóa hoặc ngày nộp, dùng API hiện có:

```http
POST /api/v1/employer/applications/search
Authorization: Bearer <employerAccessToken>
Content-Type: application/json

{
  "postId": 9,
  "statuses": ["APPLIED", "REVIEWING"],
  "keyword": "nguyen",
  "page": 0,
  "size": 20
}
```

Response và trường `aiAssessment` giống API GET theo bài đăng. Backend tự giới hạn theo employer đăng nhập; FE không cần gửi `employerId`. Hiện chưa có filter hoặc sort theo điểm AI ở backend.

## 3. Trạng thái chấm và cách hiển thị

| `aiAssessment` | FE hiển thị |
| --- | --- |
| Không có | Đơn cũ chưa có dữ liệu chấm: hiện “Chưa có đánh giá AI”; không tự polling liên tục. |
| `status = PENDING` | Hiện “Đang đánh giá CV”; chưa hiện điểm hoặc nhận xét. |
| `status = COMPLETED` | Hiện `score` dạng `82/100` và `note`. |
| `status = UNAVAILABLE` | Hiện “Tạm chưa có đánh giá AI”; cấu hình AI đang tắt hoặc chưa đủ. |
| `status = FAILED` | Hiện “Không thể đánh giá CV”; vẫn cho employer xem CV thủ công. |

Các trường `score`, `note`, `scoredAt`, `reviews` **có thể không xuất hiện** khi giá trị chưa có. Đọc bằng optional chaining hoặc kiểm tra `status` trước. Điểm và nhận xét chỉ là gợi ý; backend không tự chuyển trạng thái hay từ chối đơn theo điểm.

Không có sự kiện SSE riêng cho việc AI chấm xong. Khi màn hình danh sách/chi tiết đang mở và có `PENDING`, FE có thể tải lại sau khoảng 5–10 giây; dừng polling khi trạng thái khác `PENDING` hoặc người dùng rời màn hình. Backend giới hạn thời gian mỗi lượt AI, giới hạn tổng thời gian chấm và tự nhặt lại các lượt `PENDING` bị bỏ dở sau khi API khởi động lại; CV dài vẫn có thể cần nhiều lượt AI. `FAILED` và `UNAVAILABLE` hiện chưa có API chấm lại.

## 4. Chi tiết đơn và nhận xét từng mục CV

```http
GET /api/v1/employer/applications/31
Authorization: Bearer <employerAccessToken>
```

Khi `data.aiAssessment.status = COMPLETED`, response chi tiết có thêm `data.aiAssessment.reviews`:

```json
{
  "data": {
    "id": 31,
    "status": "REVIEWING",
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
          "strengths": "Java là kỹ năng chính mà bài đăng yêu cầu.",
          "gaps": "Riêng mục kỹ năng này chưa thể hiện mức độ thành thạo hoặc phiên bản Java.",
          "suggestion": "Hỏi ứng viên về phiên bản Java và tính năng đã dùng trong dự án."
        },
        {
          "key": "experiences:0",
          "section": "EXPERIENCE",
          "title": "Backend Developer — Công ty A",
          "score": 84,
          "strengths": "Có kinh nghiệm xây API bằng Spring Boot, phù hợp công việc backend.",
          "gaps": "Chưa thấy thông tin về triển khai AWS hoặc lưu lượng hệ thống.",
          "suggestion": "Hỏi về môi trường triển khai và quy mô dự án."
        }
      ]
    }
  }
}
```

Đây cũng là ví dụ rút gọn; response thật còn các trường đơn ứng tuyển khác. Danh sách đơn **không** kèm `reviews` để tránh tải nội dung dài cho cả trang. `GET /employer/applications/{id}` có tác dụng nghiệp vụ: lần đầu employer mở chi tiết, đơn được đánh dấu đã xem và có thể chuyển `APPLIED → REVIEWING`.

Vì vậy, nếu employer chưa chủ động mở đơn, FE nên polling **API danh sách** để chờ điểm AI; đừng gọi API chi tiết chỉ để kiểm tra tiến độ chấm.

Để xem đúng bản CV mà AI đã chấm, gọi:

```http
GET /api/v1/employer/applications/31/resume
Authorization: Bearer <employerAccessToken>
```

API này trả bản CV được chụp lúc nộp, gồm `profile`, `skills`, `experiences`, `educations`, `projects`, `certificates`, `languages`, `links`, `sectionItems` cùng dữ liệu render. CV gốc của ứng viên thay đổi sau đó không thay đổi bản CV trong đơn. Nếu ứng viên đổi CV đã nộp khi đơn còn cho phép, đánh giá cũ được xóa và chấm lại từ `PENDING`.

### Gắn `reviews` vào CV

`key` dùng **chỉ số mảng trong bản CV đã nộp**, bắt đầu từ `0`:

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
| `links:0` | `links[0]` (AI chỉ đọc nhãn, không đọc URL) |
| `sectionItems:0:1` | `sectionItems[0].items[1]` |

`section` cho các mảng chuẩn là `PROFILE`, `SKILL`, `EXPERIENCE`, `EDUCATION`, `PROJECT`, `CERTIFICATE`, `LANGUAGE`, `LINK`. Với `sectionItems`, `section` lấy từ `sectionCode` của nhóm CV, nên FE không nên giới hạn vào một enum cố định.

Nếu FE sắp xếp lại các mảng CV hoặc chỉ hiển thị HTML đã render, hãy dùng `key`/`title` để nhóm các nhận xét trong một panel riêng. Không tính lại chỉ số từ danh sách đã sắp xếp; `key` luôn dựa trên thứ tự của snapshot API.

## 5. Kiểu dữ liệu gợi ý cho TypeScript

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
  scoredAt?: string; // ISO 8601
  reviews?: CvReview[]; // chỉ có ở API chi tiết khi đã chấm xong
}

interface ApplicationWithAi {
  id: number;
  postId: number;
  status: string; // trạng thái đơn, không phải AiStatus
  aiAssessment?: AiAssessment;
}

interface PageResponse<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
  first: boolean;
  last: boolean;
}

interface ApiResponse<T> {
  success: boolean;
  statusCode: number;
  message: string;
  data: T;
}
```

## 6. Phạm vi hiển thị

Job seeker dùng `POST /api/v1/applications/search` để xem trạng thái chấm, điểm và nhận xét tổng quan trên các đơn của mình. Dùng `GET /api/v1/applications/{id}` để xem thêm `reviews` từng mục; `GET /api/v1/applications/{id}/resume` trả đúng bản CV đã nộp để gắn `reviews.key`. Các endpoint này yêu cầu token `JOB_SEEKER` và chỉ đọc đơn của người đăng nhập. Không dùng token ứng viên để gọi các endpoint employer ở trên.

Kết quả AI được lưu chung cho hai phía. `suggestion` trong các kết quả đã chấm trước thay đổi này có thể dùng cách nói hướng tới nhà tuyển dụng (ví dụ “Hỏi ứng viên…”); FE có thể giữ nguyên nội dung dưới nhãn “Điểm cần làm rõ”. Kết quả chấm mới yêu cầu gợi ý mà ứng viên có thể dùng để cải thiện CV hoặc chuẩn bị phỏng vấn.

Tham khảo thêm: [API ứng tuyển](application-api.md), [API CV](resume-api.md), [hướng dẫn FE job seeker](application-ai-job-seeker-fe-integration.md).
