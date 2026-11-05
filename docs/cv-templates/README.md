# Bộ template CV

| Code | Bố cục | Ảnh xem trước |
| --- | --- | --- |
| `heritage-brown` | Hai cột như mẫu tham chiếu, ảnh vuông và dải beige | `heritage-brown.png` |
| `executive-navy` | Header toàn chiều ngang, ảnh bên phải, cột phụ bên phải | `executive-navy.png` |
| `atelier-sage` | Đầu trang biên tập, ảnh tròn, giới thiệu toàn trang, timeline | `atelier-sage.png` |
| `modern-graphite` | Sidebar tối, ảnh tròn, nội dung đánh số ở cột chính | `modern-graphite.png` |

`reference-topcv.html` và `reference-topcv.png` lưu mẫu người dùng gửi để đối chiếu. `sample-portrait.jpg` chỉ được chèn khi tạo ảnh xem trước. HTML lưu vào database chứa khung ảnh trống với hook `data-avatar-url="avatarUrl"`; frontend đặt `src` từ `version.avatarUrl` khi CV có ảnh đại diện.

## Map dữ liệu

Mỗi HTML giữ đủ 35 marker `data-field`, 10 marker `data-repeat` và 12 marker `data-section-code` của builder ban đầu. `REFERENCE` vẫn tắt. Bốn bố cục có thứ tự section và vị trí cột riêng; comment `cv-builder` của mỗi mẫu phản ánh đúng bố cục đó. `builder-content.html` giữ các khối dữ liệu gốc, còn `resume-template-layouts.mjs` tạo ba cách sắp xếp mới.

Nội dung ví dụ chỉ dùng để xem trước. Editor thay bằng dữ liệu CV thật; revision cũ được giữ nguyên cho CV đã tạo.

## Tạo lại và triển khai

```powershell
./scripts/build-resume-template-seed.ps1
./scripts/build-resume-template-previews.ps1
```

Lệnh đầu tạo HTML, `scripts/seed-resume-templates.sql` để chạy thủ công và SQL migration `0046-distinct-resume-layouts.sql`. Lệnh thứ hai dùng Edge hoặc Chrome tạo PNG trong `src/main/resources/static/resume-template-previews/`.

Migration `0044` và `0045` được giữ nguyên checksum cho môi trường đã chạy. Migration `0046` tắt các mẫu khác, bật bốn mẫu này và chỉ tạo revision mới khi HTML đã đổi. Nếu một mẫu chưa tồn tại, migration tạo nó với revision 1. Sau khi migration đã áp dụng, chỉnh HTML tiếp qua API admin để giữ lịch sử revision.

Catalog dùng ảnh PNG dựng sẵn cho revision 1 hoặc 2 của bốn mẫu khi chưa có `thumbnailFileId`; ảnh do admin upload được ưu tiên. Revision admin tạo sau đó cần thumbnail mới để tránh ảnh xem trước bị cũ.
