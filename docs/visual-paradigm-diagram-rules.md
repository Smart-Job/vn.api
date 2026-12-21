# Quy tắc vẽ sơ đồ Visual Paradigm (VP) cho đồ án Smart Job

File này tổng hợp mọi quy tắc và kinh nghiệm khi vẽ sơ đồ UML bằng Visual Paradigm cho dự án này. Phiên làm việc mới đọc file này là đủ để làm tiếp, không cần lịch sử chat cũ.

Các file liên quan:

| File | Vai trò |
| --- | --- |
| `docs/visual-paradigm-diagram-rules.md` | File này: quy tắc và cách làm |
| `.claude/skills/diagram/SKILL.md` | Skill `/diagram`: sinh mã PlantUML để dán vào VP. Nằm trong `.claude/` nên **bị `.gitignore` bỏ qua**, chỉ có trên máy người dùng |
| `docs/visual-paradigm-erd-topics.md` | 9 đoạn mô tả ERD (tiếng Anh, rút gọn) cho ô Topic của VP AI |
| `tools/visual-paradigm/vp_relayout.py` | Script xếp lại bố cục mọi Use Case Diagram trong file `.vpp` |
| `tools/visual-paradigm/vp_preview.py` | Script dựng ảnh SVG xem trước từ file `.vpp` để tự kiểm tra |
| `D:\DoAN\VP\` | Thư mục project VP của người dùng (ngoài repo) |

---

## 1. Người dùng muốn gì

- Người dùng viết tiếng Việt, làm đồ án tốt nghiệp. Sơ đồ dùng **nhãn tiếng Việt**.
- Sơ đồ phải **bám đúng code**: mỗi use case ứng với API thật. Không bịa chức năng.
- Sơ đồ phải **to, thoáng, không có gì đè lên nhau**: hình, đường nối và nhãn «include»/«extend» đều không được chồng nhau. Người dùng đã nhiều lần phàn nàn sơ đồ "xấu", "bé", "đè lên nhau".
- Khi gọi `/diagram`, chỉ trả **mã PlantUML ở chat** để dán vào VP. Không tạo file `.puml`, không tự vẽ PNG/SVG.
- Không tự vẽ sơ đồ bằng SVG/HTML thay cho VP. Người dùng cần **file VP thật** (`.vpp`) hoặc mã để VP vẽ.

---

## 2. Ba cách đưa sơ đồ vào VP

| Cách | Khi nào dùng | Ghi chú |
| --- | --- | --- |
| A. VP **AI Diagram Generation**: dán mô tả chữ vào ô **Topic** | Tạo nhanh bản nháp | AI của VP **tự thêm hoặc đảo quan hệ**, và xếp hình rất lộn xộn. Luôn phải kiểm tra lại (mục 7) |
| B. Mã **PlantUML** (skill `/diagram`) | Muốn kiểm soát đúng nội dung | Chưa kiểm chứng VP có giữ bố cục của PlantUML hay không |
| C. **Sửa trực tiếp file `.vpp`** bằng script | Sơ đồ đã có trong VP nhưng bố cục xấu | Cách đã làm thành công. Chi tiết ở mục 5 và 6 |

Quy trình nên làm: dùng A hoặc B để có sơ đồ trong VP → người dùng lưu project → chạy C để xếp lại bố cục → người dùng mở file mới kiểm tra.

### Cách D (tốt nhất, dùng từ 11/11/2026): sinh XML rồi để chính VP tạo `.vpp`
VP 18.0 cài ở `C:\Program Files\Visual Paradigm 18.0` có sẵn công cụ dòng lệnh. Không sửa tay file `.vpp`, nên không có nguy cơ hỏng file.

1. Mô tả sơ đồ trong JSON: `tools/visual-paradigm/smartjob-usecases.json` (15 sơ đồ, xem định dạng ở đầu `vp_generate.py`).
2. Chạy: `bash tools/visual-paradigm/vp_build.sh <spec.json> tools/visual-paradigm/template-simple.xml <thư mục làm việc> <file .vpp mới>`.
   - `vp_generate.py` tự xếp bố cục (như mục 6) và sinh XML dạng "simple" của VP.
   - `com.vp.cmd.ImportXML` nhập XML vào một project mới, VP tự ghi `.vpp`.
   - `com.vp.cmd.ExportDiagramImage` cho VP vẽ ảnh PNG thật của từng sơ đồ để kiểm tra.
3. Mở ảnh trong `<thư mục làm việc>/img/` ra xem từng sơ đồ trước khi giao.

Bẫy đã gặp và đã xử lý trong script:
- **Tên sơ đồ tiếng Việt** truyền thẳng qua tham số dòng lệnh Windows bị hỏng ký tự → truyền qua file danh sách UTF-8 (`-diagram @names.txt`) và `-Dfile.encoding=UTF-8`. Không dùng `"*"`, vì Java launcher trên Windows tự mở rộng thành tên file.
- **Project nhiều sơ đồ:** `-out` là thư mục, VP đặt tên ảnh theo tên sơ đồ.
- **Tên trùng:** VP tự đổi thành "Người tìm việc2"... nếu nhiều actor/system cùng tên ở cùng cấp → mỗi sơ đồ bọc phần tử trong một `Package` riêng.
- **Khung bao (X/Y/Width/Height) của đường nối:** phải có lề 10px. Khung cao 1px làm VP cắt mất đầu mũi tên.
- **`RequestRebuild="true"`:** làm VP vẽ lại đường nối lung tung, nên giữ `false`.
- **Extend:** VP lưu `From` = use case gốc, `To` = use case mở rộng, và vẽ mũi tên ở đầu `From`. Script tự đảo, nên trong JSON viết theo chuẩn UML: `["mở rộng", "gốc"]`.
- **Generalization:** cũng lưu `From` = cha. Trong JSON viết `["con", "cha"]`.
- **Ảnh xuất bằng dòng lệnh** có chữ "evaluation copy" vì bản CLI chạy chế độ dùng thử. Không ảnh hưởng tới file `.vpp`. Ảnh cho báo cáo nên xuất từ VP giao diện.
- **Nền ảnh:** dùng `-type png_with_background`, nếu không nền trong suốt sẽ đen khi xem.

### Lỗi VP AI hay gặp
`{"error": "Unable to connect to AI service or unexpected error: Cannot read properties of undefined (reading 'function')"}`

- Đây là lỗi bên dịch vụ AI của VP: AI không trả về kết quả và code JavaScript của VP không xử lý trường hợp đó. Không phải lỗi trong code dự án.
- Cách thử: dán đoạn rất ngắn `A users table and an orders table. One user has many orders.`
  - **Vẫn lỗi:** do tài khoản, bản quyền, mạng/VPN hoặc dịch vụ VP. Đăng nhập lại, kiểm tra **Help → License**, đổi mạng.
  - **Vẽ được:** do mô tả quá dài hoặc nhiều ký hiệu. Rút gọn lại theo mục 3.3.

---

## 3. Quy tắc nội dung sơ đồ

### 3.1 Actor
- **Tên cố định:** "Người tìm việc" (job seeker), "Nhà tuyển dụng" (doanh nghiệp/employer), "Quản trị viên" (admin). **Không dùng "Khách"**.
- **Chỉ đưa vào actor có tham gia trực tiếp** ít nhất một use case của sơ đồ. Actor không liên quan thì bỏ.
- **Actor chung "Người dùng":** chỉ dùng khi cả 3 role dùng chung đúng các use case đó (ví dụ cập nhật hồ sơ cá nhân). Khi đó vẽ 3 role con kế thừa "Người dùng", và use case chỉ nối với "Người dùng".
  - Trong PlantUML viết cha trước cho dễ đọc: `NguoiDung <|-- NguoiTimViec`. Đầu tam giác rỗng nằm ở phía cha.
  - Các trường hợp khác thì nối thẳng từng role với use case của nó, không thêm actor cha.
- **Dịch vụ ngoài** đặt bên phải, tên bắt đầu bằng "Dịch vụ": "Dịch vụ Email", "Dịch vụ Google", "Dịch vụ AI". Script ở mục 6 dựa vào tiền tố "Dịch vụ" để đặt actor sang phải.

### 3.2 Use case
- **Nhãn:** ngắn, tối đa 5–6 từ, tiếng Việt.
- **Tối đa 12 phần tử** (actor + use case) mỗi sơ đồ. Nếu người dùng yêu cầu gộp nhiều chức năng, gom bớt use case nhỏ và ghi rõ đã gom hoặc bỏ gì.
- **QUY TẮC HIỆN HÀNH (bản v7, 11/11/2026, người dùng đưa mẫu "Quản lý dataset" trong báo cáo):**
  - Mỗi sơ đồ chi tiết: **module là use case cha** nối với actor. Mọi chức năng con `<<extend>>` vào cha, mũi tên chỉ vào cha.
  - **Chức năng cần đăng nhập phải `<<include>>` "Đăng nhập"**:
    - Cả module cần đăng nhập: use case cha include "Đăng nhập" một lần.
    - Module có phần công khai (UC17 trợ lý AI, UC18 gợi ý việc làm): chỉ chức năng con cần đăng nhập mới include.
    - UC03 "Đăng nhập" là chính use case cha: "Đăng nhập bằng Google" và "Đăng xuất" extend vào nó.
  - **Chỉ vẽ chức năng người dùng thao tác trực tiếp (bản v8, 12/11/2026).** Không vẽ bước kiểm tra hay xử lý chạy ngầm của hệ thống. Ví dụ đã bỏ:
    - kiểm tra email, mã số thuế, điều kiện ứng tuyển, trùng lịch, công ty đã xác minh;
    - gửi email xác thực, tạo hồ sơ công ty trống, trừ lượt đăng tin, thu hồi phiên;
    - chấm CV / rà soát rủi ro / trích xuất / đánh giá phù hợp bằng AI;
    - tạo phòng họp, ghi nhận sự kiện cuộc gọi, IPN VNPay, kích hoạt gói;
    - nhận thông báo / tin nhắn thời gian thực, nhận email.
  - Dịch vụ ngoài chỉ chạm vào bước đã bỏ thì nối lại vào chức năng kích hoạt nó (Email → Xác thực email, AI → Nhập CV từ file / Gợi ý theo CV, VideoSDK → Tham gia phòng phỏng vấn), hoặc bỏ luôn.
  - Danh sách bỏ nằm ở `HIDDEN` trong `smartjob-spec.py`.
  - Include nội bộ của chức năng con vẫn giữ (ví dụ "Tạo CV từ mẫu" include "Chọn mẫu CV"), vẽ ở cột thứ 3.
  - **UC00 tổng quan không vẽ include "Đăng nhập"**: 20 đường làm sơ đồ không đọc được. Có thể thêm lại nếu người dùng yêu cầu.
  - `smartjob-spec.py` hàm `M()` tự chuyển danh sách chức năng sang cấu trúc cha/extend; bố cục xếp cột theo độ sâu quan hệ (`vp_generate.layout`).
  - Các quy tắc v4–v6 bên dưới về "không include Đăng nhập" **đã bị thay thế**; quy tắc không ghi văn bản vào use case vẫn giữ.
- **Chức năng cần đăng nhập (quy tắc mới từ bản v4, 11/11/2026, theo góp ý review người dùng gửi):**
  - **KHÔNG vẽ `<<include>>` tới "Đăng nhập".** Đăng nhập là điều kiện trước, không phải bước làm lại mỗi lần.
  - Chỉ có **một** use case "Đăng nhập" dùng chung cho 3 vai trò, nằm ở UC03.
  - **Không ghi bất kỳ văn bản nào vào use case trong file VP** (từ bản v6). Có Documentation hay Pre-conditions thì VP đều hiện biểu tượng ghi chú nhỏ dưới hình trên giao diện, người dùng không muốn. Tiền điều kiện và ghi chú chỉ nằm trong `tools/visual-paradigm/smartjob-spec.py`, dùng để viết đặc tả use case trong báo cáo.
  - (Bản v5, đã bỏ) Điều kiện ghi vào trường **Pre-conditions** của từng use case: "Tiền điều kiện: đã đăng nhập với vai trò …", ghi chú khác viết sau "Ghi chú:".
  - **Không ghi vào Documentation:** use case có Documentation thì VP hiện một biểu tượng tờ giấy nhỏ dưới hình trên giao diện. Biểu tượng này không hiện trong ảnh xuất bằng dòng lệnh, nên không kiểm tra được qua ảnh.
  - Quy tắc cũ (include "Đăng nhập" ở mọi chức năng) đã bị bỏ.
- **Chức năng công khai** (tìm tin, tìm công ty, chat trợ lý AI, xem việc làm gợi ý): dùng actor **"Khách"**. "Người tìm việc" kế thừa "Khách" (`gen: [NTV, KH]`).
- **Chấm CV bằng AI là xử lý tự động** (`ApplicationAiAssessmentListener` khi nộp đơn hoặc đổi CV):
  - Không use case nào include nó.
  - Ghi vào mô tả của "Nộp đơn" và "Đổi CV".
  - Trong UC14, "Chấm CV bằng AI" chỉ nối với "Dịch vụ AI".
- **Thao tác quá nhỏ** (tải ảnh đại diện, tải logo): ghi vào mô tả, không vẽ oval riêng.
- **Kiểm duyệt tin (UC25) có cả Duyệt và Từ chối** theo API backend (`/admin/posts/{id}/approve`, `/reject`), dù trang admin hiện chưa gọi hai API này.
- **include/extend:** chỉ dùng khi thật cần. Đúng chiều UML:
  - include: từ use case gốc → use case được include (`DangTin ..> DangNhap : <<include>>`).
  - extend: từ use case mở rộng → use case gốc (`TaiAnh ..> CapNhatHoSo : <<extend>>`).
- **Bám code:** đọc controller/service trước khi vẽ. Ghi kèm bảng "Use case → API" khi trả lời.

### 3.3 Mô tả cho ô Topic của VP AI (cách A)
- Viết câu tiếng Anh thường. Không dùng ký hiệu `->`, `[...]`, `PK/FK`.
- Ngắn: tối đa khoảng 8 bảng hoặc 8 use case, mỗi quan hệ một câu ("One user has many resumes.").
- Thêm câu bố cục: "Place user actors on the left and external systems on the right, all use cases inside one system boundary named "Hệ thống tuyển dụng"." AI không phải lúc nào cũng làm theo.
- Nhãn tiếng Việt đặt trong ngoặc kép: `Actor "Nhà tuyển dụng" can: "Đăng tin tuyển dụng"`.
- Mẫu ERD có sẵn trong `docs/visual-paradigm-erd-topics.md`.

### 3.4 Mã PlantUML (cách B, skill `/diagram`)
Phần đầu mỗi khối mã luôn khai báo khoảng cách và độ rộng:

```text
@startuml
skinparam defaultFontName Arial
skinparam defaultFontSize 13
skinparam shadowing false
skinparam ArrowColor #444444
skinparam nodesep 60
skinparam ranksep 90
skinparam padding 8
skinparam wrapWidth 160
```

- **Ý nghĩa các tham số:**
  - `nodesep`: khoảng cách giữa các hình cùng hàng.
  - `ranksep`: khoảng cách giữa các cột (với `left to right direction`).
  - `padding`: lề trong mỗi hình.
  - `wrapWidth`: độ rộng nhãn trước khi xuống dòng.
  - Sơ đồ nhiều include thì tăng `nodesep`/`ranksep` lên khoảng 70–80 và 110–130.
- **Use case diagram:** `left to right direction`, use case nằm trong `rectangle "Hệ thống tuyển dụng" { ... }`.
- **Giữ thứ tự xếp dọc:** dùng `A -[hidden]down- B`.
- **Tránh cú pháp VP có thể không hiểu:** không dùng `!theme`, `!include`, macro. Nếu VP báo lỗi khi dán, bỏ hết dòng `skinparam`.
- **Kiểm tra trước khi gửi:** mọi alias dùng trong quan hệ phải được khai báo. Mỗi khối mở bằng `@startuml`, đóng bằng `@enduml`.

---

## 4. Nội dung đã chốt theo code (tính đến 11/11/2026)

Dùng các bảng này làm nguồn đúng khi vẽ lại. Đường dẫn API đều có tiền tố `/api/v1`.

### 4.1 Đăng ký, xác thực, đăng nhập
| Use case | Actor | API |
| --- | --- | --- |
| Đăng ký người tìm việc | Người tìm việc | `POST /auth/register` (include "Xác thực email") |
| Đăng ký nhà tuyển dụng | Nhà tuyển dụng | `POST /auth/employer/register` (include "Xác thực email"; tự tạo công ty trống) |
| Xác thực email | (Dịch vụ Email) | `GET /auth/verify-email` |
| Đăng nhập | cả 3 role | `/auth/login`, `/auth/employer/login`, `/auth/admin/login` |
| Đăng nhập bằng Google | Người tìm việc (Dịch vụ Google) | `POST /auth/google` (chỉ job seeker) |

Quản trị viên không có chức năng đăng ký. Backend chưa có chức năng quên mật khẩu.

### 4.2 Cập nhật thông tin người dùng (dùng actor chung "Người dùng" + 3 role con)
| Use case | API |
| --- | --- |
| Xem hồ sơ cá nhân | `GET /users/me` |
| Cập nhật thông tin cá nhân | `PATCH /users/me` (họ tên, số điện thoại, ngày sinh, ảnh đại diện; không đổi được email) |
| Tải lên ảnh đại diện (extend "Cập nhật thông tin cá nhân") | `POST /files/upload`, loại `AVATAR` |
| Đổi mật khẩu | `POST /auth/change-password` |
| Đổi ngôn ngữ hiển thị | `PATCH /users/me/settings` |

### 4.3 Tạo công ty và xác minh nhà tuyển dụng
| Use case | Actor | API |
| --- | --- | --- |
| Cập nhật hồ sơ công ty | Nhà tuyển dụng | `PUT /employer/company` |
| Nộp giấy phép kinh doanh (include "Tải lên tài liệu") | Nhà tuyển dụng | `POST /employer/company/business-registration` |
| Xem trạng thái xác minh | Nhà tuyển dụng | `GET /employer/company` |
| Xem hồ sơ xác minh | Quản trị viên | `GET /admin/company-verification-requests`, `/{requestId}` |
| Duyệt / Từ chối yêu cầu xác minh | Quản trị viên | `POST .../{requestId}/approve`, `/reject` |
| Duyệt, từ chối hồ sơ mới nhất hoặc thu hồi xác minh | Quản trị viên | `PATCH /admin/companies/{companyId}/verification-status` (PENDING → VERIFIED hoặc REJECTED, REJECTED → VERIFIED khi duyệt lại hồ sơ bị từ chối, VERIFIED → REJECTED) |
| Xem lịch sử xác minh | Quản trị viên | `GET .../{requestId}/histories`, `/admin/companies/{companyId}/verification-histories` |

- Không có use case "Tạo công ty" riêng, vì công ty được tạo tự động lúc nhà tuyển dụng đăng ký (`AuthServiceImpl.registerEmployer` → `createCompanyForEmployer`).
- Mọi chức năng trên đều include "Đăng nhập".

### 4.4 Đăng, tìm kiếm, kiểm duyệt tin tuyển dụng (bản gộp đã chốt)
| Use case | Actor | API | Include "Đăng nhập" |
| --- | --- | --- | --- |
| Đăng tin tuyển dụng (tạo + chuyển ACTIVE) | Nhà tuyển dụng | `POST /employer/posts`, `PATCH /employer/posts/{id}/status` | có |
| Cập nhật tin tuyển dụng | Nhà tuyển dụng | `PUT /employer/posts/{id}` | có |
| Đóng tin tuyển dụng | Nhà tuyển dụng | `PATCH /employer/posts/{id}/status` | có |
| Xoá tin tuyển dụng | Nhà tuyển dụng | `DELETE /employer/posts/{id}` | có |
| Tìm kiếm tin tuyển dụng | Người tìm việc | `POST /posts/search` | **không** (công khai) |
| Xem chi tiết tin | Người tìm việc | `GET /posts/{id}` | **không** |
| Xem danh sách tin | Quản trị viên | `POST /admin/posts/search` | có |
| Ẩn tin tuyển dụng | Quản trị viên | `POST /admin/posts/{id}/hide` | có |

- **Quản trị viên chỉ xem danh sách và ẩn tin.** Backend vẫn còn `/approve`, `/reject` và `/moderation-queue`, nhưng trang admin (`D:\DoAN\SmartJob_FE_ADMIN\PRODUCT.md`) đã bỏ chúng từ 30/10/2026, nên **không vẽ** duyệt/từ chối/hàng đợi.
- **Trang admin còn gọi thêm** gỡ ẩn (`/restore`), xem chi tiết (`GET /admin/posts/{id}`) và lịch sử kiểm duyệt. Chỉ thêm vào sơ đồ nếu người dùng muốn.
- **Quy tắc nghiệp vụ trong code:**
  - Tạo, sửa, đổi trạng thái tin yêu cầu công ty đã xác minh (`EMPLOYER_POST_COMPANY_NOT_VERIFIED`).
  - Đăng tin trừ một lượt đăng của gói (`PostPublishingService.publishOrReopen`).
  - Không xoá được tin đã có hồ sơ ứng tuyển (`EMPLOYER_POST_HAS_APPLICATIONS`).
  - AI đánh giá rủi ro chạy ngầm khi tin chuyển sang ACTIVE ở đợt tuyển mới (`AdminPostRiskReviewListener`).
- **Đã bỏ khỏi bản gộp** để không vượt 12 phần tử: "Trừ lượt đăng của gói", "Xem tin của tôi", "Xem tin nổi bật", "Xem việc làm tương tự", "Đánh giá rủi ro tự động".

---

## 5. Định dạng file `.vpp` (đã kiểm chứng trên file thật)

File `.vpp` là **database SQLite 3**. Đọc bằng Python `sqlite3`, không cần cài thêm gì. **Luôn làm trên bản copy**, ghi kết quả ra file mới. Không bao giờ ghi đè file gốc của người dùng.

### 5.1 Các bảng chính
| Bảng | Nội dung |
| --- | --- |
| `PROJECT_INFO` | Tên project, phiên bản (file mẫu: DB_VERSION 20121026, PROJECT_BUILD 20260521) |
| `MODEL_ELEMENT` | Phần tử mô hình (actor, use case, quan hệ…) |
| `DIAGRAM` | Mỗi sơ đồ một dòng: `ID`, `DIAGRAM_TYPE` (`UseCaseDiagram`…), `NAME`, `DEFINITION` |
| `DIAGRAM_ELEMENT` | Mỗi hình/đường nối trên sơ đồ: `ID`, `SHAPE_TYPE`, `DIAGRAM_ID`, `MODEL_ELEMENT_ID`, `DEFINITION` |

`SHAPE_TYPE` gặp trong Use Case Diagram: `Actor`, `UseCase`, `System` (khung hệ thống), `Association`, `Include`, `Extend`.

### 5.2 Cột `DEFINITION`
Là **văn bản UTF-8** (kiểu bytes trong SQLite, không nén), dạng:

```text
<id>:"<tên>":UseCase {
	x=267;
	y=319;
	width=136;
	height=40;
	_parent=<diagramId:systemShapeId>;
	_captionUIModel=(
		@x=0;,
		@y=0;,
		@width=137;,
		@height=40;, ...
	);
	_elementFont=( @name="Dialog";, ..., @size=11;, ... );
	...
}
```

- **Thuộc tính cấp 1** thụt **1 tab** (`\n\tx=...;`). Thuộc tính lồng thụt 2 tab và có tiền tố `@` (`\t\t@x=...;,`). Khi sửa bằng regex, chỉ đụng vào `\n\t<key>=` để không làm hỏng thuộc tính lồng.
- **Tên hình** nằm trong ngoặc kép sau ID đầu tiên. Đường nối không có tên (`NULL`).
- **Đọc trên Windows:** in tiếng Việt ra console phải dùng `sys.stdout.reconfigure(encoding="utf-8")`, vì `python -I` bỏ qua `PYTHONIOENCODING`.

### 5.3 Hệ toạ độ
- **Actor và System:** toạ độ tuyệt đối trên sơ đồ.
- **UseCase:** toạ độ **tương đối với System** cha (`_parent`). Vị trí tuyệt đối = System.x + x, System.y + y.
- **Đường nối** (`Association`, `Include`, `Extend`):
  - `_fromShape=<diagramId:shapeId>` và `_toShape=<...>`: hai hình hai đầu.
  - `_points="x1,y1;...;xn,yn;"`: điểm đầu tính **tương đối với gốc toạ độ của hình xuất phát**, điểm cuối tương đối với gốc của hình đích, các điểm giữa tương đối với hình xuất phát. Ví dụ `30,30` là cạnh phải, giữa chiều cao của actor 30×60. `0,20` là cạnh trái, giữa chiều cao của use case cao 40.
  - `x, y, width, height`: khung bao của đường nối, tương đối với gốc hình xuất phát, có lề 10. Khi VP lưu lại file, nó tính đúng theo công thức `x = min(điểm đầu, điểm cuối).x − from.x − 10`, `width = |dx| + 20` (tương tự cho y). Script ghi giống hệt.
  - **Nhãn «include»/«extend»:** `_captionUIModel` có `@x/@y/@width/@height`. `@x/@y` tính **tương đối với điểm đầu tuyệt đối của đường nối**. **VP không tự tính lại vị trí nhãn** khi hình bị dời; nhãn cũ giữ toạ độ lạ nên rơi lung tung, đè lên nhau. Muốn nhãn đẹp thì phải tự ghi lại `@x/@y`.
- **Hướng quan hệ VP AI lưu:** Include `from` = use case gốc, `to` = use case được include (đúng chuẩn). Riêng Extend do AI tạo từng bị đảo chiều, xem mục 7.

### 5.4 Những gì đã sửa thành công
Chỉ sửa `x/y/width/height` của hình, `_points` và khung bao của đường nối, `_captionUIModel` của nhãn, và cỡ chữ (`@size=11;` → `@size=14;`). **Không thêm hoặc xoá phần tử nào**: thêm/xoá cần sửa nhiều bảng và danh sách tham chiếu (`Child`, `ContainedDiagramElements`, `customizedSortDiagramElementIds`) nên rủi ro hỏng file cao. Thêm/xoá thì nhờ người dùng làm tay trong VP.

Sau khi ghi, chạy `pragma integrity_check` và phải nhận `ok`.

---

## 6. Script xếp lại bố cục

### 6.1 Cách chạy
Dùng Python có sẵn trên máy, chạy với `-I` vì file `.vpp` là dữ liệu người dùng:

```bash
# 1. Copy file người dùng vào scratchpad (không làm trực tiếp trên file gốc)
cp "D:/DoAN/VP/untitled.vpp" "<scratchpad>/copy.vpp"
# 2. Xếp lại -> file mới
python -I tools/visual-paradigm/vp_relayout.py "<scratchpad>/copy.vpp" "<scratchpad>/out.vpp"
# 3. Dựng ảnh xem trước để tự kiểm tra
python -I tools/visual-paradigm/vp_preview.py "<scratchpad>/out.vpp" "<scratchpad>/prev"
# 4. Đổi SVG sang PNG bằng Edge headless rồi mở ảnh ra xem
"/c/Program Files (x86)/Microsoft/Edge/Application/msedge.exe" --headless=new --disable-gpu --hide-scrollbars \
  --window-size=<W>,<H> --screenshot="<path>.png" "file:///<path>.svg"
# 5. Copy kết quả về thư mục VP với TÊN MỚI (untitled-sap-xep-vN.vpp), không ghi đè
```

- **Trước khi chạy lại:** kiểm tra thư mục VP xem có file `.bak_...` mới không. Có nghĩa là người dùng đã mở và lưu file đó, có thể đã sửa tay. So sánh số sơ đồ, số phần tử và số model giữa file người dùng đã lưu và bản script tạo ra. Nếu khác, chạy script trên **file người dùng đã lưu**, không chạy trên file gốc cũ.
- **Ảnh xem trước:** `vp_preview.py` vẽ khung đỏ quanh mỗi nhãn để kiểm tra chồng chéo. Ảnh gửi người dùng thì thay `stroke="#e33" stroke-width="0.5"` bằng `stroke="none"` trước khi chuyển sang PNG.

### 6.2 Bố cục script tạo ra (chuẩn đã được chấp nhận)
- **Actor người dùng:** ở bên trái (x = 160). Mỗi actor đặt ngang giữa nhóm use case của nó, các actor cách nhau tối thiểu 200px.
- **Cột 1** trong khung hệ thống: use case được actor dùng trực tiếp, xếp dọc theo nhóm actor.
- **Cột 2:** use case chỉ được include/extend (ví dụ "Đăng nhập", "Xác thực email", "Tải lên tài liệu"). Mỗi cái đặt ngang giữa các use case trỏ tới nó.
- **Dịch vụ ngoài** ("Dịch vụ …"): ở ngoài khung, bên phải.
- **Thứ tự:** thử mọi hoán vị thứ tự actor, xếp use case theo trung bình vị trí actor, rồi đổi chỗ các use case kề nhau. Chọn phương án ít đường cắt nhau nhất. Use case nối với nhau bằng include/extend trong cùng cột 1 được ưu tiên nằm cạnh nhau.
- **Đường nối:** đường thẳng 2 điểm. Hai hình khác cột thì nối cạnh bên với cạnh bên; cùng cột thì nối đỉnh với đáy.
- **Use case nhận từ 3 đường include/extend trở lên:** rải các điểm cuối dọc cung elip từ −55° đến +55°, để mũi tên không chụm vào một điểm.
- **Nhãn «include»/«extend»:** đặt tại 45% chiều dài đường tính từ use case gốc, căn giữa và đẩy lên trên nét đường theo độ dốc (`min(độ dốc × rộng nhãn / 2, 40)`). Đường thẳng đứng thì đặt nhãn bên phải. Khung nhãn 110 × 20.
- **Cỡ chữ** mọi phần tử: 14.

### 6.3 Kích thước hiện dùng (bản v4, người dùng yêu cầu "to, rộng, không đè")
| Hằng số | Giá trị |
| --- | --- |
| Use case `UC_W × UC_H` | 320 × 80 |
| Khoảng cách hàng `ROW` | 150 |
| Cột 1 / cột 2 (trong khung) | x = 80 / x = 760 |
| Khung hệ thống | đặt tại (460, 60), rộng = cột 2 + 320 + 80 = 1160, cao tự co theo số hàng |
| Actor | 30 × 60 (kích thước mặc định của VP) |
| Khung nhãn `CAP_W × CAP_H` | 110 × 20 |

Các bản nhỏ hơn (220×46 với hàng 72, rồi 300×70 với hàng 120) đều bị người dùng chê "bé, đè lên nhau". **Không giảm kích thước xuống dưới mức v4.**

### 6.4 Kiểm tra trước khi giao
1. `pragma integrity_check` phải trả `ok`.
2. Mở ảnh xem trước của từng sơ đồ và tự nhìn: không có hình đè nhau, đường không chạy vòng, nhãn không chồng nhau.
3. Kiểm tra tự động bằng hình chữ nhật: số cặp nhãn chồng nhau = 0 và số nhãn đè lên use case = 0. Bản v4 đạt 0/0 trên 33 nhãn.
4. Nói rõ với người dùng: **chưa mở được trong VP**. Ảnh xem trước dựng lại từ toạ độ trong file, VP có thể hiển thị hơi khác. Nhờ người dùng mở và chụp màn hình nếu còn lỗi.
5. Nếu VP vẫn vẽ đường gấp khúc: chọn tất cả (Ctrl+A), chuột phải, chọn **Connectors → Straight**.

---

## 7. Nội dung sai do VP AI tạo (trong `D:\DoAN\VP\untitled.vpp`)

Script chỉ sửa bố cục, không sửa các lỗi này. Người dùng cần tự sửa trong VP: chọn đường nối rồi Delete, hoặc vẽ lại.

| Sơ đồ (ID) | Lỗi |
| --- | --- |
| `lLqI04WGAqACswyN` (đăng tin, có "Đóng tin"), bản nên giữ | Có include "Tìm kiếm tin tuyển dụng" → "Đăng nhập", sai vì tìm kiếm là công khai |
| `XNW7U4WGAqACswkF` (User Input System: đăng ký/đăng nhập), bản nên giữ | Thiếu "Dịch vụ Email", "Dịch vụ Google". (Extend lưu `From`="Đăng nhập" là đúng: VP lưu From = use case gốc và vẽ mũi tên đúng chiều, đã kiểm chứng bằng ảnh VP xuất) |
| `WaYPU4WGAqACswqL` (xác minh công ty, có "Đăng nhập"), bản nên giữ | Đúng nội dung |
| `4UBo04WGAqACsw2T` (đăng tin, có "Xóa", không có "Đóng") | Cả 6 include đi ngược từ "Đăng nhập" ra. Nên xoá sơ đồ này |
| `f9wrU4WGAqACswfi` (xác minh công ty bản đầu) | Thiếu "Đăng nhập". Trùng với `WaYP...`. Nên xoá |
| `CtsQ04WGAqACswuL` (kiểm duyệt có Duyệt/Từ chối) | Trang admin đã bỏ duyệt/từ chối. Nên xoá |

**Bài học:** sau khi VP AI sinh sơ đồ, luôn liệt kê mọi quan hệ (`_fromShape` → `_toShape` kèm tên) và đối chiếu với mục 4 trước khi báo người dùng là sơ đồ đúng.

---

## 8. Các file trong `D:\DoAN\VP\` (tính đến 11/11/2026)

| File | Nội dung |
| --- | --- |
| `untitled.vpp` | File gốc người dùng tạo bằng VP AI. Không sửa |
| `untitled-sap-xep.vpp` | v1: chỉ dời hình, đường nối còn cũ, xấu |
| `untitled-sap-xep-v2.vpp` | v2: vẽ lại đường thẳng, còn nhỏ. Người dùng đã mở và lưu (có `.bak`), chưa sửa nội dung |
| `untitled-sap-xep-v3.vpp` | v3: phóng to, nhãn vẫn đè nhau |
| `untitled-sap-xep-v4.vpp` | v4: to, nhãn đặt lại, mũi tên rải đều (bản xếp lại từ AI, đã thay bằng file dưới) |
| `SmartJob-UseCase.vpp` | **Bản chính, 15 sơ đồ UC00–UC14** sinh bằng cách D từ `tools/visual-paradigm/smartjob-usecases.json`, đọc theo code ngày 11/11/2026 |
| `SmartJob-UseCase-anh/*.png` | Ảnh VP xuất của 15 sơ đồ trên (có chữ "evaluation copy") |
| `SmartJob-UseCase-v8.vpp` + `SmartJob-UseCase-v8-anh/` | **Bản mới nhất (12/11/2026)**: như v7, bỏ các chức năng chạy ẩn, chỉ còn chức năng có tương tác |
| `SmartJob-UseCase-v7.vpp` + `SmartJob-UseCase-v7-anh/` | (cũ): module là use case cha, chức năng con extend vào cha, cha include "Đăng nhập"; UC00 giữ như v6 |
| `SmartJob-UseCase-v6.vpp` + `SmartJob-UseCase-v6-anh/` | (cũ): như v5 nhưng không còn văn bản nào trên use case, nên không còn biểu tượng ghi chú |
| `SmartJob-UseCase-v5.vpp` + `SmartJob-UseCase-v5-anh/` | (cũ): như v4, chuyển nội dung từ Documentation sang Pre-conditions để bỏ biểu tượng tờ giấy dưới use case |
| `SmartJob-UseCase-v4.vpp` + `SmartJob-UseCase-v4-anh/` | (cũ) Bản 11/11/2026. Như v3, sửa theo review: không còn include "Đăng nhập" (tiền điều kiện nằm trong Documentation), một "Đăng nhập" chung ở UC03, thêm actor "Khách", chấm AI là xử lý tự động, UC25 thêm Duyệt/Từ chối tin, UC00 dàn lưới 3 cột cộng hàng dưới cho Quản trị viên, không có dịch vụ ngoài trong UC00 |
| `SmartJob-UseCase-v3.vpp` + `SmartJob-UseCase-v3-anh/` | (cũ) Bản đầu tiên theo 27 chức năng: 28 sơ đồ. UC00 tổng quan và UC01–UC27, mỗi sơ đồ chi tiết là một mục trong danh sách 27 chức năng người dùng đưa. Nguồn: `tools/visual-paradigm/smartjob-spec.py` (chạy ra `smartjob-usecases.json`). Màu theo ảnh mẫu: khung hệ thống và use case cùng `rgb(122, 207, 245)`. Tên hệ thống "HỆ THỐNG TUYỂN DỤNG THÔNG MINH SMART JOB" |
| `SmartJob-UseCase-v2.vpp` + `SmartJob-UseCase-v2-anh/` | (cũ) Bản 11/11/2026: 14 sơ đồ. UC00 tổng quan gồm 27 use case theo danh sách người dùng đưa; UC01–UC13 là các chức năng, đã bỏ "Gửi và xử lý yêu cầu hỗ trợ". Nền khung hệ thống xanh biển `rgb(186, 222, 250)` (người dùng không muốn nền xám) |
| `xem-truoc/*.png` | Ảnh xem trước của v4, đặt tên theo `<số thứ tự>-<ID sơ đồ>.png` |

---

## 9. Những gì đã thử và không dùng
- **Tự vẽ SVG/PNG** use case (`docs/diagrams/usecase-*.svg/png`): đẹp nhưng người dùng cần file VP thật, nên không dùng nữa.
- **File `.puml`** trong `docs/diagrams/usecase/`: không dùng, skill giờ chỉ trả mã ở chat.
- **Import XML vào VP:** đã đề xuất nhưng chưa làm, cần file XML mẫu do VP của người dùng xuất ra.
- **Đè lên file `.vpp` gốc:** không bao giờ làm.

## 10. ERD (Entity Relationship Diagram) toàn bộ database

File kết quả: `D:\DoAN\VP\SmartJob-ERD.vpp` (ảnh ở `SmartJob-ERD-anh\`). Gồm ERD00 tổng quan (chỉ tên bảng và khoá chính) và ERD01–ERD11 theo module (đủ cột).

### 10.1 Nguồn schema

- Lấy từ mapping Hibernate (`HbDump`, dùng `CamelCaseToUnderscoresNamingStrategy` và `SpringImplicitNamingStrategy` như Spring Boot) cộng khoá ngoại trong Liquibase (`lbfk.py` đọc `addForeignKeyConstraint`, ràng buộc cột và `REFERENCES` trong SQL). Chỉ giữ khoá ngoại có cột còn tồn tại ở cả hai phía.
- Thêm tay hai bảng chat `recruitment_chat_conversations` và `recruitment_chat_messages` (dùng JDBC, không có entity).
- Bỏ qua: bảng đã drop (resume_sections…, wallets…), bảng guard migration (`admin_security_guard`, `admin_system_role_confirmation`) và module support (`support.enabled=false`).
- Bỏ các cột audit: `created_at`, `created_by`, `last_modified_at`, `last_modified_by`, `updated_at`, `is_deleted`, `version`.
- Kiểu dữ liệu: `timestamptz` phải ghi thành `timestamp with time zone`, nếu không VP đọc thành `int4`. `jsonb` là user type, nên diagram bật `_showColumnUserType="true"`.

### 10.2 Quy trình (VP tự tạo model)

1. Script nằm ở `tools/visual-paradigm/erd-source/` (HbDump.java, lbfk.py, merge.py, build.sh, check.py). `merge.py` sinh `model.json` và `schema.sql` (DDL PostgreSQL; FK đặt tên `fk_<i>_...` với i là chỉ số trong `model.json`).
2. `ReverseDDL -project rev.vpp -path schema.sql -database "PostgreSQL"`: VP tạo DBTable/DBColumn/DBForeignKey nhưng không tạo diagram.
3. `ExportXML -simple` → `tools/visual-paradigm/erd_generate.py <xml> model.json smartjob-erd.json import.xml` thêm các `ERDiagram`.
4. `ImportXML` → `.vpp`, rồi `ExportDiagramImage` để kiểm tra.

### 10.3 Bố cục (`smartjob-erd.json`)

- `cols`: tự chọn cột trái → phải, mỗi cột trên → dưới. Đường nối giữa hai cột kề nhau là đường thẳng, hai bảng liền nhau trong một cột nối trên/dưới, còn lại đi theo khe giữa các cột và rãnh trên/dưới. Không đường nào đè lên bảng.
- `context`: bảng chỉ đưa vào để làm ngữ cảnh (users, companies…). Khoá ngoại giữa hai bảng ngữ cảnh không vẽ ở sơ đồ đó, vì đã có ở sơ đồ của chính nó.
- ERD00 dùng `grid` (ô trong lưới, nối thẳng giữa hai tâm). `erd_grid_opt.py` hoán đổi ô bằng simulated annealing để giảm số đường cắt qua bảng.
- Kiểm tra: không có đường nối nào đi qua bảng không phải hai đầu của nó.
- Màu bảng giống use case: `rgb(122, 207, 245)`.

### 10.4 Bản v2 (12/11/2026): theo mẫu ERD trong luận văn, lấy schema từ DB thật

- File: `D:\DoAN\VP\SmartJob-ERD-v2.vpp`; ảnh nét (render SVG x3 bằng Edge headless) trong `SmartJob-ERD-v2-anh\`, SVG gốc trong `svg\`.
- Schema lấy trực tiếp từ DB thật (`Dump.java`, chỉ SELECT information_schema/pg_catalog) → `merge_db.py`. DB có 69 bảng public; ERD giữ 61 (bỏ databasechangelog, databasechangeloglock, resume_sections không còn dùng, 5 bảng support_* vì module tắt).
- Lưu ý: 8 bảng con của CV (resume_experiences…) không có entity nhưng code dùng qua JDBC (`ResumeChildStore`); nhiều cột employer_posts chỉ dùng qua SQL thuần (`PostAdditionalSql`). Vì vậy không lấy schema từ entity.
- Kiểu dáng theo mẫu: bảng màu cam VP mặc định `rgb(245, 182, 122)`, hiện đủ cột (kể cả created_at…), đánh dấu unique, đường nối vuông góc, khoảng cách hẹp (COL_GAP 110, ROW_GAP 40).
- Hàng cột của VP cao 18px (HEAD_H 24): ước lượng nhỏ hơn làm bảng bị cắt hàng cuối.
- ERD00 dùng `"route": "astar"` (`erd_route.py`): dây vuông góc tìm đường A* trên lưới 8px, tránh mọi bảng.
- ExportDiagramImage không có tuỳ chọn độ phân giải; xuất `-type svg` rồi `render.py` chụp bằng Edge `--force-device-scale-factor=3`.
- v3: cổng nối nằm đúng đường lưới (đoạn ra khỏi bảng thẳng, không có đoạn chéo), các cổng trên cùng một cạnh cách nhau 16px để ký hiệu đầu mút không chồng nhau, `unjog` xoá bậc gấp khúc < 12px (trông như dấu "..." trên dây nét đứt). Kiểm tra bằng `erd-source/segcheck.py` (diag = 0, short ≈ 0).
- Ảnh lớn chụp một lần bằng Edge bị cắt mất phần dưới: `render.py` chụp từng mảnh 1600×1200 (cửa sổ rộng hơn 16px để tránh vệt viền) rồi ghép bằng PIL; tỉ lệ làm tròn theo bước 0.25.
- v4 (sửa triệt để dấu "..."/"∩"): nguyên nhân là ký hiệu đầu mút của VP (|, O, chân gà, dài ~20px) bị đoạn rẽ hoặc dây khác cắt qua. Quy tắc: mọi sơ đồ dùng `route: astar` (mặc định); đoạn thẳng rời bảng ≥ 40px (`stub`), dây khác chạy cách bảng ≥ 30px (`pad`); cổng trên một cạnh cách nhau 24/16px; cạnh quá đông thì các đầu "một" (bảng cha) dùng chung cổng để vạch "|" chồng khít; ROW_GAP 90; vòng tự tham chiếu đặt vào khoảng trống lớn nhất của cạnh, chỉ ra 24px. Kiểm tra bằng `erd-source/markcheck.py` (near/clash chỉ được là cổng dùng chung trùng toạ độ, short_end chỉ là vòng tự tham chiếu).

### 10.5 Bản v5 (12/11/2026): sau commit "Update table not used", bố cục dọc cho báo cáo

- DB thật còn 52 bảng (50 nghiệp vụ + 2 bảng Liquibase), 89 khoá ngoại. Đã bỏ: 8 bảng con CV (gộp vào `resumes.content_json`), `company_images` (→ `companies.image_urls`), `user_settings` (→ `users.language`, `users.setting_id`), `employer_post_salaries` (→ các cột `salary_*` của `employer_posts`), `resume_sections`, 5 bảng `support_*`.
- Spec: `tools/visual-paradigm/smartjob-erd-v5.json`. Sơ đồ module xếp 2 cột (ERD10, ERD11 một cột) để ảnh đứng; ERD00 6 cột (~1:1.2).
- `erd_col_opt.py model.json spec.json <index>`: đổi thứ tự bảng trong từng cột (hill climbing) cho đường nối ngắn nhất; ERD00 giảm ~30% tổng chiều dài dây.

## 11. Sơ đồ lớp thực thể (pha phân tích)

- Nguồn: `tools/visual-paradigm/cls_model.py` đọc mọi `@Entity` (bỏ projection `@Subselect`), `@Embeddable EmployerPostSalary`, hai bảng chat chỉ dùng JDBC (lấy cột từ DB thật). Thuộc tính = field Java (`name : Type`, kiểu giữ nguyên như code), cộng 4 field audit kế thừa. Liên kết = khoá ngoại của DB thật (code chủ yếu giữ id kiểu `Long companyId`); bảng nối `users_roles`, `roles_permissions`, `company_image_files` thành liên kết nhiều–nhiều; danh sách `PARTS` là quan hệ hợp thành (hình thoi đặc ở lớp tổng thể).
- Bội số: đầu tổng thể `1` (FK NOT NULL) hoặc `0..1`; đầu thành phần `0..*`, hoặc `0..1` nếu cột FK là PK/UNIQUE.
- Quy trình (`tools/visual-paradigm/cls-source/build.sh <dir> <tools> <spec> <out.vpp>`): `cls_generate.py xmi` → `ImportXMI` → `ExportXML -simple` → `cls_generate.py diag` (thêm ClassDiagram, bố cục dùng lại `smartjob-erd-v5.json` + router A*) → `ImportXML` → `ExportDiagramImage -type svg` → `render.py`.
- Lưu ý VP: trong XMI phải đặt `aggregation="composite"` ở đầu có kiểu là lớp thành phần thì VP mới vẽ hình thoi ở lớp tổng thể. VP tự đổi `String/Integer/Boolean` thành `string/int/boolean`, nên `cls_generate.py` tạo DataType đúng tên Java và trỏ lại từng thuộc tính. Một dòng thuộc tính cao 15px (font Dialog 11). `ExportDiagramImage` với đúng một sơ đồ coi `-out` là tên file, không phải thư mục.
- Kết quả: `D:\DoAN\VP\SmartJob-ClassDiagram.vpp` (CD00 tổng quan + CD01–CD11 theo module), ảnh ở `SmartJob-ClassDiagram-anh\`.

### 11.1 Bản ngang (12/11/2026)

- Spec `tools/visual-paradigm/smartjob-erd-v6-ngang.json` (dùng chung cho ERD và sơ đồ lớp): ERD00/CD00 9 cột (~2:1), sơ đồ module 3–5 cột, mỗi cột 1–2 bảng; đã chạy `erd_col_opt.py` cho cả 12 sơ đồ.
- Kết quả: `D:\DoAN\VP\SmartJob-ERD-v6-ngang.vpp`, `D:\DoAN\VP\SmartJob-ClassDiagram-v2-ngang.vpp` (+ thư mục `-anh`). Bản dọc (ERD v5, ClassDiagram v1) giữ nguyên.

### 11.2 Bản v3: thêm ngăn phương thức (12/11/2026)

- Mỗi lớp có 2 ngăn: thuộc tính (`-` private, `#` protected kế thừa, hằng static gạch chân) và phương thức (`+`).
- Phương thức lấy từ code: constructor do Lombok sinh (`@NoArgsConstructor` → `X()`, `@AllArgsConstructor` → `X(<mọi field không static>)`), `@Builder` → `builder() : XBuilder` (static), `@Builder(toBuilder = true)` → `toBuilder()`, cùng mọi constructor/phương thức viết tay (ví dụ `RefreshToken.revoke()`, `EmployerPost.isFeatured(now : Instant)`, `Interview.syncEndsAt()` có phạm vi package). Không vẽ getter/setter do `@Getter/@Setter` sinh (quy ước thường dùng, tránh mỗi lớp thêm hàng chục dòng). Hai lớp chat chỉ dùng JDBC không có phương thức.
- Shape đặt `WpMbs="true"` (VP tự xuống dòng thành viên quá dài); chiều cao tính với 4.85px/ký tự khi xuống dòng.
- Kết quả: `D:\DoAN\VP\SmartJob-ClassDiagram-v3.vpp` (bố cục ngang), ảnh ở `SmartJob-ClassDiagram-v3-anh\`.

### 11.3 Bản v4: chỉ thuộc tính, như mẫu luận văn (12/11/2026)

- Người dùng muốn giống ảnh mẫu: mỗi lớp chỉ có ngăn thuộc tính (có ký hiệu `-`/`#`), không có ngăn phương thức. Dựng bằng `cls_model.json` đã xoá `ops` của mọi lớp (bản đầy đủ có phương thức vẫn là v3).
- Kết quả: `D:\DoAN\VP\SmartJob-ClassDiagram-v4.vpp`, ảnh ở `SmartJob-ClassDiagram-v4-anh\`.

### 11.4 Bản v5 (12/11/2026)

- Bỏ hằng static (`Role.SUPER_ADMIN_NAME`): không phải thuộc tính dữ liệu của lớp.
- 4 field audit kế thừa (`createdBy`, `createdAt`, `lastModifiedBy`, `lastModifiedAt`) ghi `-` như mọi thuộc tính khác (người dùng muốn đồng nhất với mẫu), dù trong code là `protected`.
- Kết quả: `D:\DoAN\VP\SmartJob-ClassDiagram-v5.vpp` (chỉ thuộc tính, bố cục ngang), ảnh ở `SmartJob-ClassDiagram-v5-anh\`.

## 12. Sơ đồ tuần tự (20 chức năng, 13/11/2026)

- Đặc tả: `tools/visual-paradigm/seq-source/spec/SD01..SD20.json` (lần theo code thật: controller → service impl → repository/collaborator; `BRIEF.md` là quy tắc viết đặc tả). Dựng: `seq-source/build.sh <dir> <out.vpp> spec/*.json` (cần `basex/project.xml` = ExportXML -simple của một project trống) → `seq_generate.py` → ImportXML → ExportDiagramImage svg → `PAD=20 render.py`.
- Kiểu như mẫu luận văn: Actor (InteractionActor) → Browser «boundary» → Controller/Service «control» → Repository «entity», lớp khác để hộp thường; thông điệp gọi nét liền đánh số, trả về nét đứt; thanh kích hoạt tính từ ngăn xếp lời gọi.
- VP: biểu tượng robustness cần stereotype `boundary/control/entity` (BaseType InteractionLifeLine) và `DisplayLifeLinesAsRobustnessAnalysisIcon="0"` (0 = YES, 1 = NO). Caption thông điệp không tự xuống dòng; nhãn dài được ngắt sẵn bằng `\n` (~42 ký tự/dòng) và Caption Height = 15 × số dòng. Edge không tải được SVG tên có dấu qua `<img>`, nên `render.py` chép sang `_render_tmp.svg`.
- Kết quả: `D:\DoAN\VP\SmartJob-Sequence.vpp`, ảnh `SmartJob-Sequence-anh\`.

### 12.1 Bản v2: gọi hàm/trả về theo mẫu thứ hai (13/11/2026)

- Mỗi lời gọi X → Y vẽ thành `call` (nét liền), ngay sau đó Y tự gọi chính nó với tên hàm thật (`create(request)`), tạo thanh kích hoạt lồng (lệch phải nửa bề rộng); các lời gọi tiếp theo đi ra từ thanh lồng; Y trả về X bằng `return …` (nét đứt) từ thanh ngoài.
- Browser → Controller: `request (POST /api/...)`; Controller → Browser: `response (200 OK)`. Dòng đầu/cuối với actor giữ tiếng Việt.
- Đặc tả JSON không đổi; `seq_generate.py` (`expand`) tự chuyển sang kiểu này.
- Kết quả: `D:\DoAN\VP\SmartJob-Sequence-v2.vpp`, ảnh `SmartJob-Sequence-v2-anh\`.

### 12.2. Sequence v3: ký hiệu control cho mọi lớp, nhãn "call method()", khung alt ngoại lệ
- Mọi lifeline lớp (controller, service, repository, client) vẽ bằng biểu tượng **control** (hình tròn có mũi tên) như mẫu; chỉ Browser là boundary, người dùng/hệ thống ngoài là actor.
- Gọi hàm: một mũi tên liền `call tênHàm(thamSố)` (không còn self-call riêng); trả về: mũi tên nét đứt `return ...`. Browser → Controller vẫn là `request (METHOD /path)`, Controller → Browser là `response (mã trạng thái)`.
- Ngoại lệ: đặc tả có `"alts": [{"after": i, "guard", "throw", "status", "show"}]` → khung `alt` ngay sau thông điệp `i`: toán hạng 1 `[guard]` trả ngoại lệ ngược theo call stack (`return XxxException(MÃ_LỖI)` → `response (4xx/5xx)` → `Hiển thị lỗi "..."`, câu lỗi lấy từ `messages-vi.properties`), toán hạng 2 `[else]` là phần còn lại của luồng thành công. Luồng không có Browser (SD13 job async, SD19 IPN) dùng `"error": [thông điệp]` viết tay.
- Định dạng XML VP: model `CombinedFragment OperatorKind="alt"` (trong Frame) có `CoveredLifeLines`, `InteractionOperand` (Messages + Guard/InteractionConstraint Constraint=...); diagram có shape `InteractionOperand` (xếp liền nhau, toán hạng đầu bắt đầu dưới tiêu đề 17px) và shape `CombinedFragment`, fill trong suốt, z-order thấp nhất. Định dạng này lấy được bằng `InstantReverseSD` một đoạn Java có if/else rồi `ExportXML -simple`.
- `ExportDiagramImage` với project chỉ có 1 sơ đồ không xuất ra gì; thử nghiệm thì dựng ít nhất 2 sơ đồ.
- (v4) Mỗi lời gọi `call method(args)` đi kèm một self message `method(args)` trên lớp được gọi và một ô kích hoạt nhỏ lồng trong thanh chính (lệch phải nửa ô); các lời gọi tiếp theo xuất phát từ ô lồng, ô lồng đóng ngay trước `return` (y−8), thanh chính đóng tại `return`. Bản hiện tại: `D:\DoAN\VP\SmartJob-Sequence-v4.vpp`.
