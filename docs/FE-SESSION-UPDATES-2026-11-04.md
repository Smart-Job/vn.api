# Bàn giao FE — cập nhật API ngày 04/11/2026

Tài liệu này gom các thay đổi BE trong session: **hồ sơ cá nhân**, **việc làm tương tự** và **trang công ty công khai**. Đây là contract đã implement trong repo; môi trường FE cần bản BE có các thay đổi này. Mọi đường dẫn bên dưới đã gồm tiền tố `/api/v1`. Response thành công dùng wrapper `ApiResponse`:

```json
{
  "data": {},
  "message": "Thông báo theo ngôn ngữ người dùng",
  "statusCode": 200,
  "success": true
}
```

FE có thể gửi `Accept-Language: vi` hoặc `en` để nhận thông báo và tên lookup phù hợp. Khi lỗi, dựa vào HTTP status và `message` trong wrapper; các mã lỗi viết trong tài liệu là tên key ở BE.

## 1. Danh sách endpoint

| Method | Endpoint | Xác thực | Dùng cho |
| --- | --- | --- | --- |
| `GET` | `/api/v1/users/me` | Bearer token | Đọc hồ sơ cá nhân |
| `PATCH` | `/api/v1/users/me` | Bearer token | Sửa hồ sơ cá nhân |
| `POST` | `/api/v1/files/upload` | Bearer token | Tải avatar (`type=avatar`); API có sẵn |
| `GET` | `/api/v1/posts/{id}/similar?limit=6` | Công khai | Khối việc làm tương tự |
| `GET` | `/api/v1/companies/{id}` | Công khai | Hồ sơ công ty và số tin đang tuyển |
| `GET` | `/api/v1/companies/{id}/posts?page=0&size=20` | Công khai | Danh sách việc của công ty |

`GET /api/v1/auth/me` và đối tượng `user` trong response đăng nhập hiện cũng có các trường hồ sơ cá nhân mới. `GET /api/v1/posts/{id}` và `POST /api/v1/posts/search` giữ phần `company` dạng **tóm tắt** (`id`, `name`, `tradeName`, `logoUrl`, `verificationStatus`).

## 2. Hồ sơ cá nhân

### Đọc hồ sơ

`GET /api/v1/users/me` trả `data` cùng kiểu `CurrentUserResponse` của `/auth/me`:

```json
{
  "id": 1,
  "email": "user@example.com",
  "fullName": "Nguyễn Văn A",
  "phone": "0912345678",
  "dateOfBirth": "1998-05-20",
  "avatarFileId": 42,
  "avatarUrl": "https://api.example.com/api/v1/files/42/download",
  "role": "JOB_SEEKER",
  "roleNames": [],
  "permissions": [],
  "active": true,
  "emailVerified": true
}
```

`phone`, `dateOfBirth`, `avatarFileId`, `avatarUrl` là `null` nếu chưa khai báo. Dữ liệu này thuộc **tài khoản**, không tự đồng bộ với hồ sơ trong từng CV.

### Cập nhật

`PATCH /api/v1/users/me`, `Content-Type: application/json`:

```json
{
  "fullName": "Nguyễn Văn B",
  "phone": "+84912345678",
  "dateOfBirth": "1998-05-20",
  "avatarFileId": 42
}
```

- Chỉ trường **có mặt** trong request mới thay đổi. Có thể gửi một trường hoặc nhiều trường.
- Gửi `null` để xóa `phone`, `dateOfBirth` hoặc `avatarFileId`; không thể xóa `fullName`.
- `fullName`: sau khi bỏ khoảng trắng đầu/cuối phải khác rỗng, tối đa 100 ký tự.
- `phone`: 9–15 chữ số, có thể có dấu `+` ở đầu; gửi `null` để xóa, không gửi chuỗi rỗng.
- `dateOfBirth`: `YYYY-MM-DD`, không ở tương lai.
- `avatarFileId`: ID dương của file loại `avatar` do chính tài khoản hiện tại tải lên. Response PATCH trả lại toàn bộ hồ sơ mới, gồm `avatarUrl`.
- API này không cập nhật `email`, `role`, `roleNames` hay `permissions`.

**Luồng đổi ảnh:** gửi `multipart/form-data` tới `POST /api/v1/files/upload`, hai phần là `file` (ảnh) và `type` = `avatar`; lấy `data.id` từ response upload rồi gửi `{ "avatarFileId": data.id }` tới PATCH. Để gỡ ảnh, gửi `{ "avatarFileId": null }`. FE nên cập nhật state người dùng từ `data` của PATCH để avatar/tên mới hiện ngay trên header.

Request sai định dạng, ngày sinh tương lai hoặc file avatar không hợp lệ/không thuộc người dùng trả 400. Thiếu hoặc sai token trả 401.

## 3. Việc làm tương tự ở trang chi tiết tin

Gọi `GET /api/v1/posts/{id}/similar?limit=6` sau khi biết ID tin đang xem. `limit` mặc định 6, được giới hạn trong 1–12. `data` là **mảng `EmployerPostResponse`**, cùng cấu trúc thẻ việc của `POST /api/v1/posts/search` (không phải `Page`, không có `content`).

```json
{
  "data": [
    {
      "id": 101,
      "title": "Chuyên viên Customer Success",
      "company": {
        "id": 7,
        "name": "FlexTech Vietnam",
        "tradeName": "FlexTech",
        "logoUrl": "https://api.example.com/api/v1/files/45/download",
        "verificationStatus": "VERIFIED"
      },
      "salary": { "salaryMode": "RANGE", "min": 20000000, "max": 30000000 },
      "status": "ACTIVE"
    }
  ],
  "message": "Lấy danh sách việc làm thành công",
  "statusCode": 200,
  "success": true
}
```

Ví dụ trên chỉ hiện một số trường của `EmployerPostResponse`; thẻ thực tế có thêm địa điểm, vị trí, kỹ năng, hạn nộp, nhãn nổi bật và các trường bài đăng hiện có.

- Tin đang xem không xuất hiện trong kết quả.
- Chỉ gợi ý tin còn nhận hồ sơ của công ty đã xác minh, không bị Admin ẩn. Xếp hạng theo vị trí, kỹ năng chung, cấp kinh nghiệm, tỉnh/thành và hình thức làm việc; khi điểm bằng nhau dùng độ ưu tiên hiển thị và độ mới.
- Tin gốc phải xem được qua `GET /posts/{id}`; tin không tồn tại, chưa công khai hoặc bị ẩn trả 404 (`EMPLOYER_POST_NOT_FOUND`). Tin gốc đã đóng vẫn có thể nhận danh sách gợi ý nếu trang chi tiết của nó còn công khai.
- Nếu `data` là `[]`, FE ẩn khối “Việc làm tương tự”. Bấm thẻ thì mở `/posts/{job.id}` theo route FE đang dùng.

## 4. Trang công ty công khai

Từ `GET /api/v1/posts/{id}` hoặc thẻ việc, dùng `data.company.id` để mở route trang công ty của FE. Khi vào trang, gọi song song:

1. `GET /api/v1/companies/{companyId}` — hồ sơ công ty.
2. `GET /api/v1/companies/{companyId}/posts?page=0&size=20` — tin đang tuyển.

### Hồ sơ công ty

`GET /api/v1/companies/{id}` trả `data` dạng `PublicCompanyResponse`:

```json
{
  "id": 7,
  "companyType": "JOINT_STOCK_COMPANY",
  "taxCode": "0123456789",
  "name": "Cong ty Co phan FlexTech Vietnam",
  "tradeName": "FlexTech Vietnam",
  "tradeNameSameAsRegisteredName": false,
  "website": "https://flextech.example",
  "noWebsite": false,
  "activityFieldCodes": ["IT"],
  "mainActivityCode": "IT",
  "market": "Vietnam",
  "targetCustomers": "Businesses",
  "phone": "0912345678",
  "address": {
    "detailAddress": "72 Le Loi",
    "province": { "code": 79, "name": "Thành phố Hồ Chí Minh" }
  },
  "logoUrl": "https://api.example.com/api/v1/files/45/download",
  "noLogo": false,
  "description": "Giới thiệu công ty",
  "employeeBenefits": "Phúc lợi nhân viên",
  "imageUrls": ["https://api.example.com/api/v1/files/46/download"],
  "verificationStatus": "VERIFIED",
  "openPostCount": 3
}
```

`openPostCount` là số tin hiện còn nhận hồ sơ, không bị Admin ẩn. Các trường chưa khai báo có thể là `null` hoặc mảng rỗng. Địa chỉ có thêm thông tin phường/xã, tỉnh/thành và tọa độ nếu công ty đã nhập. Response công khai không chứa tài khoản chủ sở hữu, ID file, giấy tờ hoặc lịch sử xác minh.

### Tin tuyển dụng của công ty

`GET /api/v1/companies/{id}/posts?page=0&size=20` trả `data` là `Page<EmployerPostResponse>`:

```json
{
  "content": [ { "id": 101, "title": "Chuyên viên Customer Success", "company": { "id": 7, "name": "FlexTech Vietnam" } } ],
  "totalElements": 3,
  "totalPages": 1,
  "number": 0,
  "size": 20
}
```

JSON trên minh họa `data` và lược bớt trường của từng bài đăng. `page` mặc định 0, `size` mặc định 20, tối đa 100. Danh sách được sắp theo ngày đăng mới nhất và chỉ gồm tin còn nhận hồ sơ của **đúng công ty đó**. Nếu không có tin, `content` rỗng và `totalElements = 0`; FE vẫn có thể hiển thị hồ sơ công ty.

Công ty không tồn tại, bị xóa hoặc chưa xác minh trả 404 (`PUBLIC_COMPANY_NOT_FOUND`) ở cả hai API. FE có thể dùng `openPostCount` cho nhãn “Đang tuyển N công việc”, dùng `totalPages`/`number` để phân trang, và ẩn phần liên hệ/hình ảnh khi dữ liệu tương ứng trống.

## 5. Điểm tích hợp FE cần cập nhật

1. Thêm màn chỉnh sửa hồ sơ, nạp dữ liệu từ `/users/me`, upload avatar trước PATCH, cập nhật state sau khi lưu.
2. Ở trang chi tiết tin, gọi `/posts/{id}/similar` để lấp phần dưới nội dung; dùng component thẻ việc sẵn có.
3. Cho tên/logo công ty trong bài đăng dẫn tới trang công ty qua `company.id`.
4. Trang công ty dùng hai API `/companies/{id}` và `/companies/{id}/posts`; `company` lồng trong bài đăng vẫn là bản tóm tắt.

Các API chi tiết còn có trong [hồ sơ cá nhân](user-profile-api.md), [trang công ty](company-page-api.md) và [API bài đăng/ứng tuyển](application-api.md).

## 6. Cập nhật ứng tuyển ngày 05/11/2026

`GET /api/v1/posts/{postId}/apply-eligibility` hiện trả **mọi CV chưa xóa** của ứng viên trong `data.resumes`, kể cả CV mới tạo hoặc import có `html = null`. `canApply` chỉ bị chặn vì CV khi tài khoản **không có CV nào**; `reason` vẫn là `NO_READY_RESUME` để FE không phải đổi nhánh xử lý. Các lý do khác như tin đã đóng, đã ứng tuyển hoặc thời gian chờ nộp lại vẫn được áp dụng.

`POST /api/v1/posts/{postId}/applications` và thao tác đổi CV đã nộp cũng chấp nhận CV chưa lưu HTML. BE lưu snapshot profile/các mục CV và revision template; file gốc PDF/DOCX không được đính kèm vào đơn. FE nên cho xem trước nội dung CV trước khi gửi. `phone` trong eligibility sẽ lấy từ tài khoản nếu CV được chọn chưa có số điện thoại; request nộp đơn vẫn yêu cầu số điện thoại hợp lệ.
