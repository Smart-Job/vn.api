# Admin map với người dùng

Tài liệu này ghi các API backend để admin FE map dữ liệu quanh một user, employer, company hoặc đơn ứng tuyển.

## Quyền

| Quyền | Dùng cho |
| --- | --- |
| `internal_user_read` | Xem danh sách/detail/overview user |
| `internal_user_update` | Sửa thông tin/trạng thái user |
| `internal_user_assign_role`, `internal_user_remove_role` | Gán/gỡ role cho user nội bộ/admin |
| `company_verification_read` | Xem company, overview, verification history |
| `company_verification_review` | Duyệt/sửa trạng thái xác minh company |
| `post_admin_read` | Xem toàn bộ bài tuyển dụng |
| `application_admin_read` | Xem toàn bộ đơn ứng tuyển, CV snapshot, history, note |
| `resume_admin_read` | Xem CV gốc của job seeker trong admin |
| `resume_template_manage` | Quản lý mẫu CV public |

Các quyền được seed khi app khởi động. `Super Admin` được gán toàn bộ permission qua seed admin.

## Map màn admin

| Màn admin | API chính | Ghi chú |
| --- | --- | --- |
| User list/detail | `GET /api/v1/admin/users`, `GET /api/v1/admin/users/{userId}` | Có filter role, active, emailVerified |
| User overview | `GET /api/v1/admin/users/{userId}/overview` | Tổng CV, đơn đã ứng tuyển, bài đăng employer, đơn employer nhận theo status |
| CV gốc của job seeker | `GET /api/v1/admin/users/{userId}/resumes`, `GET /api/v1/admin/users/{userId}/resumes/{resumeId}` | Read-only, trả danh sách và detail CV builder |
| Employer/company detail | `GET /api/v1/admin/companies/{companyId}` | Company có owner user |
| Company overview | `GET /api/v1/admin/companies/{companyId}/overview` | Tổng bài đăng và đơn ứng tuyển của company theo status |
| Bài tuyển dụng của employer | `POST /api/v1/admin/posts/search` | Filter `employerId`, `companyId`, `status`, `keyword` |
| Đơn ứng tuyển của candidate | `POST /api/v1/admin/applications/search` | Filter `candidateId`, `statuses`, thời gian |
| Đơn ứng tuyển nhận bởi employer/company | `POST /api/v1/admin/applications/search` | Filter `employerId` hoặc `companyId` |
| Chi tiết đơn ứng tuyển | `GET /api/v1/admin/applications/{id}` | Read-only, không đổi trạng thái thay NTD |
| CV đã nộp | `GET /api/v1/admin/applications/{id}/resume` | Trả snapshot CV trong đơn, không đọc CV gốc |
| Lịch sử đơn | `GET /api/v1/admin/applications/{id}/histories` | Admin thấy actor, reason, note |
| Ghi chú nội bộ đơn | `GET /api/v1/admin/applications/{id}/notes` | Read-only |

## Chưa làm trong phase này

- Admin dashboard tổng quan toàn hệ thống.
- Admin moderation/sửa trạng thái thay user hoặc employer.
- Chat realtime/socket.
