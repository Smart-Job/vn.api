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
