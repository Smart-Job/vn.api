# API CV (`resume`)

Tài liệu này mô tả các endpoint đang được triển khai trong `org.backend.resume`.
Tất cả đường dẫn bên dưới có tiền tố `/api/v1`.

## Quy ước chung

- Mọi endpoint của module `resume` yêu cầu đăng nhập bằng JWT. API `/resumes/**` còn yêu cầu role `JOB_SEEKER`; API `/admin/resume-templates/**` yêu cầu quyền `resume_template_manage`. Quyền truy cập API file liên quan được nêu ở mục 4.
- Các thao tác thành công hiện trả HTTP `200`, kể cả `POST` và `DELETE`. Body dùng `ApiResponse<T>`: `{ "data": ..., "message": "...", "statusCode": 200, "success": true }`. Khi không có dữ liệu, thuộc tính `data` có thể vắng mặt.
- Mọi API tìm kiếm danh sách dùng `POST .../search` với JSON body. Body có thể bỏ qua để dùng mặc định `page: 0`, `size: 20`; `size` tối đa 100. `data` là `PageResponse<T>` gồm `items`, `page`, `size`, `totalItems`, `totalPages`, `first`, `last`.
- Mỗi CV chỉ giữ **một bản nội dung hiện tại**; lưu là ghi đè, không giữ lịch sử và không có số version. Hai nơi cùng lưu thì lần lưu sau thắng.
- Bản CV đã nộp vào đơn ứng tuyển được chụp lại (snapshot) trong đơn, nên sửa CV sau khi nộp không làm đổi CV mà nhà tuyển dụng thấy. Xem `application-api.md`.
- Các API xem/sửa CV kiểm tra chủ sở hữu. Mỗi ứng viên có tối đa **20 CV chưa xóa**.
- Các danh sách nội dung (`links`, `experiences`, ...) được ghi lần lượt theo mảng request và trả lại theo cùng thứ tự. Không có trường thứ tự riêng; template được liệt kê theo `id`.
- `id` trong DTO của từng dòng nội dung là ID dòng được trả về. Mỗi lần lưu, backend xóa toàn bộ dòng cũ của CV rồi tạo lại theo request, nên `id` thay đổi sau mỗi lần lưu và **không dùng `id` trong request**. Không có API cập nhật riêng một dòng con.

## 1. Danh mục cho editor

| Method | Endpoint | Tác dụng | Response `data` |
| --- | --- | --- | --- |
| `POST` | `/resume-templates/search` | Tìm template đang bật để ứng viên chọn khi tạo CV; sắp theo `id`. Body: `ResumeTemplateFilterRequest`. | `PageResponse<ResumeTemplateSummaryResponse>` |
| `GET` | `/resume-templates/{id}` | Xem chi tiết một template đang bật, kèm `templateHtml` của revision hiện tại. Template đã tắt hoặc không tồn tại trả `404` (`RESUME_TEMPLATE_NOT_FOUND`). | `ResumeTemplateResponse` |
| `POST` | `/resume-sections/search` | Tìm đầu mục CV cố định và giới hạn số dòng để dựng editor. Body: `ResumeSectionFilterRequest`. | `PageResponse<ResumeSectionResponse>` |

`ResumeTemplateResponse` gồm `id`, `code`, `name`, `nameEn`, `description`, `descriptionEn`, `active`, `revisionId`, `revisionNo`, `templateHtml`, `thumbnailFileId`, `createdAt`. Các trường revision có thể là `null` nếu template chưa có revision hiện tại.

`ResumeTemplateSummaryResponse` (dùng cho API search) có cùng các trường nhưng **không có `templateHtml`**; lấy HTML qua API chi tiết.

`thumbnailUrl` ưu tiên ảnh admin upload qua `thumbnailFileId`. Với revision 1 hoặc 2 của bốn template CV dựng sẵn mới, nếu chưa upload thumbnail thì API trả URL PNG dựng sẵn tại `/resume-template-previews/{code}.png`.

`ResumeSectionResponse` gồm `code`, `name`, `nameEn`, `kind` (`SYSTEM`/`GENERIC`), `required`, `maxItems`. Các mã hiện tại: `PERSONAL`, `SUMMARY`, `EXPERIENCE`, `EDUCATION`, `SKILL`, `PROJECT`, `CERTIFICATE`, `LANGUAGE`, `ACTIVITY`, `AWARD`, `INTEREST`, `REFERENCE`, `ADDITIONAL_INFO`. Chỉ `PERSONAL` có `required = true`. Năm mã cuối là `GENERIC` và dùng `sectionItems` trong request lưu CV.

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

`templateHtml` là chuỗi HTML bắt buộc và được lưu nguyên bản. Backend không kiểm tra cấu trúc hoặc marker trong HTML. `thumbnailFileId`, nếu có, phải trỏ đến file ảnh hợp lệ và không phải ảnh đại diện CV (`RESUME_AVATAR`).

## 3. CV của ứng viên

Toàn bộ nhóm này yêu cầu role `JOB_SEEKER`; `id` trên URL là ID CV của chính người gọi.

| Method | Endpoint | Request body | Response `data` | Tác dụng |
| --- | --- | --- | --- | --- |
| `POST` | `/resumes/search` | `ResumeFilterRequest` | `PageResponse<ResumeSummaryResponse>` | Tìm CV chưa xóa của người gọi, mới cập nhật trước. |
| `POST` | `/resumes` | `CreateResumeRequest` | `ResumeDetailResponse` | Tạo CV từ template đã chọn; lấy họ tên/email ban đầu từ tài khoản. CV đầu tiên được đặt làm CV chính. |
| `GET` | `/resumes/{id}` | Không có | `ResumeDetailResponse` | Xem CV cùng toàn bộ nội dung hiện tại để mở editor. |
| `PATCH` | `/resumes/{id}/title` | `RenameResumeRequest` | `ResumeDetailResponse` | Đổi tên CV; chỉ sửa metadata, không đụng nội dung. |
| `PATCH` | `/resumes/{id}/primary` | Không có | `ResumeDetailResponse` | Đặt CV này làm CV chính; bỏ trạng thái chính của CV trước đó. |
| `POST` | `/resumes/{id}/duplicate` | `DuplicateResumeRequest` hoặc không có body | `ResumeDetailResponse` | Nhân bản nội dung hiện tại thành một CV khác; tính vào giới hạn 20 CV. |
| `DELETE` | `/resumes/{id}` | Không có | Không có `data` | Xóa mềm CV. Nếu xóa CV chính, chọn CV còn lại làm CV chính. |
| `PUT` | `/resumes/{id}` | `UpdateResumeRequest` | `ResumeDetailResponse` | Ghi đè toàn bộ nội dung và HTML CV. |
| `POST` | `/resumes/import` | `multipart/form-data`, part `file` | `ResumeDetailResponse` | Tạo CV mới từ file CV có sẵn (PDF/DOCX) do AI đọc, lưu kèm file gốc. CV có `html = null` cho đến khi editor lưu, nhưng vẫn có thể chọn để ứng tuyển. Xem mục “Tạo CV từ file có sẵn”. |

### Body của nhóm CV

Các body tìm kiếm đều có `page` (bắt đầu từ 0) và `size` (1–100). Filter bổ sung:

| Request tìm kiếm | Filter |
| --- | --- |
| `ResumeTemplateFilterRequest` | `keyword` tìm theo mã/tên template; `active` lọc trạng thái ở API admin. API ứng viên luôn chỉ trả template đang bật. |
| `ResumeSectionFilterRequest` | `keyword` tìm theo mã/tên đầu mục; `kind` là `SYSTEM` hoặc `GENERIC`. |
| `ResumeFilterRequest` | `keyword` tìm trong tên CV; `primary` lọc CV chính; `templateCode` lọc mã template CV đang dùng. |

Ví dụ:

```http
POST /api/v1/resumes/search
Content-Type: application/json

{"keyword":"backend","primary":true,"page":0,"size":20}
```

```json
{
  "data": {
    "items": [{"id":12,"title":"CV Backend","primary":true,"templateCode":"basic","lastSavedAt":"2026-10-06T08:00:00Z"}],
    "page":0,"size":20,"totalItems":1,"totalPages":1,"first":true,"last":true
  },
  "statusCode":200,
  "success":true
}
```

- `CreateResumeRequest`: `title` bắt buộc, tối đa 150 ký tự; `templateRevisionId` tùy chọn (thiếu thì dùng revision hiện tại của template mã `basic`).
- `RenameResumeRequest`: `title` bắt buộc, tối đa 150 ký tự.
- `DuplicateResumeRequest`: `title` tùy chọn. Nếu không gửi hoặc để trống, tên mới là tên gốc cộng ` (bản sao)`.
- `UpdateResumeRequest`: `templateRevisionId`, `html`, `profile` là bắt buộc. Các mảng nội dung có thể bỏ qua hoặc gửi `[]`. Gửi toàn bộ nội dung khi cập nhật; mảng bị bỏ qua được lưu thành rỗng. Ngôn ngữ của nội dung do người dùng tự viết.

Ví dụ tạo và lưu CV:

```http
POST /api/v1/resumes
Content-Type: application/json

{"title":"CV Backend","templateRevisionId":3}
```

Response tạo CV có `version.html = null` và `version.templateHtml` để frontend mở bản mẫu. Sau khi người dùng chỉnh, lưu bằng:

```http
PUT /api/v1/resumes/12
Content-Type: application/json

{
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

Response là CV sau khi lưu; `lastSavedAt` được cập nhật.

### Dữ liệu trả về

| Response | Trường chính | Khi nào dùng |
| --- | --- | --- |
| `ResumeSummaryResponse` | `id`, `title`, `primary`, `templateCode`, `resumeSource`, `avatarFileId`, `avatarUrl`, `lastSavedAt` | Trang danh sách CV; cũng dùng trong danh sách CV đủ điều kiện ứng tuyển. |
| `ResumeDetailResponse` | `id`, `title`, `primary`, `resumeSource`, `avatarFileId`, `avatarUrl`, `createdAt`, `lastSavedAt`, `version`, `sourceFile` | Sau tạo, mở, sửa tên, đặt chính, nhân bản, lưu. |
| `ResumeContentResponse` (trường `version` ở trên) | `templateRevisionId`, `html`, `templateHtml`, `sectionDefinitions`, `profile` và các mảng nội dung | Mở editor; cũng là DTO của CV đã nộp trong đơn ứng tuyển. |

`lastSavedAt` là thời điểm CV được sửa gần nhất, kể cả đổi tên hoặc đặt CV chính. `templateHtml` trong `ResumeContentResponse` chỉ có giá trị khi CV chưa có `html` riêng (CV vừa tạo, chưa lưu lần nào). `sectionDefinitions` chỉ là metadata suy ra từ các marker `data-section-code` đã biết, nếu HTML có marker; danh sách này không dùng để chấp nhận hoặc từ chối dữ liệu lưu.

`resumeSource` có hai giá trị: `BUILDER` cho CV tạo bằng `POST /resumes` (kể cả CV nhân bản), `UPLOADED` cho CV tạo từ `POST /resumes/import`. Giá trị được giữ khi sửa nội dung/đổi tên; CV import cũ được nhận diện từ `source_file_id` trong migration. `avatarFileId` và `avatarUrl` là ảnh đại diện của CV hiện tại, hoặc `null` nếu chưa gắn ảnh. Trong chi tiết, hai trường này cũng nằm ở `version.profile.avatarFileId` và `version.avatarUrl` để editor tiếp tục dùng như trước. URL ảnh tải được mà không cần đăng nhập.

`resumeSource` của CV cho biết cách CV được tạo. Trường cùng tên trong đơn ứng tuyển cho biết dạng CV đã nộp; CV import dù chưa lưu trong editor vẫn được nộp theo luồng `BUILDER` của đơn.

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

Lưu ý hiện trạng: các chuỗi ngắn trong dòng nội dung được `trim` khi ghi database. Nhóm `sectionItems` có `items: []` không tạo dòng trong bảng con, nên nhóm rỗng đó sẽ không xuất hiện khi đọc lại CV.

### Tạo CV từ file có sẵn

Luồng phía backend:

1. Kiểm tra còn chỗ (tối đa 20 CV). Hết chỗ thì trả `RESUME_LIMIT_EXCEEDED` ngay, không gọi AI.
2. Kiểm tra file: chỉ `.pdf`/`.docx` thật (đọc byte đầu file), tối đa 5MB.
3. Lấy text: PDF đọc ngay trong backend bằng PDFBox; DOCX qua core-ai `file/read`. PDF không đi qua core-ai vì core-ai làm rơi một số dòng của CV xuất từ TopCV.
4. Gemini trích xuất JSON, backend chuẩn hóa theo luật lưu CV. Bước này mất khoảng 8–30 giây; FE nên hiện trạng thái “Đang đọc CV…”.
5. Trong một transaction ngắn: lưu file gốc (loại `resume-source`, có thể tải bằng file API), tạo CV với template `basic`, tên CV là tên file bỏ đuôi, đổ nội dung đã đọc, `html = null`.

Luồng FE:

1. Người dùng chọn file. FE gọi `POST /resumes/import` (part `file`).
2. Response là CV vừa tạo, giống `POST /resumes`: `version.html = null`, `version.templateHtml` là bố cục mẫu, nhưng `profile` và các mảng nội dung đã có dữ liệu. FE mở editor như với CV mới tạo và báo người dùng kiểm tra lại.
3. Người dùng sửa, FE dựng `html` rồi lưu bằng `PUT /resumes/{id}` như bình thường.
4. `sourceFile` là file gốc người dùng đã upload, dùng để xem/tải lại qua `GET /files/{sourceFile.id}/download`. Đây là file để đối chiếu, không phải CV: sau khi sửa trong editor, nội dung CV có thể khác file này.

CV import có thể dùng để ứng tuyển ngay cả khi `html` còn `null`. Đơn lưu snapshot của dữ liệu đã AI tách và revision template; khi xem CV đã nộp, backend trả `templateHtml` cùng profile/các mục để render. File PDF/DOCX gốc chỉ dùng để người dùng đối chiếu, không được gửi trực tiếp cho nhà tuyển dụng. FE vẫn nên cho người dùng xem lại nội dung trước khi nộp.

```http
POST /api/v1/resumes/import
Content-Type: multipart/form-data; boundary=...

file=<BUI-DUY-TUNG-TopCV.vn-301026.231511.pdf>
```

```json
{
  "data": {
    "id": 5,
    "title": "BUI-DUY-TUNG-TopCV.vn-301026.231511",
    "primary": false,
    "resumeSource": "UPLOADED",
    "avatarFileId": null,
    "avatarUrl": null,
    "createdAt": "2026-10-31T02:03:05Z",
    "lastSavedAt": "2026-10-31T02:03:05Z",
    "version": {
      "templateRevisionId": 2,
      "html": null,
      "templateHtml": "<div class=\"cv-page\" data-cv-format=\"1\">...</div>",
      "profile": {"fullName":"BÙI DUY TÙNG","headline":"Java Back-End Developer","email":"tungbd2004@gmail.com","phone":"0362605011","dateOfBirth":"2004-02-11","locationText":"Hà Nội","addressDetail":"Chùa Láng, Láng Thượng, Đống Đa, Hà Nội","summary":"- Mục tiêu ngắn hạn: ...\n- Mục tiêu dài hạn: ..."},
      "links": [{"id":31,"label":"GitHub","url":"https://github.com/tungbd2004"}],
      "experiences": [{"id":40,"companyName":"Techmely Team","position":"Thành viên","startDate":"2024-12-11","endDate":null,"current":true,"description":"- Tham gia phát triển backend dự án Ant- Okrs về Objecive và KeyResult.\n- Hỗ trợ fix bug và cải thiện hiệu năng API."}],
      "educations": [{"id":12,"schoolName":"Học viện Công nghệ Bưu Chính Viễn Thông","major":"Công nghệ phần mềm","gpa":3.2,"gpaScale":4,"startDate":"2022","current":true,"description":"- GPA: 3.2/4.0 (21/09/2025)"}],
      "skills": [{"id":100,"name":"Java"},{"id":101,"name":"Spring boot"},{"id":102,"name":"Thuyết trình"}],
      "projects": [{"id":8,"name":"Book Shop API","role":"Thành viên","url":"https://github.com/tungbd2004/Book-shop-backend","current":false,"description":"- Xây dựng hệ thống Authentication & Authorization (Spring Security, JWT)."}],
      "certificates": [],
      "languages": [{"id":6,"languageName":"Tiếng anh","certificateName":"TOEIC","score":"840"}],
      "sectionItems": [],
      "sectionDefinitions": [...]
    },
    "sourceFile": {"id":1,"filePath":"https://.../api/v1/files/1/download","type":"resume-source","fileName":"BUI-DUY-TUNG-TopCV.vn-301026.231511.pdf","key":"resume-source/BUI-DUY-TUNG-TopCV.vn-301026.231511.pdf"}
  },
  "message": "Tạo CV từ file thành công",
  "statusCode": 200,
  "success": true
}
```

`sourceFile` có ở mọi `ResumeDetailResponse` (tạo, xem, lưu, đổi tên…) của CV import; CV tạo bằng `POST /resumes` hoặc nhân bản có `sourceFile = null`. URL tải file gốc có thể truy cập mà không cần đăng nhập.

CV import không tự tách ảnh đại diện từ PDF/DOCX, nên avatar ban đầu là `null`. Muốn thêm ảnh, FE upload `type=resume-avatar` rồi gửi id qua `profile.avatarFileId` khi lưu CV.

Nội dung đã được chuẩn hóa theo đúng luật lưu: cắt độ dài, ngày về `YYYY`/`YYYY-MM`/`YYYY-MM-DD`, bỏ email/điện thoại/URL sai, GPA chỉ giữ thang 4 hoặc 10, giới hạn số dòng mỗi mục, `sectionItems` chỉ có các mã `GENERIC`, `avatarFileId` luôn `null`. Dòng thiếu tên chính (tên công ty, tên trường, tên dự án…) bị bỏ. CV không ghi họ tên/email thì lấy từ tài khoản. Kinh nghiệm không ghi chức danh được lưu với `position = null`; `PUT` vẫn bắt buộc `position` nên FE cần bắt người dùng điền trước khi lưu. `description` là văn bản thường, mỗi ý một dòng bắt đầu bằng `- `, giữ đủ các ý của CV. `position`/`role` lấy đúng chữ trong CV (ví dụ “Thành viên”), AI không tự đặt chức danh. Ghi chú học vấn không có trường riêng (ví dụ ngày chốt GPA) nằm trong `educations[].description`. `skills` chỉ gồm tên kỹ năng ngắn (tối đa khoảng 4 từ): kỹ năng chuyên môn giữ đúng chữ CV, danh sách như “Docker, Redis” tách thành từng kỹ năng; kỹ năng mềm viết thành câu được rút về tên, ví dụ “Khả năng thuyết trình tốt, có thể giao tiếp trước đám đông” thành “Thuyết trình” và “Giao tiếp trước đám đông”.

AI có thể đọc sai, nên FE luôn cho người dùng xem lại trước khi lưu. File ảnh hoặc PDF scan không có chữ thì trả `400 RESUME_IMPORT_UNREADABLE`. Lỗi đọc file/AI xảy ra trước khi tạo CV, nên không để lại CV hay file rác.

## 4. API file dùng cùng CV

Các API này thuộc module `file`, nhưng frontend CV dùng để lấy `avatarFileId` và `thumbnailFileId`:

| Method | Endpoint | Tác dụng |
| --- | --- | --- |
| `POST` | `/files/upload` | Upload `multipart/form-data` gồm part `file` và `type`. Với avatar CV, gửi `type=resume-avatar` (JPG/PNG), rồi dùng `data.id` trong `profile.avatarFileId`. Với ảnh thumbnail template, admin upload ảnh phù hợp và dùng `data.id` trong `thumbnailFileId`. |
| `GET` | `/files/{id}` | Đọc metadata của file; endpoint yêu cầu đăng nhập, nhưng avatar CV và file CV gốc (`resume-source`) không giới hạn theo chủ sở hữu. URL tải file của hai loại này có thể dùng mà không cần đăng nhập. |
| `GET` | `/files/{id}/download` | Xem/tải nội dung file; avatar CV và file CV gốc (`resume-source`, lấy id từ `sourceFile.id` của CV import) có thể truy cập mà không cần đăng nhập. |

## 5. Lỗi thường gặp

| HTTP | Tình huống |
| --- | --- |
| `400` | Body thiếu/sai định dạng; HTML hoặc mã đầu mục không hợp lệ; dữ liệu dòng vượt giới hạn; ngày/URL/avatar không hợp lệ; vượt 20 CV. |
| `401` / `403` | Chưa đăng nhập hoặc thiếu role/quyền của nhóm API. |
| `404` | CV không thuộc người gọi hoặc template không tồn tại ở các thao tác quản trị. |
| `409` | Tạo template có `code` trùng. |
| `400` (`/resumes/import`) | `RESUME_LIMIT_EXCEEDED` (đã đủ 20 CV), `FILE_REQUIRED`, `FILE_TYPE_INVALID` (không phải PDF/DOCX thật), `FILE_SIZE_EXCEEDED` (quá 5MB), `RESUME_IMPORT_UNREADABLE` (file hỏng, ảnh scan, không có chữ). |
| `503` (`/resumes/import`) | `RESUME_IMPORT_UNAVAILABLE`: core-ai/Gemini lỗi, quá giờ hoặc chưa cấu hình `LLM_BASE_URL`/`LLM_API_KEY`. |

Các trường `message` và `errors` trong body lỗi do `GlobalExceptionHandler` và hệ thống i18n chung tạo ra.
