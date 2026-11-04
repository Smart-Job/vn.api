# Trang công ty công khai

FE lấy `company.id` từ response bài tuyển dụng để mở trang công ty. Các API dưới đây có tiền tố `/api/v1`, không cần đăng nhập và bọc dữ liệu trong `ApiResponse`.

## `GET /companies/{id}`

Trả hồ sơ công khai của công ty đã xác minh. `data` gồm:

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
  "address": { "detailAddress": "72 Le Loi", "province": { "code": 79, "name": "Thành phố Hồ Chí Minh" } },
  "logoUrl": "https://api.phhjob.click/api/v1/files/45/download",
  "noLogo": false,
  "description": "Giới thiệu công ty",
  "employeeBenefits": "Phúc lợi nhân viên",
  "imageUrls": ["https://api.phhjob.click/api/v1/files/46/download"],
  "verificationStatus": "VERIFIED",
  "openPostCount": 3
}
```

`openPostCount` đếm các tin hiện còn nhận hồ sơ và không bị Admin ẩn. Các trường chưa khai báo có thể là `null` hoặc mảng rỗng. Response không chứa tài khoản chủ sở hữu, ID file, giấy tờ hay lịch sử xác minh. Công ty không tồn tại, bị xóa hoặc chưa xác minh trả 404 `PUBLIC_COMPANY_NOT_FOUND`.

## `GET /companies/{id}/posts?page=0&size=20`

Trả `Page<EmployerPostResponse>` giống `POST /posts/search` (`data.content`, `totalElements`, `totalPages`, `number`, `size`). Chỉ chứa tin của công ty đó còn nhận hồ sơ, đã tới ngày đăng, chưa hết hạn và không bị Admin ẩn; tin mới nhất trước. `page` mặc định 0, `size` mặc định 20 và tối đa 100. Công ty không có tin thì trang rỗng. Công ty chưa công khai trả cùng lỗi 404 như API chi tiết.

FE có thể gọi hai API song song khi mở trang. Dùng `openPostCount` cho số tin đang tuyển và phân trang danh sách tin bằng `page`/`size`.
