# Bộ lọc thời gian cho API danh sách

Các khoảng mới dùng `Instant` ISO-8601 có múi giờ, ví dụ `2026-11-01T00:00:00+07:00`. `*From` bao gồm đầu mút, `*To` loại trừ đầu mút. Có thể chỉ gửi một đầu mút. Nếu gửi cả hai, `From` phải trước `To`; khoảng sai trả HTTP 400. Bộ lọc được áp dụng trong truy vấn **trước phân trang**, nên `totalItems`/`totalElements` phản ánh đúng kết quả.

## Body JSON của API POST

| API | Khoảng mới | Trường được lọc | Bộ lọc khác |
| --- | --- | --- | --- |
| `POST /api/v1/posts/search`, `/api/v1/posts/featured/search` | `createdFrom`, `createdTo`; `postedFrom`, `postedTo` | Thời điểm tạo; thời điểm đăng (`activeDate`, dùng `createdAt` nếu trống) | `postedWithinDays`, vị trí, địa điểm, lương, kỹ năng, loại việc... |
| `POST /api/v1/employer/posts/search`, `/api/v1/admin/posts/search` | `createdFrom`, `createdTo` | Thời điểm tạo tin | Trạng thái, công ty, từ khóa; admin còn có trạng thái kiểm duyệt |
| `POST /api/v1/applications/search`, `/api/v1/employer/applications/search` | `createdFrom`, `createdTo` | Thời điểm nộp đơn (`createdAt`) | `appliedFrom`, `appliedTo` đã có; trạng thái, tin, từ khóa... |
| `POST /api/v1/interviews/search`, `/api/v1/employer/interviews/search` | `createdFrom`, `createdTo` | Thời điểm tạo lịch | `from`, `to` đã có để lọc **thời điểm diễn ra** (`scheduledAt`) |
| `POST /api/v1/resumes/search` | `createdFrom`, `createdTo` | Thời điểm tạo CV | `resumeSource`: `BUILDER` hoặc `UPLOADED`; từ khóa, mẫu, CV chính |
| `POST /api/v1/resume-templates/search`, `/api/v1/admin/resume-templates/search` | `createdFrom`, `createdTo` | Thời điểm tạo mẫu | Từ khóa; admin có `active` |
| `POST /api/v1/notifications/search`, `/api/v1/agent/conversations/search` | `createdFrom`, `createdTo` | Thời điểm tạo | Các bộ lọc hiện có |
| `POST /api/v1/employer/payments/orders/search`, `/api/v1/admin/payments/orders/search` | `createdFrom`, `createdTo` | Thời điểm tạo đơn | `from`, `to` đã có trên cùng trường; trạng thái, cổng thanh toán... |
| `POST /api/v1/admin/subscriptions/search`, `/api/v1/admin/payments/call-billings/search` | `createdFrom`, `createdTo` | Thời điểm tạo | Các bộ lọc hiện có |

Ví dụ:

```json
{
  "page": 0,
  "size": 20,
  "createdFrom": "2026-11-01T00:00:00+07:00",
  "createdTo": "2026-11-09T00:00:00+07:00",
  "resumeSource": "UPLOADED"
}
```

## Query string của API GET

| API | Khoảng | Trường được lọc |
| --- | --- | --- |
| `GET /api/v1/companies/search`, `/api/v1/admin/companies` | `createdFrom`, `createdTo` | Thời điểm tạo công ty |
| `GET /api/v1/companies/{id}/posts` | `createdFrom`, `createdTo`; `postedFrom`, `postedTo` | Thời điểm tạo và thời điểm đăng tin |
| `GET /api/v1/admin/company-verification-requests` | `submittedFrom`, `submittedTo` | Thời điểm nộp hồ sơ |
| `GET /api/v1/admin/posts/moderation-queue`, `/api/v1/admin/lookups` | `createdFrom`, `createdTo` | Thời điểm tạo |
| `GET /api/v1/admin/posts/{id}/moderation-histories` | `occurredFrom`, `occurredTo` | Thời điểm ghi lịch sử |
| `GET /api/v1/employer/subscription/history` | `createdFrom`, `createdTo` | Thời điểm tạo đăng ký |
| `GET /api/v1/support/conversations`, `/api/v1/admin/support/conversations` | `activityFrom`, `activityTo` | Hoạt động cuối (`lastActivityAt`) |
| `GET /api/v1/employer/applications/posts/{postId}` | `appliedFrom`, `appliedTo` | Thời điểm nộp đơn; nhận thêm `statuses`, `keyword` |

Các API `GET /api/v1/admin/users` đã hỗ trợ `createdFrom`/`createdTo`, `lastLoginFrom`/`lastLoginTo`; `GET /api/v1/admin/audit-logs` đã hỗ trợ `from`/`to`. Các khoảng cũ `appliedFrom`/`appliedTo`, `from`/`to` của phỏng vấn và audit log vẫn giữ quy tắc đầu mút cũ (bao gồm cả hai đầu mút). Danh mục tĩnh như `resume-sections`, loại lookup, gói cước và danh sách địa chỉ không có thời điểm tạo cho từng lựa chọn nên không nhận bộ lọc thời gian.
