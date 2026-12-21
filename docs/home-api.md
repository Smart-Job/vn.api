# API màn Home (`home`) — Hướng dẫn cho FE

Tài liệu này mô tả bộ API phục vụ màn `https://web.phhjob.click/home`. Tất cả đường dẫn có tiền tố `/api/v1`, đều **public** (không cần đăng nhập). Response bọc trong `ApiResponse` như các API khác (`data`, `message`, `statusCode`, `success`). Gửi header `Accept-Language: vi|en` để nhận tên ngành nghề / kỹ năng theo ngôn ngữ.

Postman: folder **Public - Home** trong `postman/smart-job-api.postman_collection.json`.

---

## 1. Map từng khối trên màn Home → API

| Khối trên màn hình | API | Trường |
| --- | --- | --- |
| Ô tìm kiếm (từ khoá + tỉnh/thành) | `POST /posts/search` | `keyword`, `provinceCode` (danh sách tỉnh: `GET /addresses/provinces`, nay đã public) |
| Chip "Popular: Angular, Java…" | `GET /home` | `data.popularKeywords[]` |
| 3 con số (Open positions / Hiring companies / Candidate profiles) | `GET /home` | `data.stats` |
| Top categories | `GET /home` | `data.topCategories[]` (6 ngành nhiều việc nhất) |
| Bấm 1 ngành | `POST /posts/search` | `categoryCode` |
| Featured jobs (+ % match theo CV) | `GET /home/featured-jobs?limit=6` | `data.jobs[]` |
| Công ty nổi bật | `GET /companies/featured?limit=8` | `data[]`, theo gói và số tin đang mở |
| Tìm công ty | `GET /companies/search?keyword=...&page=0&size=20` | `data.content[]` |
| "View all" của Featured jobs | `POST /posts/search` | — |
| "No account yet? Sign up free" | Không cần API (tĩnh) | — |

FE nên gọi song song `GET /home`, `GET /home/featured-jobs` và `GET /companies/featured` khi vào trang.

---

## 2. `GET /home` — tổng hợp

Cache khoảng 60 giây theo ngôn ngữ (`APP_CACHE_HOME_SUMMARY_TTL_SECONDS`), giống nhau cho mọi người dùng.

```json
{
  "data": {
    "stats": {
      "openJobCount": 25,
      "openPositionCount": 86,
      "hiringCompanyCount": 2,
      "candidateProfileCount": 3
    },
    "popularKeywords": [
      { "type": "SKILL", "code": "JAVA", "name": "Java", "jobCount": 4 },
      { "type": "JOB_POSITION", "code": "SALES_STAFF", "name": "Nhân viên bán hàng", "jobCount": 7 }
    ],
    "topCategories": [
      {
        "code": "INFORMATION_TECHNOLOGY",
        "name": "Công nghệ thông tin",
        "jobCount": 3,
        "jobPositionCodes": ["SOFTWARE_ENGINEER", "BACKEND_DEVELOPER", "..."]
      }
    ]
  },
  "message": "Lấy dữ liệu trang chủ thành công",
  "statusCode": 200,
  "success": true
}
```

### 2.1. `stats`

| Trường | Cách tính |
| --- | --- |
| `openJobCount` | Số tin đang **mở nhận hồ sơ** (cùng luật với trang tìm kiếm: `ACTIVE`, trong hạn `activeDate`/`expireDate`, công ty `VERIFIED`, không bị Admin ẩn/từ chối) |
| `openPositionCount` | Tổng chỉ tiêu tuyển (`positions`) của các tin trên. Nhãn "Open positions" nên dùng số này hoặc `openJobCount` tuỳ FE |
| `hiringCompanyCount` | Số công ty có ít nhất 1 tin đang mở |
| `candidateProfileCount` | Số ứng viên (`JOB_SEEKER`, đang active) có ít nhất 1 CV |

FE tự làm tròn kiểu "12.400+" nếu muốn.

### 2.2. `popularKeywords`

- Lấy **6 kỹ năng** (`POST_SKILL`) xuất hiện trong nhiều tin đang mở nhất. Bỏ nhóm "Kỹ năng mềm" (Giao tiếp, Làm việc nhóm…) vì không dùng để tìm việc được.
- Nếu chưa đủ 6, bù bằng **vị trí công việc** (`POST_JOB_POSITION`) có nhiều tin nhất.
- Bấm chip: `type = SKILL` → search với `skillCode = code`; `type = JOB_POSITION` → search với `jobPositionCode = code`.

### 2.3. `topCategories` và ngành nghề

Hệ thống **không có bảng ngành nghề riêng**. Mỗi `POST_JOB_POSITION` đã có sẵn nhóm ngành trong `description` / `description_en` (seed ở `0031-enrich-lookup-values`), ví dụ `Lập trình viên Java` thuộc `Công nghệ thông tin / Information Technology`. API gom theo nhóm đó:

- `code`: slug của tên tiếng Anh, ví dụ `INFORMATION_TECHNOLOGY`, `SALES_BUSINESS_DEVELOPMENT`, `FINANCE_ACCOUNTING_BANKING`. Ổn định chừng nào tên tiếng Anh của nhóm không đổi.
- `jobCount`: số tin đang mở có `jobPositionCode` thuộc ngành.
- `topCategories` = 6 ngành nhiều tin nhất (có thể có ngành `jobCount = 0` khi dữ liệu ít — FE tự ẩn nếu muốn).
- Tin không chọn vị trí công việc (`jobPositionCode` rỗng) không thuộc ngành nào.

---

## 3. `GET /home/categories` — toàn bộ ngành nghề

Trả mảng tất cả ngành (hiện 19), cùng cấu trúc phần tử như `topCategories`, theo thứ tự hiển thị của lookup. Dùng cho trang "Tất cả ngành nghề" hoặc dropdown lọc ở trang tìm kiếm.

---

## 4. `GET /home/featured-jobs?limit=6&resumeId=` — việc làm nổi bật / gợi ý theo CV

| Tham số | Ý nghĩa |
| --- | --- |
| `limit` | Mặc định 6, tối đa 20 |
| `resumeId` | Tuỳ chọn. Chọn CV để gợi ý (phải là CV của người đang đăng nhập, sai → 404 `RESUME_NOT_FOUND`). Bỏ trống → CV **chính** (`isPrimary`), không có thì CV sửa gần nhất. Khách gửi kèm thì bị bỏ qua |
| `ai` | Mặc định `true`: luật lọc trước, AI cung cấp điểm phù hợp. Gửi `false` hoặc AI lỗi/quá giờ → vẫn có gợi ý theo luật nhưng `matchScore = null`, FE ẩn badge %. |

```json
{
  "data": {
    "personalized": true,
    "resumeId": 1,
    "resumeTitle": "My CV",
    "aiRanked": true,
    "jobs": [
      {
        "job": { "id": 4, "title": "Backend Engineer (Java)", "company": { "name": "...", "logoUrl": "..." },
                 "location": { "province": { "code": 79, "name": "Thành phố Hồ Chí Minh" }, "ward": { "...": "..." } },
                 "minExperience": 2, "maxExperience": 4,
                 "salary": { "salaryMode": "RANGE", "min": 25000000, "max": 38000000, "currency": "VND" },
                 "workType": "ONSITE", "jobType": "FULL_TIME", "...": "..." },
        "featured": false,
        "matchScore": 85,
        "ruleScore": 63,
        "aiScore": 85,
        "matchedSkills": ["Java", "Spring Boot", "PostgreSQL"],
        "matchReason": "Khớp kỹ năng backend; CV chưa thể hiện Docker.",
        "missingSkills": ["Docker"]
      }
    ]
  }
}
```

- `job` có **cùng cấu trúc** với phần tử của `POST /posts/search` (`EmployerPostResponse`), nên FE dùng lại được component thẻ việc làm.
- `personalized = true` → danh sách lấy theo CV `resumeId` / `resumeTitle`. FE có thể hiện "Gợi ý theo CV: My CV" và cho đổi CV bằng `resumeId`.
- `personalized = false` → danh sách chung, `matchScore = null` (FE ẩn badge %).
- **FE chỉ hiện badge khi `matchScore != null`**, kể cả khi `personalized = true`. `personalized` cho biết danh sách lấy theo CV, không đảm bảo đã chấm AI.
- `matchScore = aiScore`; `ruleScore` chỉ để lọc/chọn tin trước bước AI, không dùng làm phần trăm phù hợp.
- `aiRanked = true` khi danh sách trả về được chấm AI: tin đang đẩy nổi bật đứng trước, trong mỗi nhóm xếp điểm AI giảm dần. Việc đẩy nổi bật chỉ đổi vị trí, **không cộng điểm**. Nếu AI không dùng được hoặc `ai=false`, `aiRanked = false` và các thẻ có `matchScore = aiScore = null`.

### 4.1. Khi nào trả gì

| Người xem | Kết quả |
| --- | --- |
| Khách / NTD / Admin / ứng viên **chưa có CV** | Danh sách chung: tin đang nổi bật → tin mới nhất |
| Ứng viên có CV, AI thành công | Chỉ các tin có `aiScore` ≥ 30. Tin đang đẩy nổi bật đứng trước, rồi tin thường; trong mỗi nhóm xếp điểm AI giảm dần, sau đó lấy `limit`. Tin AI bỏ sót không được đưa vào kết quả |
| AI thành công nhưng không tin nào đạt 30 | Quay về danh sách chung: tin đang đẩy nổi bật → tin mới nhất; `personalized = false`, không có badge % |
| Không có tin qua bước lọc luật | Cũng quay về danh sách chung: ưu tiên tin đang đẩy nổi bật, không có badge % |
| Ứng viên có CV, AI tắt/lỗi/quá giờ | Gợi ý từ các tin đạt ít nhất 30 điểm luật, ưu tiên tin đang nổi bật rồi điểm luật trong mỗi nhóm; `personalized = true` nhưng `matchScore = null`. Không có tin qua lọc thì quay về danh sách chung |

- "Đang nổi bật" = `employer_posts.featured_until > now()`, cùng quy tắc với nhãn `featured` trong `EmployerPostResponse`.
- Ví dụ tin nổi bật AI 60 điểm đứng trước tin thường AI 95 điểm, nhưng vẫn hiển thị **60%**. Tin nổi bật AI 29 điểm không được chen vào danh sách phù hợp nếu vẫn còn tin khác đạt ít nhất 30 điểm. Nếu toàn bộ kết quả không đạt ngưỡng, danh sách chung có thể hiển thị lại tin đó với `personalized = false`, `matchScore = null`.
- Nếu không có tin nổi bật đang mở, danh sách chung vẫn trả các tin mới nhất. Tin đóng/hết hạn/bị ẩn không được đưa vào chỉ vì còn hạn nổi bật.
- Lưu ý: gửi token **hết hạn/sai** sẽ nhận 401 như các API khác. FE nên refresh token, hoặc gọi lại không kèm token.

### 4.2. Lấy tin theo CV (query)

Không quét toàn bộ tin rồi chấm, mà đọc CV trước rồi query đúng các tin liên quan:

1. **Đọc CV** (`CandidateProfileResolver`): quy text trong CV ra mã lookup.
   - Mục *Kỹ năng* → mã `POST_SKILL` (so với mã, tên vi, tên en; bỏ dấu, khớp theo từ). Ví dụ "Java backend" → `JAVA`, "Giao tiếp" → `COMMUNICATION`.
   - *Headline* + *vị trí* trong mục kinh nghiệm → mã `POST_JOB_POSITION`. Mọi từ đặc trưng của tên vị trí (bỏ các từ chung như "developer", "lập trình viên", "kỹ sư") phải có trong một chức danh của CV. Ví dụ "Backend Java" → `BACKEND_DEVELOPER`, `JAVA_DEVELOPER`; "Chăm sóc khách hàng" → `CUSTOMER_SERVICE`.
   - Từ các vị trí trên suy ra **ngành** (ví dụ Công nghệ thông tin), lấy mọi vị trí cùng ngành.
2. **Query** (`HomeQueryRepository.rankOpenPostsForCandidate`): lấy tối đa 200 tin đang mở có ít nhất một điểm chung với CV, sắp theo mức trùng: mỗi kỹ năng trùng 2 điểm, đúng vị trí 3, cùng ngành 1; bằng nhau thì nổi bật → gấp → mới.
3. Cộng thêm 50 tin đứng đầu danh sách chung, để tin chỉ khớp theo tiêu đề (không khai kỹ năng/vị trí) vẫn được xét.
4. **Lọc theo luật** (mục 4.3): khi AI khả dụng, mặc định lấy tối đa 20 tin có điểm luật ít nhất 15 để gửi AI; ưu tiên tin đang đẩy nổi bật trong nhóm qua lọc, rồi điểm luật giảm dần. Khi AI không khả dụng hoặc `ai=false`, lấy các tin đạt ít nhất 30 điểm luật làm gợi ý không có phần trăm phù hợp.
5. **AI chấm** toàn bộ CV và từng tin trong nhóm đã lọc. Chỉ giữ tin có điểm AI ít nhất 30, ưu tiên tin đang đẩy nổi bật, xếp điểm AI giảm dần trong mỗi nhóm rồi lấy `limit`. Điểm luật không tham gia điểm cuối và không thay thế kết quả AI thấp/bị bỏ sót.

### 4.3. Điểm lọc `ruleScore` và điểm hiển thị `matchScore`

`matchScore` lấy trực tiếp từ `aiScore` (0–100), không trộn trọng số với điểm luật. Ví dụ `ruleScore = 63`, `aiScore = 85` thì badge là **85%**. AI không trả được điểm thì `matchScore = null`.

`ruleScore` chỉ dùng để lọc/chọn nhóm tin trước khi AI chấm, tính như sau:

| Thành phần | Trọng số | Cách tính |
| --- | --- | --- |
| Kỹ năng | 50 | Tỉ lệ kỹ năng của tin có trong mục kỹ năng của CV. "JavaScript" **không** khớp `JAVA`. Các kỹ năng khớp trả về ở `matchedSkills`. Tin **không khai kỹ năng** thì phần này lấy theo điểm chức danh |
| Chức danh | 25 | Vị trí của tin đúng vị trí CV nêu → đủ điểm. Cùng ngành → ít nhất nửa điểm. Còn lại: tỉ lệ từ trong tiêu đề tin + tên vị trí có trong headline, vị trí kinh nghiệm, kỹ năng của CV |
| Địa điểm | 15 | Tin `REMOTE` → đủ điểm. Còn lại so tỉnh/thành của tin với `locationText` của CV (hiểu cả "HCM", "Sài Gòn", "HN"). Một bên để trống → nửa điểm |
| Kinh nghiệm | 10 | Tổng số năm từ mục kinh nghiệm của CV so với `minExperience`–`maxExperience` của tin. Tin không yêu cầu → nửa điểm |

Các trọng số trên chỉ tạo `ruleScore`, không phải điểm hiển thị. Code lọc: `home/service/JobMatchScorer.java`; ghép kết quả AI: `home/service/impl/HomeServiceImpl.java`.

---

## 5. Bộ lọc mới ở `POST /posts/search`

Thêm 3 trường vào body (đều tuỳ chọn, kết hợp được với các trường cũ):

| Trường | Kiểu | Ý nghĩa |
| --- | --- | --- |
| `categoryCode` | string | Mã ngành từ `/home` hoặc `/home/categories`. Mã không tồn tại → trang rỗng |
| `provinceCode` | number | Mã tỉnh/thành (`location.province.code`) — dùng cho ô "City or province" |
| `skillCode` | string | Mã kỹ năng `POST_SKILL` — dùng cho chip kỹ năng |

```json
{ "page": 0, "size": 20, "keyword": "java", "provinceCode": 79, "categoryCode": "INFORMATION_TECHNOLOGY" }
```

---

## 6. File liên quan

| File | Vai trò |
| --- | --- |
| `home/controller/HomeController.java` | 3 endpoint `/home` |
| `home/service/impl/HomeServiceImpl.java` | Ghép dữ liệu, xếp hạng, cá nhân hoá |
| `home/repository/HomeQueryRepository.java` | SQL đếm/xếp hạng tin đang mở, lấy tin theo CV |
| `home/service/JobMatchScorer.java` | Chấm điểm CV ↔ tin |
| `home/service/CandidateProfileResolver.java` | Đọc CV, quy ra mã kỹ năng / vị trí / ngành |
| `lookup/service/JobCategoryCatalog.java` | Gom `POST_JOB_POSITION` thành ngành nghề |
| `post/dto/request/PublicPostFilterRequest.java` | Bộ lọc `categoryCode`, `provinceCode`, `skillCode` |
