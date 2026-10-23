# Smart Job Backend

Backend API cho hệ thống Smart Job, xây dựng bằng Spring Boot, PostgreSQL, Liquibase, Spring Data JPA, Hibernate Validation và Swagger/OpenAPI.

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

## Role & Permission

Khi app khởi động, hệ thống sẽ seed danh sách quyền mặc định vào bảng `permissions`.
Nếu bật `ADMIN_SEED_ENABLED=true`, tài khoản admin mặc định sẽ được tạo và tự gán vai trò `Super Admin`.

Endpoint quản trị:

```text
GET    /api/v1/admin/permissions
GET    /api/v1/admin/permissions/{id}

GET    /api/v1/admin/roles
GET    /api/v1/admin/roles/{id}
POST   /api/v1/admin/roles
PUT    /api/v1/admin/roles/{id}
DELETE /api/v1/admin/roles/{id}

GET    /api/v1/admin/users
GET    /api/v1/admin/users/{userId}
GET    /api/v1/admin/users/{userId}/overview
GET    /api/v1/admin/users/{userId}/resumes
GET    /api/v1/admin/users/{userId}/resumes/{resumeId}
POST   /api/v1/admin/roles/{roleId}/permissions
DELETE /api/v1/admin/roles/{roleId}/permissions

POST   /api/v1/admin/users/{userId}/roles
DELETE /api/v1/admin/users/{userId}/roles/{roleId}

GET    /api/v1/admin/companies
GET    /api/v1/admin/companies/{companyId}
GET    /api/v1/admin/companies/{companyId}/overview

POST   /api/v1/admin/posts/search
GET    /api/v1/admin/posts/{id}

POST   /api/v1/admin/applications/search
GET    /api/v1/admin/applications/{id}
GET    /api/v1/admin/applications/{id}/resume
GET    /api/v1/admin/applications/{id}/histories
GET    /api/v1/admin/applications/{id}/notes
```

Controller sẽ check quyền bằng `@PreAuthorize("hasAuthority('permission_name')")`, ví dụ:

```java
@PreAuthorize("hasAuthority('role_read')")
```

Admin map dữ liệu người dùng:

```text
User detail -> /api/v1/admin/users/{userId}
User overview -> /api/v1/admin/users/{userId}/overview
User resumes -> /api/v1/admin/users/{userId}/resumes
Company overview -> /api/v1/admin/companies/{companyId}/overview
Employer posts -> /api/v1/admin/posts/search với employerId hoặc companyId
Candidate applications -> /api/v1/admin/applications/search với candidateId
Employer/company applications -> /api/v1/admin/applications/search với employerId hoặc companyId
Application detail/CV/history/notes -> /api/v1/admin/applications/{id}/...
```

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
