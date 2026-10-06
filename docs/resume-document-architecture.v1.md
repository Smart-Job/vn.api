# Đề xuất mô hình tài liệu CV và template

## 1. Phạm vi và nguyên tắc

Ảnh giao diện CV cũ chỉ được dùng để xác định **các trường dữ liệu cần hỗ trợ**. Bố cục, luồng nhập liệu, số lượng mẫu và cách kéo thả trong ảnh không phải yêu cầu cho giao diện mới.

CV được xem là một tài liệu do người dùng sở hữu. Người dùng có thể:

- Tạo CV từ một template có sẵn hoặc bắt đầu từ trang trắng.
- Thay đổi nội dung, thêm/xóa mục, thay đổi thứ tự hoặc vị trí các thành phần.
- Lưu để mở lại và tiếp tục chỉnh sửa.
- Xuất hoặc gửi một phiên bản cố định mà những lần sửa sau không làm thay đổi.

Template là điểm xuất phát tùy chọn, không phải một thuộc tính bắt buộc của CV. Khi tạo từ template, CV nhận một **bản sao độc lập** của tài liệu mẫu. Việc cập nhật template sau này không tự sửa CV đã tạo.

## 2. Các trường cần hỗ trợ

Danh sách dưới đây được rút từ ảnh cũ. Đây là danh sách dữ liệu, không quy định vị trí hiển thị hoặc thiết kế editor.

| Nhóm | Trường |
| --- | --- |
| CV | Tên CV |
| Cá nhân | Ảnh đại diện, họ tên, vị trí ứng tuyển, email, số điện thoại, địa chỉ, website/GitHub, giới thiệu bản thân |
| Kinh nghiệm (nhiều mục) | Chức danh, công ty, từ tháng, đến tháng, đang làm ở đây, mô tả |
| Học vấn (nhiều mục) | Trường, chuyên ngành, bằng cấp, GPA, từ tháng, đến tháng |
| Kỹ năng (nhiều mục) | Tên kỹ năng, mức độ |
| Dự án (nhiều mục) | Tên dự án, vai trò, đường dẫn, mô tả |

Các giá trị có danh mục được quản lý qua module lookup hiện có. Dự kiến dùng lookup cho kỹ năng, mức độ kỹ năng, vị trí ứng tuyển và bằng cấp; chỉ tái sử dụng `POST_SKILL` hoặc `POST_JOB_POSITION` nếu ý nghĩa danh mục thực sự giống CV. Các tên riêng, mô tả, URL, GPA và ngày tháng là dữ liệu nhập hoặc kiểu dữ liệu chuyên biệt, không ép thành lookup. Template cần bảng riêng vì lookup hiện chỉ lưu mã và nhãn, không quản lý nội dung tài liệu, CSS và phiên bản.

## 3. Phân biệt tài liệu chỉnh sửa và bản xuất

Một CV có hai dạng sử dụng khác nhau:

1. **Tài liệu chỉnh sửa**: cấu trúc mà editor có thể mở lại để nhận diện từng khối và trường; đây là nguồn dữ liệu chính của CV.
2. **Bản đã render**: HTML/PDF tạo từ một revision cụ thể để xem, tải về hoặc đính kèm hồ sơ ứng tuyển; bản này là bất biến.

Chỉ lưu HTML đã render sẽ hiển thị lại được, nhưng editor phải phân tích ngược HTML để biết đâu là kỹ năng, kinh nghiệm hay nội dung tự do. Vì vậy, nếu HTML là tài liệu chỉnh sửa thì markup phải có quy ước nhận diện node và field rõ ràng. Không được coi một đoạn HTML tùy ý là CV hợp lệ.

### Hai phương án cần thử nghiệm

| Phương án | Template lưu | CV lưu để chỉnh sửa | Điểm cần kiểm chứng |
| --- | --- | --- | --- |
| HTML có đánh dấu ngữ nghĩa | HTML/CSS và các `data-cv-*` | Bản sao HTML/CSS đã được editor sửa | Editor có đọc, thêm, di chuyển, lưu và mở lại các khối mà không mất dữ liệu không? |
| Cây tài liệu có schema | Document JSON và style/CSS | Bản sao document JSON và style | Editor và renderer có hỗ trợ đủ các khối CV, tùy biến và xuất PDF không? |

**Hướng ưu tiên để triển khai thử** là cây tài liệu có schema: mỗi node có `id`, `type`, thuộc tính và nội dung; HTML là kết quả render và vẫn có thể được lưu thành file ở mỗi bản xuất. Cách này phù hợp với editor tài liệu dùng node/transaction như ProseMirror/Tiptap. Tiptap cũng cho phép lưu HTML, nhưng khuyến nghị JSON để lưu trạng thái có thể chỉnh sửa. Kết luận cuối cùng cần dựa vào prototype, không chốt theo sở thích định dạng.

XML chỉ nên chọn nếu có yêu cầu trao đổi tài liệu với một hệ thống dùng XML hoặc cần một schema XML riêng. Với nhu cầu xem trên trình duyệt và in PDF hiện tại, XML vẫn cần một bước chuyển thành HTML.

### Ví dụ tài liệu có cấu trúc

Ví dụ dưới đây minh họa cách giữ ý nghĩa của khối sau khi đổi vị trí. Nó không quy định thiết kế trang hay thư viện editor.

```json
{
  "schemaVersion": 1,
  "nodes": [
    {
      "id": "personal-1",
      "type": "personal",
      "fields": {
        "fullName": "Nguyễn Minh Anh",
        "jobPositionCode": "FRONTEND_DEVELOPER"
      }
    },
    {
      "id": "experience-1",
      "type": "experience",
      "fields": {
        "position": "Frontend Developer",
        "company": "Công ty A",
        "startMonth": "2023-06",
        "endMonth": null,
        "current": true,
        "description": "..."
      }
    },
    {
      "id": "skills-1",
      "type": "skills",
      "items": [
        { "id": "skill-1", "skillCode": "ANGULAR", "levelCode": "ADVANCED" }
      ]
    }
  ]
}
```

Thứ tự của `nodes` là thứ tự hiển thị mặc định. Nếu editor cho phép các vùng/cột, node có thêm thông tin vị trí do schema quy định. Nếu sản phẩm yêu cầu kéo tự do đến từng tọa độ, cần thêm kích thước, tọa độ, quy tắc tràn trang và chế độ hiển thị đa trang; đây là một khả năng riêng cần xác nhận bằng prototype.

## 4. Luồng dữ liệu

### Tạo từ template

1. Chọn một **phiên bản template đã phát hành**.
2. Sao chép tài liệu và style ban đầu sang CV; ghi `source_template_version_id` để biết nguồn gốc.
3. Người dùng sửa bản CV của mình. Các lần lưu chỉ cập nhật CV; template không đổi.
4. Khi xuất/gửi ứng tuyển, render revision hiện tại thành HTML/PDF và lưu bản cố định.

### Tạo từ trang trắng

1. Tạo một document rỗng hợp lệ theo schema của editor.
2. Đặt `source_template_version_id = null`.
3. Người dùng thêm các khối và nhập dữ liệu theo ý muốn; renderer dùng style của chính tài liệu đó.

### Đổi vị trí, đổi template và cập nhật lookup

- Di chuyển khối: cập nhật thứ tự hoặc thuộc tính vị trí của node; giữ nguyên `id` và dữ liệu của node.
- Di chuyển mục trong một nhóm: cập nhật thứ tự các item trong node.
- Đổi template: tạo bản xem trước từ document hiện tại với style/bố cục mới, sau đó người dùng xác nhận; không ghi đè dữ liệu khi template thiếu một khối.
- Đổi nhãn lookup: CV chỉnh sửa vẫn tham chiếu code; bản HTML/PDF đã xuất giữ nội dung tại thời điểm xuất.

## 5. Mô hình lưu trữ đề xuất

Đây là thiết kế logic để thảo luận trước khi viết migration:

| Bảng/đối tượng | Trường chính |
| --- | --- |
| `resume_templates` | `id`, `code`, `name`, `active`, thông tin quản trị |
| `resume_template_versions` | `id`, `template_id`, `version`, `document` (JSONB **hoặc** HTML nguồn), `css`, `schema_version`, `published_at`; bản đã phát hành là bất biến |
| `resumes` | `id`, `user_id`, `title`, `source_template_version_id` nullable, `document` (JSONB **hoặc** HTML có cấu trúc), `style`, `schema_version`, `revision`, audit/soft-delete |
| `resume_snapshots` | `id`, `resume_id`, `revision`, `html_storage_path` hoặc nội dung HTML, `pdf_file_id` nullable, thời điểm tạo; bản đã tạo là bất biến |

Chỉ **một** định dạng tài liệu chỉnh sửa được chọn làm nguồn dữ liệu chính. Không cho phép frontend sửa độc lập cả JSON, HTML và các bảng field vì chúng sẽ dễ lệch nhau. Khi cần tìm kiếm/lọc CV theo kỹ năng, vị trí hoặc học vấn, backend có thể tạo dữ liệu tra cứu từ document bằng một bước đồng bộ có kiểm soát; dữ liệu tra cứu là bản dẫn xuất.

Nếu lưu HTML dưới dạng file, cần quản lý file theo CV/revision và quyền sở hữu. Module `common_files` hiện hỗ trợ file thông thường, nhưng luồng tải file không kiểm tra quyền sở hữu của từng CV; không đưa HTML CV riêng tư vào endpoint tải chung trước khi bổ sung phân quyền tương ứng.

## 6. Ràng buộc kỹ thuật

- Chỉ nhận node, thuộc tính, lookup code, URL và kích thước/style thuộc schema cho phép; giới hạn độ sâu và dung lượng tài liệu.
- Kiểm tra ngày kết thúc không trước ngày bắt đầu; mục `current = true` không có `endMonth`.
- Escape dữ liệu người dùng khi render. Nếu chấp nhận HTML từ editor, cần lọc HTML và chặn script, event handler, URL nguy hiểm và tài nguyên ngoài không được phép.
- Template HTML/CSS chỉ do người có quyền quản trị phát hành; mỗi bản phát hành có version và không sửa trực tiếp sau khi CV đã sử dụng.
- HTML/PDF snapshot cần độc lập với tài nguyên có thể thay đổi, đặc biệt là ảnh và font, để bản đã gửi vẫn giữ hình thức cũ.
- API xem/tải snapshot phải kiểm tra chủ sở hữu hoặc quyền xem CV cụ thể; đăng nhập đơn thuần là chưa đủ.
- Việc lưu đồng thời document và HTML dẫn xuất cần có revision rõ ràng, tránh trả về HTML của revision cũ.

## 7. Kế hoạch kiểm chứng trước khi chốt kiến trúc

1. Dựng một template nhỏ gồm thông tin cá nhân, hai kinh nghiệm và kỹ năng; tạo thêm một CV từ trang trắng.
2. Với **cùng một editor**, thử thêm/xóa mục, nhập lookup, đổi thứ tự khối, di chuyển khối giữa các vùng nếu editor hỗ trợ, rồi lưu và mở lại.
3. Thử hai cách lưu: HTML có `data-cv-*` và document JSON có schema. Đo việc giữ đúng field, độ khó nâng phiên bản schema và khả năng khôi phục editor từ dữ liệu đã lưu.
4. Render HTML/PDF với nội dung tiếng Việt dài, ảnh và hai trang; kiểm tra ngắt trang và tài nguyên đi kèm.
5. Chọn một định dạng chỉnh sửa chính sau prototype. Giữ HTML/PDF snapshot cho bản xuất bất kể lựa chọn đó.

**Tiêu chí đạt:** CV từ mẫu và CV trang trắng đều mở lại để sửa được; đổi vị trí không làm mất field/lookup; snapshot cũ không đổi sau khi sửa CV hoặc phát hành template mới; người không có quyền không xem/tải được CV riêng tư.

## 8. Liên hệ với code hiện tại

- Backend Spring Boot/PostgreSQL/JPA/Liquibase hiện chưa có module resume/CV; migration mới nên đi sau `0018-create-employer-posts.yaml`.
- `LookupValue` và `LookupTypes` là nền để bổ sung các danh mục CV. Template có nội dung và version nên dùng bảng riêng.
- Module file hiện có thể tái sử dụng cho avatar và PDF sau khi xác định quyền sở hữu. `RESUME_VIDEO` hiện dành cho video, không đại diện cho tài liệu CV.
- Mono có cơ chế snapshot resume để tham khảo ý tưởng lưu bản cố định; cấu trúc resume của Mono không tương ứng đầy đủ với các trường CV trong tài liệu này.

## Nguồn kỹ thuật tham khảo

- [ProseMirror Guide: schema, document và serialization](https://prosemirror.net/docs/guide/)
- [Tiptap: lưu editor state bằng JSON hoặc HTML](https://tiptap.dev/docs/editor/core-concepts/persistence)
- [MDN: CSS paged media cho in/PDF](https://developer.mozilla.org/en-US/docs/Web/CSS/Guides/Paged_media)
- [OWASP: xử lý HTML không tin cậy](https://cheatsheetseries.owasp.org/cheatsheets/Cross_Site_Scripting_Prevention_Cheat_Sheet.html)
