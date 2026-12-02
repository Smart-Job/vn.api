# Smart Job Backend

Backend API cho hệ thống Smart Job, xây dựng bằng Spring Boot, PostgreSQL, Liquibase, Spring Data JPA, Hibernate Validation và Swagger/OpenAPI.

Dữ liệu demo đa tài khoản cho database cách ly: [hướng dẫn seed showcase](docs/showcase-seed.md).

## Yêu cầu môi trường

- Java 21
- Maven
- PostgreSQL
- IntelliJ IDEA

## Cấu hình database

Tạo database PostgreSQL:

```sql
CREATE DATABASE smart_job;
```

Thông tin local đang dùng:

```text
host: localhost
port: 5432
database: smart_job
username: postgres
password: 123456
```

## Cấu hình `.env`

Tạo file `.env` ở thư mục root của project, cùng cấp với `pom.xml`.

Có thể copy từ `.env.example`:

```powershell
copy .env.example .env
```

Nội dung `.env` local:

```env
SERVER_PORT=8080

DB_HOST=localhost
DB_PORT=5432
DB_NAME=smart_job
DB_USERNAME=postgres
DB_PASSWORD=123456

JPA_SHOW_SQL=false

JWT_SECRET=smart-job-local-development-secret-key-must-be-at-least-32-bytes
JWT_ACCESS_TOKEN_EXPIRATION_MS=900000
JWT_REFRESH_TOKEN_EXPIRATION_MS=604800000

ADMIN_SEED_ENABLED=true
ADMIN_EMAIL=admin@smartjob.local
ADMIN_PASSWORD=admin123456
ADMIN_FULL_NAME=Smart Job Admin

MAIL_ENABLED=false
MAIL_FROM=noreply@smartjob.local
MAIL_FROM_NAME=Smart Job
MAIL_SUPPORT_EMAIL=support@smartjob.local
MAIL_PLATFORM_NAME=Smart Job
EMAIL_VERIFICATION_URL=http://localhost:8081/api/v1/auth/verify-email
EMAIL_VERIFICATION_EXPIRATION_MS=900000

MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=
MAIL_PASSWORD=
MAIL_SMTP_AUTH=true
MAIL_SMTP_STARTTLS_ENABLE=true
```

File `.env` chỉ dùng cho máy local và không đẩy lên Git.

## Chạy project bằng IntelliJ IDEA

1. Mở project bằng IntelliJ IDEA.
2. Chờ IntelliJ load Maven dependencies từ `pom.xml`.
3. Mở file `src/main/java/org/backend/SmartJobApplication.java`.
4. Bấm nút Run ở hàm `main`, hoặc tạo Run Configuration:
   - Main class: `org.backend.SmartJobApplication`
   - JDK: Java 21
   - Working directory: thư mục root project
5. Chạy application.

Spring Boot đã được cấu hình để tự đọc file `.env` qua:

```yaml
spring:
  config:
    import: optional:file:.env[.properties]
```

## Kiểm tra sau khi chạy

Health check:

```text
http://localhost:8080/actuator/health
```

Swagger UI:

```text
http://localhost:8080/swagger-ui.html
```

## Auth endpoints

Public:

```text
POST /api/v1/auth/register
POST /api/v1/auth/login
POST /api/v1/auth/admin/login
POST /api/v1/auth/refresh-token
GET  /api/v1/auth/verify-email?token=<token>
```

Protected:

```text
GET  /api/v1/auth/me
POST /api/v1/auth/logout
POST /api/v1/auth/change-password
```

Khi gọi protected API, gửi header:

```text
Authorization: Bearer <accessToken>
```

## Email Verification

Khi đăng ký tài khoản mới, hệ thống sẽ tạo email verification token và gửi link xác thực email.
Token xác thực email hết hạn sau 15 phút.

Khi `MAIL_ENABLED=false`, hệ thống không gửi email thật mà log nội dung email ra console để test local.
Copy token trong link verify rồi gọi:

```text
GET /api/v1/auth/verify-email?token=<token>
```

User chưa xác thực email sẽ không đăng nhập được.

Template email được lưu trong database tại bảng:

```text
email_templates
```

Khi app khởi động, hệ thống tự seed template mặc định `EMAIL_VERIFICATION` nếu chưa tồn tại.

## Phạm vi BE Admin

Admin kiểm tra actor `ADMIN` ở biên HTTP và permission tại từng action. Role/permission và các bảng nối hiện có vẫn được giữ cho phân quyền; không có API quản lý role động trong phạm vi Admin hiện tại.

Đã gỡ 21 API ngoài phạm vi: đọc đơn ứng tuyển/CV cá nhân, quản lý role/permission và gán role, sửa hộ tên tài khoản/hồ sơ công ty, xác thực email thủ công. API của ứng viên và Employer giữ nguyên. Các collection hoặc FE gọi API Admin cũ cần được cập nhật.

Các nhóm API Admin còn lại:

- `/api/v1/admin/users`: tìm kiếm, chi tiết, overview, khóa/mở và lịch sử trạng thái.
- `/api/v1/admin/companies`: tìm kiếm, chi tiết, overview, thu hồi xác minh và lịch sử.
- `/api/v1/admin/company-verification-requests`: hồ sơ, duyệt/từ chối và lịch sử xác minh.
- `/api/v1/admin/posts`: tìm kiếm, chi tiết, kiểm duyệt và lịch sử tin.
- `/api/v1/admin/lookups`: danh mục được giao cho Admin quản lý.
- `/api/v1/admin/resume-templates`: mẫu CV dùng chung.
- `/api/v1/admin/audit-logs`: nhật ký quản trị.
- `/api/v1/admin/dashboard`: thống kê tổng hợp tài khoản, công ty, tin và ứng tuyển.

Hợp đồng request/response: [admin-api-contract.json](docs/admin-api-contract.json).
Phạm vi thay đổi và ảnh hưởng tích hợp: [BE-ADMIN-SCOPE-STEP-2.md](docs/BE-ADMIN-SCOPE-STEP-2.md).
Thu gọn dữ liệu chỉ trong Admin và các mục cần phối hợp được để lại: [BE-ADMIN-STEP-3-ADMIN-ONLY.md](docs/BE-ADMIN-STEP-3-ADMIN-ONLY.md).

Không có migration hoặc cấp/gỡ quyền DB trong bước thu gọn API. `APP_ADMIN_SUPER_ROLE_ID` tiếp tục nhận diện vai trò đã được kiểm chứng; quyền phục hồi bắt buộc chỉ còn `internal_user_read` và `internal_user_status_update`. Cấu hình này không thay thế permission riêng của từng action và không tự cấp quyền mới.

## Query cache

Ứng dụng dùng Redis chung cho Spring Cache. TTL được cấu hình trong `app.cache.ttl.per-cache-seconds`:

| Dữ liệu | TTL | Evict khi ghi |
| --- | ---: | --- |
| Lookup theo loại và ngôn ngữ | 1 giờ | Hết TTL (không có API sửa lookup) |
| Danh sách tỉnh / phường theo tỉnh | 24 giờ | Hết TTL (dữ liệu hành chính chỉ được seed) |
| Tìm kiếm / chi tiết tin công khai | 20 / 30 giây | Tạo, sửa, đổi trạng thái, xóa tin; sửa hồ sơ hoặc trạng thái xác minh công ty |
| Tìm kiếm / chi tiết mẫu CV công khai | 5 phút | Tạo, sửa, bật/tắt mẫu CV |

Evict được thực hiện sau khi transaction commit. Khóa cache tin tuyển dụng có bộ lọc, phân trang, ngôn ngữ và origin của request; khóa mẫu CV có origin vì URL ảnh có thể phụ thuộc host. API dữ liệu riêng của ứng viên, nhà tuyển dụng và quản trị không được cache. Cache value dùng JDK serialization; khi đổi DTO không tương thích, tăng `CACHE_REDIS_KEY_PREFIX` để tránh đọc entry cũ.

Thiết lập `CACHE_REDIS_HOST`, `CACHE_REDIS_PORT`, `CACHE_REDIS_PASSWORD`, `CACHE_REDIS_SSL` theo Redis dùng chung giữa các instance. Redis chỉ là lớp tăng tốc: kết nối hoặc serialize lỗi sẽ log cảnh báo và query DB; timeout kết nối mặc định 500 ms, timeout lệnh 1 giây. Nếu Redis không sẵn sàng, nên theo dõi tải DB cho đến khi khôi phục cache.
