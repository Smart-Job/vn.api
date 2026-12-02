# Dữ liệu showcase Smart Job

`scripts/seed-showcase.sql` và `scripts/seed-showcase-jobs.sql` tạo dữ liệu hư cấu cho **database demo/cách ly** sau khi Liquibase đã chạy đến migration 0053:

- 6 tài khoản nhà tuyển dụng và 6 công ty đã xác minh, mỗi công ty có logo và ảnh bìa SVG nội bộ.
- 68 tin tuyển dụng đang hiển thị ở 5 thành phố, có vị trí, mức lương, mô tả và thời hạn khác nhau. Script đầu tạo 18 tin; script bổ sung tạo thêm 50 tin theo ngành của từng công ty.
- 24 tài khoản ứng viên, mỗi tài khoản có CV, kinh nghiệm, học vấn và kỹ năng.
- 72 đơn ứng tuyển với trạng thái và lịch sử tương ứng.

Email dùng miền `.invalid` để không thể gửi tới người thật. Tất cả tài khoản showcase dùng cùng mật khẩu **`SmartJobDemo!2026`**. Ví dụ:

| Vai trò | Email |
| --- | --- |
| Nhà tuyển dụng | `employer.maycham@demo.smartjob.invalid` |
| Nhà tuyển dụng | `employer.songxanh@demo.smartjob.invalid` |
| Ứng viên | `candidate.01@demo.smartjob.invalid` |
| Ứng viên | `candidate.24@demo.smartjob.invalid` |

## Chạy

Tạo backup database demo rồi chạy bằng `psql` từ root repo:

```powershell
psql -X -v ON_ERROR_STOP=1 -d smart_job -c "SET smartjob.showcase_seed = 'enabled'" -f scripts/seed-showcase.sql
psql -X -v ON_ERROR_STOP=1 -d smart_job -c "SET smartjob.showcase_jobs = 'enabled'" -f scripts/seed-showcase-jobs.sql
```

Kết nối bằng các tham số `-h`, `-p`, `-U` phù hợp môi trường. `-c` và `-f` phải nằm trong cùng một lệnh `psql`: cờ opt-in chỉ tồn tại trong session đó. Script chạy trong một transaction và có thể chạy lại mà không nhân đôi dữ liệu.

Script ẩn các bản ghi do `scripts/seed-employer-demo.sql` cũ tạo theo đúng `created_by`. Tin demo cũ có ứng tuyển từ tài khoản khác được chuyển sang `CLOSED` và giữ lại trong lịch sử riêng để không làm mất hồ sơ; chúng không còn hiển thị công khai. Script cũng đóng tin do tài khoản `mock.employer@smartjob.local` tạo và ẩn công ty mang tên “SmartJob Demo - DỮ LIỆU THỬ NGHIỆM” khỏi trang public. Script không đổi tài khoản employer thật từng dùng cho seed cũ và dừng nếu một ứng viên hư cấu cũ đã ứng tuyển vào tin khác. Mock payment là tính năng kiểm thử riêng và mặc định tắt.

Với database demo đã rà soát, `scripts/retire-known-mock-data.sql` dọn thêm 5 công ty placeholder/test đã xác định bằng ID và chủ sở hữu. Nó đóng các tin thuộc những công ty đó, chỉ ẩn hẳn tin không có đơn còn hiệu lực, giữ hồ sơ ứng tuyển và vô hiệu hóa tài khoản `mock.employer@smartjob.local`. Chạy thủ công sau khi kiểm tra lại ID trên chính database đó:

```powershell
psql -X -v ON_ERROR_STOP=1 -d smart_job -c "SET smartjob.retire_mock = 'enabled'" -f scripts/retire-known-mock-data.sql
```

Kiểm tra sau khi chạy:

```sql
SELECT role, count(*) FROM users
WHERE created_by = 'showcase-seed:v1' AND NOT is_deleted GROUP BY role;
SELECT count(*) FROM employer_posts
WHERE created_by = 'showcase-seed:v1' AND status = 'ACTIVE' AND NOT is_deleted;
SELECT count(*) FROM applications
WHERE created_by = 'showcase-seed:v1' AND NOT is_deleted;
```

Kết quả mong đợi: 6 employer, 24 job seeker, 68 tin (18 tin gốc và 50 tin bổ sung), 72 đơn. Sau khi seed, gọi API public `/api/v1/posts/search` và `/api/v1/companies/search` để xác nhận dữ liệu được trả về. Logo và ảnh bìa được phục vụ từ `/showcase/` trên backend.

Trên database demo đang chạy, 12 ảnh đã được upload qua File API và URL công ty trỏ tới `/api/v1/files/{id}/download`, nên ảnh hiện được ngay cả trước khi deploy phiên bản backend có các SVG trong repo. Khi seed một database khác bằng script SQL, cần deploy backend có thư mục `static/showcase` để các URL SVG hoạt động.
