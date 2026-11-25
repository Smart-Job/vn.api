# Kiến trúc CV và template

## Quyết định chính

- FE builder của admin tạo HTML template. FE editor của ứng viên tạo HTML hoàn chỉnh cho CV `BUILDER`. CV `UPLOADED` hiển thị từ file gốc và không dùng HTML.
- FE gửi **cả HTML và dữ liệu theo trường** trong cùng request lưu. BE lưu dữ liệu theo trường để dùng cho các tính năng sau này; HTML là snapshot để xem/in và mở lại editor.
- Admin tạo và publish template/revision. Đầu mục CV là danh sách **cố định trong `ResumeSectionCode`**, không có entity hay API admin tạo/sửa/tắt đầu mục.
- Ứng viên có tối đa 10 CV chưa xóa. CV chỉ giữ nội dung hiện tại: mỗi lần lưu ghi đè, không giữ lịch sử và không có số version. Khi ứng tuyển, đơn chụp lại toàn bộ nội dung CV vào cột `applications.resume_snapshot` (JSONB) để nội dung đã nộp không đổi khi CV được sửa.
- Nội dung CV là tự nhập; không gắn lookup của tin tuyển dụng hoặc trường nhu cầu tìm việc.

## Template và đầu mục

`resume_templates` giữ metadata, trạng thái bật/tắt và revision hiện tại. `resume_template_revisions` giữ `template_html`, thumbnail và số revision. Khi admin lưu template, revision mới chỉ được tạo nếu HTML hoặc thumbnail thay đổi; không sửa HTML revision cũ. Template mới do admin builder tạo và gửi HTML qua API.

`ResumeSectionCode` chứa các mã: `PERSONAL`, `SUMMARY`, `EXPERIENCE`, `EDUCATION`, `SKILL`, `PROJECT`, `CERTIFICATE`, `LANGUAGE`, `ACTIVITY`, `AWARD`, `INTEREST`, `REFERENCE`, `ADDITIONAL_INFO`. Năm mã cuối dùng danh sách `sectionItems` chung; các mã còn lại có trường dữ liệu riêng. Enum chứa tên hiển thị và giới hạn số dòng. `POST /api/v1/resume-sections/search` trả danh sách phân trang cho FE; không có API admin quản lý đầu mục.

HTML template/CV cần một root `.cv-page`, thuộc tính `data-cv-format`, marker `data-section-code="PERSONAL"` và các marker đầu mục khác không trùng, thuộc enum. `data-field` và `data-repeat` là quy ước giữa builder/editor FE. BE đọc `data-section-code` để kiểm tra dữ liệu gửi kèm thuộc các mục có trong HTML; BE không ghi lại HTML đã parse.

## Dữ liệu một CV

Bảng `resumes` giữ tên CV, CV chính, template revision, HTML, thông tin profile và `content_json` (JSONB). `content_json` giữ các mảng liên kết, kinh nghiệm, học vấn, kỹ năng, dự án, chứng chỉ, ngoại ngữ và `sectionItems`. Thứ tự mảng là thứ tự hiển thị và được giữ nguyên khi lưu/đọc; DTO từng dòng không có `displayOrder`. Ngày từng phần (`YYYY`, `YYYY-MM`, `YYYY-MM-DD`) được chuẩn hóa rồi lưu dưới dạng chuỗi trong JSONB, response trả lại cùng độ chính xác.

Request lưu CV dùng `UpdateResumeRequest` và các DTO typed riêng trong `org.backend.resume.dto`, không dùng `Map<String, Object>` ở API/service. Response dùng `ResumeDetailResponse`, `ResumeContentResponse`, `ResumeSummaryResponse`. Snapshot trong đơn ứng tuyển dùng `ResumeSnapshot`; vì JSON đã lưu không được sửa lại, class này chỉ được **thêm** trường, không đổi tên hay bỏ trường. `ResumeChildrenNormalizer` kiểm tra và chuẩn hóa dữ liệu dòng con; `ResumeChildStore` cấp ID và đọc/ghi `content_json`. Mỗi lần lưu, ID của các dòng con được cấp mới. HTML và rich text được lưu nguyên chuỗi; các trường văn bản ngắn vẫn được kiểm tra độ dài và định dạng.

Ví dụ request rút gọn:

```json
{
  "templateRevisionId": 3,
  "html": "<div class=\"cv-page\" data-cv-format=\"1\"><section data-section-code=\"PERSONAL\">...</section></div>",
  "profile": { "fullName": "Nguyễn Văn A", "summary": "<p>...</p>" },
  "links": [],
  "experiences": [],
  "educations": [],
  "skills": [],
  "projects": [],
  "certificates": [],
  "languages": [],
  "sectionItems": []
}
```

FE dựng HTML và dữ liệu theo trường từ cùng một state. BE không suy ra profile/kinh nghiệm bằng cách đọc text từ HTML, và không kiểm chứng hai biểu diễn giống nhau. FE cần kiểm thử lưu → mở lại → render.

## Luồng chính

1. Admin publish template. BE kiểm tra cấu trúc tối thiểu, mã đầu mục thuộc enum và thumbnail; lưu nguyên `templateHtml`.
2. Ứng viên tạo CV với revision đang publish. BE tạo CV có `html = null`, profile mặc định từ tài khoản và trả `templateHtml` để FE mở editor.
3. FE lưu `html` cùng profile và danh sách dữ liệu. BE kiểm tra quyền sở hữu, template revision, marker đầu mục, giới hạn dữ liệu và avatar; chuẩn hóa dữ liệu rồi ghi đè `content_json` trong một transaction.
4. Khi mở CV `BUILDER`, FE dùng HTML của CV làm bố cục và dữ liệu theo trường làm nội dung chuẩn. Với CV builder chưa lưu lần nào, FE dùng `templateHtml`. Với CV `UPLOADED`, FE mở `sourceFile` và không mở editor.
5. Nhân bản tạo CV khác bằng cách sao chép HTML, profile và các dòng dữ liệu của CV hiện tại.
6. Khi ứng tuyển, đơn lưu `resume_snapshot`; HR xem đúng nội dung đã nộp kể cả khi CV gốc bị sửa hoặc xóa.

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
| GET/PUT/DELETE | `/api/v1/resumes/{id}` | Xem/lưu/xóa CV |
| PATCH | `/api/v1/resumes/{id}/title` | Đổi tên CV |
| PATCH | `/api/v1/resumes/{id}/primary` | Đặt CV chính |
| POST | `/api/v1/resumes/{id}/duplicate` | Nhân bản |

## Giới hạn và quyền truy cập

- HTML không rỗng, tối đa 1 MB UTF-8, có root/marker theo contract. BE lưu nguyên chuỗi qua kiểm tra. FE hiển thị bản xem trong iframe sandbox không `allow-scripts`, với CSP hạn chế tài nguyên ngoài.
- Dữ liệu dòng con có giới hạn theo enum; ngày kết thúc không trước ngày bắt đầu; GPA dùng thang 4 hoặc 10; URL chỉ `http`/`https`.
- Avatar là `RESUME_AVATAR` có thể tải bằng file API nhưng phải thuộc ứng viên khi gắn vào CV. FE nhúng ảnh đã thu nhỏ vào HTML snapshot nếu cần giữ hình khi file gốc thay đổi.
- Mọi truy vấn CV kiểm tra `user_id`. Khi tạo/nhân bản, BE khóa user trước khi kiểm tra giới hạn 10 CV. Khi lưu, BE khóa dòng resume để hai request lưu cùng lúc chạy lần lượt; lần sau thắng.
- Admin cần quyền `resume_template_manage`. Đầu mục cố định không cần quyền quản lý riêng.

## Migration

`0019`–`0022` đã tạo cấu trúc CV ban đầu. `0023-resume-section-codes` chép mã từ `resume_sections` sang `resume_section_items.section_code` và cho phép version mới không ghi `section_definitions_json`. Bảng/column đầu mục động cũ được giữ để không xóa dữ liệu đã có; code mới không còn entity hay API admin cho chúng. Chỉ dọn schema cũ sau khi xác nhận không còn dữ liệu cần giữ.

`0028-remove-resume-versions` bỏ bảng `resume_versions`: nội dung version hiện tại được chuyển lên `resumes`, các bảng con đổi khóa sang `resume_id` (giữ nguyên `id` dòng), mỗi đơn ứng tuyển được chụp snapshot JSON từ đúng version nó đang trỏ tới. Các version cũ không thuộc đơn nào bị xóa. Changeset không có rollback; cần backup trước khi chạy. `0029-remove-resume-version-no` bỏ bộ đếm `resumes.version_no`, `applications.resume_version_no` và khóa `versionNo` trong snapshot.

`0052-resume-content-company-images-json` chuyển các dòng con CV từ bảng riêng sang `resumes.content_json`, giữ ID hiện có trong lúc migrate rồi xóa các bảng con. Dữ liệu lưu sau migration dùng sequence `resume_child_item_id_seq` để cấp ID mới cho các dòng con.
