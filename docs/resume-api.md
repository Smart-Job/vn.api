# API CV (`resume`)

Tài liệu này mô tả các endpoint đang được triển khai trong `org.backend.resume`.
Tất cả đường dẫn bên dưới có tiền tố `/api/v1`.

## Quy ước chung

- Mọi endpoint của module `resume` yêu cầu đăng nhập bằng JWT. API `/resumes/**` còn yêu cầu role `JOB_SEEKER`; API `/admin/resume-templates/**` yêu cầu quyền `resume_template_manage`. Quyền truy cập API file liên quan được nêu ở mục 4.
- Các thao tác thành công hiện trả HTTP `200`, kể cả `POST` và `DELETE`. Body dùng `ApiResponse<T>`: `{ "data": ..., "message": "...", "statusCode": 200, "success": true }`. Khi không có dữ liệu, thuộc tính `data` có thể vắng mặt.
- Mọi API tìm kiếm danh sách dùng `POST .../search` với JSON body. Body có thể bỏ qua để dùng mặc định `page: 0`, `size: 20`; `size` tối đa 100. `data` là `PageResponse<T>` gồm `items`, `page`, `size`, `totalItems`, `totalPages`, `first`, `last`.
- Một CV có nhiều version. Version 1 được tạo cùng CV. Mỗi lần lưu hoặc khôi phục tạo **version mới**; version cũ không bị sửa. `baseVersionNo` phải bằng version hiện tại, nếu lệch trả `409`.
- Các API xem/sửa CV kiểm tra chủ sở hữu. Mỗi ứng viên có tối đa **10 CV chưa xóa**.
- Các danh sách nội dung (`links`, `experiences`, ...) được ghi lần lượt theo mảng request và trả lại theo cùng thứ tự. Không có trường thứ tự riêng; template được liệt kê theo `id`.
- `id` trong DTO của từng dòng nội dung là ID dòng được trả về. Khi lưu một version mới, backend tạo lại các dòng và **không dùng `id` trong request**. Không có API cập nhật riêng một dòng con.

## 1. Danh mục cho editor

| Method | Endpoint | Tác dụng | Response `data` |
| --- | --- | --- | --- |
| `POST` | `/resume-templates/search` | Tìm template đang bật để ứng viên chọn khi tạo CV; sắp theo `id`. Body: `ResumeTemplateFilterRequest`. | `PageResponse<ResumeTemplateSummaryResponse>` |
| `GET` | `/resume-templates/{id}` | Xem chi tiết một template đang bật, kèm `templateHtml` của revision hiện tại. Template đã tắt hoặc không tồn tại trả `404` (`RESUME_TEMPLATE_NOT_FOUND`). | `ResumeTemplateResponse` |
| `POST` | `/resume-sections/search` | Tìm đầu mục CV cố định và giới hạn số dòng để dựng editor. Body: `ResumeSectionFilterRequest`. | `PageResponse<ResumeSectionResponse>` |

`ResumeTemplateResponse` gồm `id`, `code`, `name`, `nameEn`, `description`, `descriptionEn`, `active`, `revisionId`, `revisionNo`, `templateHtml`, `thumbnailFileId`, `createdAt`. Các trường revision có thể là `null` nếu template chưa có revision hiện tại.

`ResumeTemplateSummaryResponse` (dùng cho API search) có cùng các trường nhưng **không có `templateHtml`**; lấy HTML qua API chi tiết.

`ResumeSectionResponse` gồm `code`, `name`, `nameEn`, `kind` (`SYSTEM`/`GENERIC`), `required`, `maxItems`. Các mã hiện tại: `PERSONAL`, `SUMMARY`, `EXPERIENCE`, `EDUCATION`, `SKILL`, `PROJECT`, `CERTIFICATE`, `LANGUAGE`, `ACTIVITY`, `AWARD`, `INTEREST`, `REFERENCE`, `ADDITIONAL_INFO`. Chỉ `PERSONAL` có `required = true`. Năm mã cuối là `GENERIC` và dùng `sectionItems` trong request lưu version.

## 2. Quản trị template

Toàn bộ nhóm này yêu cầu quyền `resume_template_manage`. Response `data` là `ResumeTemplateResponse`, trừ API danh sách (`PageResponse<ResumeTemplateSummaryResponse>`).

| Method | Endpoint | Request body | Tác dụng |
| --- | --- | --- | --- |
| `POST` | `/admin/resume-templates/search` | `ResumeTemplateFilterRequest` | Tìm template, kể cả template đã tắt; sắp theo `id`. |
| `GET` | `/admin/resume-templates/{id}` | Không có | Xem chi tiết template (kể cả đã tắt) kèm `templateHtml` để mở form sửa. Không tồn tại trả `404`. |
| `POST` | `/admin/resume-templates` | `CreateResumeTemplateRequest` | Tạo template và revision đầu tiên từ HTML do admin gửi. `code` phải duy nhất. |
| `PUT` | `/admin/resume-templates/{id}` | `UpdateResumeTemplateRequest` | Lưu toàn bộ form template. Tên, mô tả, `active` được ghi đè; chỉ khi `templateHtml` hoặc `thumbnailFileId` khác revision hiện tại thì mới tạo revision mới và đặt làm revision hiện tại. Không sửa HTML của revision cũ. |
| `PATCH` | `/admin/resume-templates/{id}/active` | `UpdateResumeTemplateActiveRequest` | Bật/tắt khả năng chọn template khi tạo CV. |

### Body của nhóm template

| Request | Trường |
| --- | --- |
| `CreateResumeTemplateRequest` | `code` bắt buộc (chữ thường, 2–50 ký tự theo pattern `[a-z][a-z0-9_-]{1,49}`), `name` bắt buộc, `nameEn`, `description`, `descriptionEn`, `active` tùy chọn (mặc định `true`), `templateHtml` bắt buộc, `thumbnailFileId` tùy chọn. |
| `UpdateResumeTemplateRequest` | `name` bắt buộc; `nameEn`, `description`, `descriptionEn`; `active` tùy chọn (`null` = giữ nguyên); `templateHtml` bắt buộc; `thumbnailFileId` tùy chọn — phải gửi lại giá trị hiện tại nếu không đổi, vì `null` được hiểu là bỏ thumbnail. |
| `UpdateResumeTemplateActiveRequest` | `active` bắt buộc (`true` hoặc `false`). |

`templateHtml` là chuỗi HTML bắt buộc và được lưu nguyên bản. Backend không kiểm tra cấu trúc hoặc marker trong HTML. `thumbnailFileId`, nếu có, phải trỏ đến file ảnh hợp lệ và không phải ảnh đại diện CV riêng tư.

## 3. CV của ứng viên

Toàn bộ nhóm này yêu cầu role `JOB_SEEKER`; `id` trên URL là ID CV của chính người gọi.

| Method | Endpoint | Request body | Response `data` | Tác dụng |
| --- | --- | --- | --- | --- |
| `POST` | `/resumes/search` | `ResumeFilterRequest` | `PageResponse<ResumeSummaryResponse>` | Tìm CV chưa xóa của người gọi, mới cập nhật trước. |
| `POST` | `/resumes` | `CreateResumeRequest` | `ResumeDetailResponse` | Tạo CV và version 1 từ template đã chọn; lấy họ tên/email ban đầu từ tài khoản. CV đầu tiên được đặt làm CV chính. |
| `GET` | `/resumes/{id}` | Không có | `ResumeDetailResponse` | Xem CV cùng version hiện tại và toàn bộ dữ liệu để mở editor. |
| `PATCH` | `/resumes/{id}/title` | `RenameResumeRequest` | `ResumeDetailResponse` | Đổi tên CV; đây là metadata, không tạo version mới. |
| `PATCH` | `/resumes/{id}/primary` | Không có | `ResumeDetailResponse` | Đặt CV này làm CV chính; bỏ trạng thái chính của CV trước đó. |
| `POST` | `/resumes/{id}/duplicate` | `DuplicateResumeRequest` hoặc không có body | `ResumeDetailResponse` | Nhân bản version hiện tại thành một CV khác, version 1; tính vào giới hạn 10 CV. |
| `DELETE` | `/resumes/{id}` | Không có | Không có `data` | Xóa mềm CV. Nếu xóa CV chính, chọn CV còn lại làm CV chính. |
| `POST` | `/resumes/{id}/versions/search` | `ResumeVersionFilterRequest` | `PageResponse<ResumeVersionListResponse>` | Tìm lịch sử version của CV, số mới nhất trước. |
| `PUT` | `/resumes/{id}` | `UpdateResumeRequest` | `ResumeDetailResponse` | Cập nhật toàn bộ nội dung và HTML CV; mỗi lần thành công tạo version mới và đặt làm version hiện tại. |
| `GET` | `/resumes/{id}/versions/{versionNo}` | Không có | `ResumeVersionResponse` | Đọc một version cụ thể trong lịch sử. |
| `POST` | `/resumes/{id}/versions/{versionNo}/restore` | `RestoreResumeRequest` | `ResumeDetailResponse` | Sao chép version được chọn thành version mới nhất; giữ nguyên version nguồn. |

### Body của nhóm CV

Các body tìm kiếm đều có `page` (bắt đầu từ 0) và `size` (1–100). Filter bổ sung:

| Request tìm kiếm | Filter |
| --- | --- |
| `ResumeTemplateFilterRequest` | `keyword` tìm theo mã/tên template; `active` lọc trạng thái ở API admin. API ứng viên luôn chỉ trả template đang bật. |
| `ResumeSectionFilterRequest` | `keyword` tìm theo mã/tên đầu mục; `kind` là `SYSTEM` hoặc `GENERIC`. |
| `ResumeFilterRequest` | `keyword` tìm trong tên CV; `primary` lọc CV chính; `templateCode` lọc mã template của version hiện tại. |
| `ResumeVersionFilterRequest` | `minVersionNo`, `maxVersionNo` giới hạn khoảng số version; `restored` lọc version được tạo bởi thao tác khôi phục. |

Ví dụ:

```http
POST /api/v1/resumes/search
Content-Type: application/json

{"keyword":"backend","primary":true,"page":0,"size":20}
```

```json
{
  "data": {
    "items": [{"id":12,"title":"CV Backend","primary":true,"templateCode":"basic","currentVersionNo":2,"lastSavedAt":"2026-10-06T08:00:00Z"}],
    "page":0,"size":20,"totalItems":1,"totalPages":1,"first":true,"last":true
  },
  "statusCode":200,
  "success":true
}
```

- `CreateResumeRequest`: `title` bắt buộc, tối đa 150 ký tự; `templateRevisionId` tùy chọn (thiếu thì dùng revision hiện tại của template mã `basic`).
- `RenameResumeRequest`: `title` bắt buộc, tối đa 150 ký tự.
- `DuplicateResumeRequest`: `title` tùy chọn. Nếu không gửi hoặc để trống, tên mới là tên gốc cộng ` (bản sao)`.
- `RestoreResumeRequest`: `baseVersionNo` bắt buộc, là số version hiện tại mà frontend đã đọc trước khi yêu cầu khôi phục. `{versionNo}` trên URL là version nguồn cần khôi phục.
- `UpdateResumeRequest`: `baseVersionNo`, `templateRevisionId`, `html`, `profile` là bắt buộc. Các mảng nội dung có thể bỏ qua hoặc gửi `[]`. Gửi toàn bộ snapshot khi cập nhật; mảng bị bỏ qua được lưu thành rỗng trong version mới. Ngôn ngữ của nội dung do người dùng tự viết.

Ví dụ tạo và lưu CV:

```http
POST /api/v1/resumes
Content-Type: application/json

{"title":"CV Backend","templateRevisionId":3}
```

Response tạo CV có `version.versionNo = 1`, `version.html = null` và `version.templateHtml` để frontend mở bản mẫu. Khi lưu lần đầu, gửi `baseVersionNo = 1`:

```http
PUT /api/v1/resumes/12
Content-Type: application/json

{
  "baseVersionNo": 1,
  "templateRevisionId": 3,
  "html": "<div class=\"cv-page\" data-cv-format=\"1\"><section data-section-code=\"PERSONAL\"><h1>Nguyễn A</h1></section><section data-section-code=\"EXPERIENCE\"></section></div>",
  "profile": {"fullName": "Nguyễn A", "headline": "Backend Developer"},
  "links": [{"label": "GitHub", "url": "https://github.com/example"}],
  "experiences": [{"companyName": "Công ty A", "position": "Developer", "startDate": "2024-06", "current": true}],
  "educations": [],
  "skills": [],
  "projects": [],
  "certificates": [],
  "languages": [],
  "sectionItems": []
}
```

Sau khi lưu thành công, version hiện tại là 2. Lần lưu tiếp theo phải gửi `baseVersionNo = 2`.

### Dữ liệu trả về

| Response | Trường chính | Khi nào dùng |
| --- | --- | --- |
| `ResumeSummaryResponse` | `id`, `title`, `primary`, `templateCode`, `currentVersionNo`, `lastSavedAt` | Trang danh sách CV. |
| `ResumeDetailResponse` | `id`, `title`, `primary`, `createdAt`, `version` | Sau tạo, mở, sửa tên, đặt chính, nhân bản, lưu, khôi phục. |
| `ResumeVersionListResponse` | `versionNo`, `createdAt`, `templateRevisionId`, `current`, `restoredFromVersionNo` | Trang lịch sử. |
| `ResumeVersionResponse` | `versionNo`, `createdAt`, `restoredFromVersionNo`, `templateRevisionId`, `html`, `templateHtml`, `sectionDefinitions`, `profile` và các mảng nội dung | Mở editor hoặc xem một version cụ thể. |

`templateHtml` trong `ResumeVersionResponse` chỉ có giá trị khi version chưa có `html` riêng (thường là version 1 vừa tạo). `sectionDefinitions` chỉ là metadata suy ra từ các marker `data-section-code` đã biết, nếu HTML có marker; danh sách này không dùng để chấp nhận hoặc từ chối dữ liệu lưu.

### Các mảng nội dung trong `UpdateResumeRequest`

| Trường | DTO từng dòng | Nội dung |
| --- | --- | --- |
| `profile` | `ResumeProfileDto` | Họ tên, headline, avatar, email, điện thoại, ngày sinh, giới tính, địa điểm, địa chỉ, giới thiệu. `fullName` là bắt buộc khi lưu. |
| `links` | `ResumeLinkDto` | Liên kết cá nhân: `label`, `url` (ví dụ GitHub, portfolio). |
| `experiences` | `ResumeExperienceDto` | Công ty, vị trí, thời gian, trạng thái đang làm, mô tả. |
| `educations` | `ResumeEducationDto` | Trường, chuyên ngành, bằng cấp, GPA/thang điểm, thời gian, mô tả. |
| `skills` | `ResumeSkillDto` | Danh sách kỹ năng phẳng; mỗi dòng chỉ cần `name`. Thứ tự theo mảng gửi lên. |
| `projects` | `ResumeProjectDto` | Dự án, vai trò, URL, thời gian, mô tả. |
| `certificates` | `ResumeCertificateDto` | Chứng chỉ, đơn vị cấp, ngày cấp/hết hạn, URL. |
| `languages` | `ResumeLanguageDto` | Ngoại ngữ, trình độ, chứng chỉ, điểm. |
| `sectionItems` | `ResumeSectionGroupDto` chứa `ResumeSectionItemDto[]` | Dữ liệu của các mục `GENERIC`; mỗi nhóm có `sectionCode` và `items`. |

### Ghi chú ghép FE

Ánh xạ mã mục sang dữ liệu: `PERSONAL` → `profile`; `SUMMARY` → `profile.summary`; `EXPERIENCE` → `experiences`; `EDUCATION` → `educations`; `SKILL` → `skills`; `PROJECT` → `projects`; `CERTIFICATE` → `certificates`; `LANGUAGE` → `languages`. `links` là mảng riêng. Năm mã `ACTIVITY`, `AWARD`, `INTEREST`, `REFERENCE`, `ADDITIONAL_INFO` dùng `sectionItems`, mỗi nhóm có `sectionCode` và `items`.

Ví dụ mục Thông tin thêm: `{"sectionCode":"ADDITIONAL_INFO","items":[{"title":"Giấy phép lái xe","description":"Hạng B2"}]}`. FE có thể hiển thị thành “Thông tin thêm / Giấy phép lái xe: Hạng B2”. Các trường `subtitle`, ngày và URL của DTO chung chỉ dùng khi phù hợp. FE dựng nội dung vào `html` từ cùng state với dữ liệu có cấu trúc trước khi lưu; backend lưu hai phần riêng và không tự đưa `sectionItems` vào HTML. API danh mục chỉ có metadata đầu mục, không có schema trường nhập.

Ngày trong các dòng nội dung nhận `YYYY`, `YYYY-MM` hoặc `YYYY-MM-DD`; ngày sinh trong `profile` dùng `YYYY-MM-DD`. Nếu `current = true` thì `endDate` phải trống. URL chỉ nhận `http`/`https`. `html` là chuỗi bắt buộc, được lưu nguyên bản. Backend không kiểm tra cấu trúc HTML, marker, hoặc đối chiếu marker với các mảng nội dung; frontend chịu trách nhiệm dựng HTML và dữ liệu từ cùng một state.

Lưu ý hiện trạng: các chuỗi ngắn trong dòng nội dung được `trim` khi ghi database. Nhóm `sectionItems` có `items: []` không tạo dòng trong bảng con, nên nhóm rỗng đó sẽ không xuất hiện khi đọc lại version.

## 4. API file dùng cùng CV

Các API này thuộc module `file`, nhưng frontend CV dùng để lấy `avatarFileId` và `thumbnailFileId`:

| Method | Endpoint | Tác dụng |
| --- | --- | --- |
| `POST` | `/files/upload` | Upload `multipart/form-data` gồm part `file` và `type`. Với avatar CV, gửi `type=resume-avatar` (JPG/PNG), rồi dùng `data.id` trong `profile.avatarFileId`. Với ảnh thumbnail template, admin upload ảnh phù hợp và dùng `data.id` trong `thumbnailFileId`. |
| `GET` | `/files/{id}` | Đọc metadata của file. Avatar CV riêng tư chỉ chủ sở hữu đọc được. |
| `GET` | `/files/{id}/download` | Xem/tải nội dung file; avatar CV riêng tư chỉ chủ sở hữu truy cập được. |

## 5. Lỗi thường gặp

| HTTP | Tình huống |
| --- | --- |
| `400` | Body thiếu/sai định dạng; HTML hoặc mã đầu mục không hợp lệ; dữ liệu dòng vượt giới hạn; ngày/URL/avatar không hợp lệ; vượt 10 CV. |
| `401` / `403` | Chưa đăng nhập hoặc thiếu role/quyền của nhóm API. |
| `404` | CV/version không thuộc người gọi hoặc template không tồn tại ở các thao tác quản trị. |
| `409` | `baseVersionNo` đã cũ; hoặc tạo template có `code` trùng. |

Các trường `message` và `errors` trong body lỗi do `GlobalExceptionHandler` và hệ thống i18n chung tạo ra.
