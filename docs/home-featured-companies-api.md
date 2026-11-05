# API công ty nổi bật và tìm kiếm công ty

Tài liệu cho FE tích hợp danh sách công ty trên màn Home và trang tìm kiếm công ty. Các endpoint có tiền tố `/api/v1`, đều là `GET` công khai, không cần đăng nhập. Response được bọc trong `ApiResponse` với `data`, `message`, `statusCode`, `success`.

## 1. Công ty nổi bật trên Home

```http
GET /api/v1/companies/featured?limit=8
```

| Tham số | Kiểu | Mặc định | Giới hạn | Ý nghĩa |
| --- | --- | --- | --- | --- |
| `limit` | integer | `8` | `1–20` | Số công ty trả về. Giá trị nhỏ hơn 1 được nâng lên 1; lớn hơn 20 được hạ xuống 20. |

`data` là một mảng thẻ công ty. Chỉ lấy công ty đã xác minh (`VERIFIED`), chưa bị xóa và đang có **ít nhất một tin tuyển dụng mở**. Nếu không có công ty phù hợp, `data` là `[]`.

Ví dụ:

```json
{
  "data": [
    {
      "id": 7,
      "name": "Công ty Cổ phần FlexTech Việt Nam",
      "tradeName": "FlexTech",
      "logoUrl": "https://api.phhjob.click/api/v1/files/45/download",
      "provinceCode": 79,
      "provinceName": "Thành phố Hồ Chí Minh",
      "planCode": "VIP",
      "planName": "VIP",
      "badgeLabel": "Nhà tuyển dụng VIP",
      "listingPriority": 1,
      "openPostCount": 3
    }
  ],
  "message": "Lấy danh sách công ty thành công",
  "statusCode": 200,
  "success": true
}
```

## 2. Tìm kiếm công ty

```http
GET /api/v1/companies/search?keyword=flex&page=0&size=20
```

| Tham số | Kiểu | Mặc định | Giới hạn | Ý nghĩa |
| --- | --- | --- | --- | --- |
| `keyword` | string | rỗng | — | Tìm trong tên đăng ký (`name`) và tên thương mại (`tradeName`), không phân biệt hoa thường. Bỏ trống để lấy tất cả công ty công khai. |
| `page` | integer | `0` | tối thiểu `0` | Số trang, bắt đầu từ 0. Giá trị âm được tính là 0. |
| `size` | integer | `20` | `1–100` | Số công ty mỗi trang. Giá trị nhỏ hơn 1 được tính là 20; lớn hơn 100 được hạ xuống 100. |

`data` là `Page<PublicCompanyCardResponse>`. Công ty đã xác minh nhưng chưa có tin đang mở **vẫn xuất hiện** với `openPostCount = 0`. Từ khóa được bỏ khoảng trắng ở hai đầu; `%`, `_` và `\` được tìm như ký tự thông thường, không phải ký tự đại diện. Hiện API chưa hỗ trợ tìm không dấu: `cong ty` không tự khớp `công ty`.

Ví dụ rút gọn của `data` (Spring còn trả thêm các trường phân trang như `first`, `last`, `pageable`):

```json
{
  "data": {
    "content": [
      {
        "id": 7,
        "name": "Công ty Cổ phần FlexTech Việt Nam",
        "tradeName": "FlexTech",
        "logoUrl": "https://api.phhjob.click/api/v1/files/45/download",
        "provinceCode": 79,
        "provinceName": "Thành phố Hồ Chí Minh",
        "planCode": "VIP",
        "planName": "VIP",
        "badgeLabel": "Nhà tuyển dụng VIP",
        "listingPriority": 1,
        "openPostCount": 3
      }
    ],
    "totalElements": 1,
    "totalPages": 1,
    "number": 0,
    "size": 20
  },
  "message": "Lấy danh sách công ty thành công",
  "statusCode": 200,
  "success": true
}
```

Tìm không thấy kết quả trả HTTP 200, `data.content = []`, `totalElements = 0`.

## 3. Quy tắc xếp hạng và số tin

Hai API dùng cùng thứ tự:

1. `listingPriority` của **gói đang có hiệu lực** giảm dần. Gói đã hết hạn, bị thay thế hoặc chưa tới ngày bắt đầu không được dùng để xếp hạng. Khi không có gói trả phí hợp lệ, dùng gói `FREE`.
2. `openPostCount` giảm dần trong cùng mức ưu tiên gói.
3. Tên công ty tăng dần, rồi `id` tăng dần để kết quả ổn định khi hai công ty bằng điểm.

`openPostCount` là số **bài tuyển dụng/công việc đang nhận hồ sơ**, không phải tổng số bài từng đăng. Tin phải có trạng thái `ACTIVE`, đã tới ngày đăng, chưa hết hạn, chưa bị xóa, và trạng thái kiểm duyệt mới nhất không phải `HIDDEN` hoặc `REJECTED`. Số này cùng ý nghĩa với `openPostCount` của `GET /api/v1/companies/{id}`.

## 4. Các trường của thẻ công ty

| Trường | Ý nghĩa |
| --- | --- |
| `id` | ID công ty; dùng mở `GET /api/v1/companies/{id}` và `/companies/{id}/posts`. |
| `name`, `tradeName` | Tên đăng ký và tên thương mại. `tradeName` có thể `null`. |
| `logoUrl` | URL logo tuyệt đối; có thể `null`. |
| `provinceCode`, `provinceName` | Tỉnh/thành trong địa chỉ công ty; có thể `null` nếu chưa khai báo. |
| `planCode`, `planName`, `badgeLabel` | Gói hiện có hiệu lực và nhãn hiển thị. `badgeLabel` có thể `null`, nhất là gói FREE. |
| `listingPriority` | Mức ưu tiên số của gói, dùng để giải thích thứ tự. |
| `openPostCount` | Số tin tuyển dụng hiện đang mở. |

FE nên gọi `GET /companies/featured` cùng `GET /home` và `GET /home/featured-jobs` khi mở Home. Bấm một thẻ công ty thì dùng `id` mở trang công ty; tại đó gọi `GET /companies/{id}` và `GET /companies/{id}/posts`.

Các request mẫu có trong folder **Public - Home** của `postman/smart-job-api.postman_collection.json`.
