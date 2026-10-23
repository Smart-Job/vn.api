# Mẫu CV để kiểm thử

| Code | Phong cách | File HTML |
| --- | --- | --- |
| `slate-cobalt` | Xanh navy hiện đại, hai cột | `slate-cobalt.html` |
| `ivory-editorial` | Serif thanh lịch, tông ngà | `ivory-editorial.html` |
| `verdant-sidebar` | Sidebar xanh lá đậm | `verdant-sidebar.html` |
| `mono-grid` | Lưới đen trắng cho hồ sơ kỹ thuật | `mono-grid.html` |

Các file HTML là nguồn của script SQL. Chúng dùng khổ A4, CSS nội tuyến và marker `data-cv-format`, `data-section-code`, `data-field`, `data-repeat` theo hợp đồng hiện tại của module resume. Nội dung mẫu trong HTML chỉ để xem trước; editor cần thay bằng dữ liệu CV thật khi lưu.

## Chèn vào database

Chạy từ thư mục gốc của dự án, thay thông tin kết nối bằng database bạn muốn kiểm thử:

```powershell
psql -h YOUR_DB_HOST -p 5432 -U YOUR_DB_USER -d smart_job -W -v ON_ERROR_STOP=1 -f scripts/seed-resume-templates.sql
```

Script tạo 4 template đang bật, mỗi template có revision 1 và `current_revision_id` tương ứng. Chạy lại không tạo bản trùng hoặc ghi đè template cùng code đã tồn tại. Script không tạo thumbnail; ứng dụng có thể lấy HTML đầy đủ qua API chi tiết template để xem trước.

Nếu công cụ SQL vẫn giữ transaction bị lỗi từ lần chạy trước, chạy `ROLLBACK;` trong phiên đó trước khi chạy lại script đã sửa.

Sau khi sửa bất kỳ file HTML nào, tạo lại SQL bằng:

```powershell
./scripts/build-resume-template-seed.ps1
```

Script SQL chỉ thêm mã chưa tồn tại. Nếu đã chèn một mẫu và muốn áp dụng HTML chỉnh sửa, hãy dùng API admin cập nhật template để tạo revision mới.
