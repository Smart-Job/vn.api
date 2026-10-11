# Kiến trúc CV và template

## Quyết định chính

- FE builder của admin tạo HTML template. FE editor của ứng viên tạo HTML hoàn chỉnh của từng version CV. BE lưu nguyên chuỗi HTML FE gửi, không lọc hay dựng lại.
- FE gửi **cả HTML và dữ liệu theo trường** trong cùng request lưu. BE lưu dữ liệu theo trường để dùng cho các tính năng sau này; HTML là snapshot để xem/in và mở lại editor.
- Admin tạo và publish template/revision. Đầu mục CV là danh sách **cố định trong `ResumeSectionCode`**, không có entity hay API admin tạo/sửa/tắt đầu mục.
- Ứng viên có tối đa 10 CV chưa xóa. Mỗi lần lưu, khôi phục hoặc nhân bản tạo version bất biến. Ứng tuyển sẽ tham chiếu version cụ thể để nội dung đã nộp không đổi khi CV được sửa.
- Nội dung CV là tự nhập; không gắn lookup của tin tuyển dụng hoặc trường nhu cầu tìm việc.

## Template và đầu mục

`resume_templates` giữ metadata, trạng thái bật/tắt và revision hiện tại. `resume_template_revisions` giữ `template_html`, thumbnail và số revision. Khi admin lưu template, revision mới chỉ được tạo nếu HTML hoặc thumbnail thay đổi; không sửa HTML revision cũ. Template mới do admin builder tạo và gửi HTML qua API.

`ResumeSectionCode` chứa các mã: `PERSONAL`, `SUMMARY`, `EXPERIENCE`, `EDUCATION`, `SKILL`, `PROJECT`, `CERTIFICATE`, `LANGUAGE`, `ACTIVITY`, `AWARD`, `INTEREST`, `REFERENCE`, `ADDITIONAL_INFO`. Năm mã cuối dùng danh sách `sectionItems` chung; các mã còn lại có trường dữ liệu riêng. Enum chứa tên hiển thị và giới hạn số dòng. `POST /api/v1/resume-sections/search` trả danh sách phân trang cho FE; không có API admin quản lý đầu mục.

HTML template/version cần một root `.cv-page`, thuộc tính `data-cv-format`, marker `data-section-code="PERSONAL"` và các marker đầu mục khác không trùng, thuộc enum. `data-field` và `data-repeat` là quy ước giữa builder/editor FE. BE đọc `data-section-code` để kiểm tra dữ liệu gửi kèm thuộc các mục có trong HTML; BE không ghi lại HTML đã parse.

## Dữ liệu một version

`resume_versions` giữ template revision, locale, HTML, thông tin profile và dấu khôi phục. Các bảng con giữ liên kết, kinh nghiệm, học vấn, nhóm kỹ năng/kỹ năng, dự án, chứng chỉ, ngoại ngữ và `sectionItems`. Thứ tự trong mảng request là thứ tự hiển thị; BE ghi chỉ số nội bộ khi lưu và trả các mảng theo đúng thứ tự đó. DTO của từng dòng không có `displayOrder`. Định dạng ngày từng phần (`YYYY`, `YYYY-MM`, `YYYY-MM-DD`) lưu bằng cặp ngày/độ chính xác trong DB; response trả lại chuỗi ban đầu.

Request lưu version dùng `SaveResumeVersionRequest` và các DTO typed riêng trong `org.backend.resume.dto`, không dùng `Map<String, Object>` ở API/service. Response dùng `ResumeDetailResponse`, `ResumeVersionResponse`, `ResumeSummaryResponse`, `ResumeVersionListResponse`. `ResumeChildStore` có câu SQL tường minh cho từng bảng và trả DTO typed. HTML và rich text được lưu nguyên chuỗi; các trường văn bản ngắn vẫn được kiểm tra độ dài và định dạng.

Ví dụ request rút gọn:

```json
{
  "baseVersionNo": 1,
  "templateRevisionId": 3,
  "locale": "vi",
  "html": "<div class=\"cv-page\" data-cv-format=\"1\"><section data-section-code=\"PERSONAL\">...</section></div>",
  "profile": { "fullName": "Nguyễn Văn A", "summary": "<p>...</p>" },
  "links": [],
  "experiences": [],
  "educations": [],
  "skillGroups": [],
  "projects": [],
  "certificates": [],
  "languages": [],
  "sectionItems": []
}
```

FE dựng HTML và dữ liệu theo trường từ cùng một state. BE không suy ra profile/kinh nghiệm bằng cách đọc text từ HTML, và không kiểm chứng hai biểu diễn giống nhau. FE cần kiểm thử lưu → mở lại → render.

## Luồng chính

1. Admin publish template. BE kiểm tra cấu trúc tối thiểu, mã đầu mục thuộc enum và thumbnail; lưu nguyên `templateHtml`.
2. Ứng viên tạo CV với revision đang publish. BE tạo version 1 với `html = null`, profile mặc định từ tài khoản và trả `templateHtml` để FE mở editor.
3. FE lưu `html` cùng profile và danh sách dữ liệu. BE kiểm tra `baseVersionNo`, quyền sở hữu, template revision, marker đầu mục, giới hạn dữ liệu và avatar; lưu version mới trong một transaction.
4. Khi mở CV, FE dùng HTML version làm bố cục và dữ liệu theo trường làm nội dung chuẩn. Với version 1, FE dùng `templateHtml`.
5. Khôi phục tạo version mới bằng cách sao chép HTML, profile và các dòng dữ liệu; nhân bản tạo CV khác từ version hiện tại. Version nguồn không bị sửa.
6. Khi ứng tuyển, hệ thống lưu `resume_version_id`; HR xem HTML đúng version đã nộp.

## API

| Method | Đường dẫn | Chức năng |
| --- | --- | --- |
| POST | `/api/v1/resume-templates/search` | Tìm template đang bật, có filter/phân trang |
| GET | `/api/v1/resume-templates/{id}` | Chi tiết template đang bật (kèm HTML) |
| POST | `/api/v1/resume-sections/search` | Tìm đầu mục cố định từ enum, có filter/phân trang |
| POST | `/api/v1/admin/resume-templates/search` | Tìm template cho admin, có filter/phân trang |
| GET | `/api/v1/admin/resume-templates/{id}` | Chi tiết template cho admin (kể cả đã tắt, kèm HTML) |
| POST | `/api/v1/admin/resume-templates` | Tạo template |
| PUT | `/api/v1/admin/resume-templates/{id}` | Lưu template (metadata + HTML, tự tạo revision khi HTML/thumbnail đổi) |
| PATCH | `/api/v1/admin/resume-templates/{id}/active` | Bật/tắt template |
| POST | `/api/v1/resumes/search` | Tìm CV của ứng viên, có filter/phân trang |
| POST | `/api/v1/resumes` | Tạo CV |
| GET/PATCH/DELETE | `/api/v1/resumes/{id}` | Xem/đổi tên/xóa CV |
| PATCH | `/api/v1/resumes/{id}/primary` | Đặt CV chính |
| POST | `/api/v1/resumes/{id}/duplicate` | Nhân bản |
| POST | `/api/v1/resumes/{id}/versions/search` | Tìm lịch sử version, có filter/phân trang |
| POST | `/api/v1/resumes/{id}/versions` | Lưu version |
| GET | `/api/v1/resumes/{id}/versions/{versionNo}` | Xem version |
| POST | `/api/v1/resumes/{id}/versions/{versionNo}/restore` | Khôi phục thành version mới |

## Giới hạn và quyền truy cập

- HTML không rỗng, tối đa 1 MB UTF-8, có root/marker theo contract. BE lưu nguyên chuỗi qua kiểm tra. FE hiển thị bản xem trong iframe sandbox không `allow-scripts`, với CSP hạn chế tài nguyên ngoài.
- Dữ liệu dòng con có giới hạn theo enum; ngày kết thúc không trước ngày bắt đầu; GPA dùng thang 4 hoặc 10; URL chỉ `http`/`https`.
- Avatar là `RESUME_AVATAR` riêng tư và phải thuộc ứng viên. FE nhúng ảnh đã thu nhỏ vào HTML snapshot nếu cần giữ hình khi file gốc thay đổi.
- Mọi truy vấn CV kiểm tra `user_id`. Khi tạo/nhân bản, BE khóa user trước khi kiểm tra giới hạn 10 CV. Khi lưu/khôi phục, BE khóa resume và so `baseVersionNo`; lệch trả 409.
- Admin cần quyền `resume_template_manage`. Đầu mục cố định không cần quyền quản lý riêng.

## Migration

`0019`–`0022` đã tạo cấu trúc CV ban đầu. `0023-resume-section-codes` chép mã từ `resume_sections` sang `resume_section_items.section_code` và cho phép version mới không ghi `section_definitions_json`. Bảng/column đầu mục động cũ được giữ để không xóa dữ liệu đã có; code mới không còn entity hay API admin cho chúng. Version cũ có mã đầu mục custom vẫn xem/khôi phục được, nhưng một lần sửa và lưu mới phải dùng mã trong enum. Chỉ dọn schema cũ sau khi xác nhận không còn dữ liệu cần giữ.
