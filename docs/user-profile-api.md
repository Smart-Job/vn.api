# Hồ sơ cá nhân

Các API dưới đây cần `Authorization: Bearer <accessToken>` và trả về `ApiResponse` (`data`, `message`, `statusCode`, `success`). Áp dụng cho tài khoản ứng viên, nhà tuyển dụng và admin. Thông tin này thuộc **tài khoản**, độc lập với thông tin trong từng CV.

## Đọc hồ sơ

`GET /api/v1/users/me` trả về `CurrentUserResponse`. `GET /api/v1/auth/me` và đối tượng `user` trong response đăng nhập cũng có các trường hồ sơ mới:

```json
{
  "id": 1,
  "email": "user@example.com",
  "fullName": "Nguyễn Văn A",
  "phone": "0912345678",
  "dateOfBirth": "1998-05-20",
  "avatarFileId": 42,
  "avatarUrl": "https://api.example.com/api/v1/files/42/download",
  "role": "JOB_SEEKER"
}
```

Tài khoản chưa khai báo có `phone`, `dateOfBirth`, `avatarFileId`, `avatarUrl` là `null`.

## Cập nhật hồ sơ

`PATCH /api/v1/users/me` với JSON:

```json
{
  "fullName": "Nguyễn Văn B",
  "phone": "+84912345678",
  "dateOfBirth": "1998-05-20",
  "avatarFileId": 42
}
```

Chỉ trường được gửi mới thay đổi. Gửi `null` để xóa `phone`, `dateOfBirth` hoặc `avatarFileId`. `fullName` bắt buộc không rỗng nếu được gửi và tối đa 100 ký tự. `phone` gồm 9–15 chữ số, tùy chọn dấu `+` ở đầu. `dateOfBirth` theo `YYYY-MM-DD`, không ở tương lai.

Để đổi ảnh, trước tiên gọi `POST /api/v1/files/upload` dưới dạng `multipart/form-data` với `file` là ảnh và `type=avatar`. Lấy `data.id` làm `avatarFileId` cho PATCH. File phải thuộc tài khoản đang cập nhật và có loại `avatar`. Response cập nhật trả lại hồ sơ mới, gồm `avatarUrl` để hiển thị ảnh. Không gửi email, vai trò hay quyền trong request này.
