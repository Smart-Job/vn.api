# Mobile: lọc lịch phỏng vấn theo đợt tuyển

BE đã hỗ trợ `recruitmentRound` cho **cả hai** API tìm lịch:

- Nhà tuyển dụng: `POST /api/v1/employer/interviews/search`
- Ứng viên: `POST /api/v1/interviews/search`

Request dùng Bearer token của vai trò tương ứng. Thêm `recruitmentRound` vào body khi cần lọc một đợt của tin:

```json
{
  "postId": 42,
  "recruitmentRound": 2,
  "page": 0,
  "size": 20
}
```

`postId` và `recruitmentRound` đều tùy chọn. Bỏ `recruitmentRound` để lấy lịch của mọi đợt; bỏ cả hai để lấy lịch của mọi tin. Nên chỉ cho chọn đợt sau khi đã chọn một tin, vì “Đợt 2” của các tin khác nhau không phải cùng một đợt. Các filter cũ như `statuses`, `upcoming`, `needsAction`, `from`, `to`, `keyword` vẫn kết hợp được.

Mỗi item trong `data.items` nay có thêm:

```json
{
  "applicationId": 801,
  "recruitmentRound": 2,
  "roundNo": 1,
  "post": { "id": 42, "title": "Lập trình viên" }
}
```

Đây là các field minh họa; response thực tế còn có thông tin lịch, ứng viên/công ty và trạng thái. Hiển thị `Đợt 2` từ **`recruitmentRound`**. `roundNo: 1` nghĩa là **vòng phỏng vấn 1 của hồ sơ**, không phải đợt tuyển 1. Không suy ra đợt tuyển từ ngày phỏng vấn.

Nếu mobile NTD cần danh sách đợt để làm dropdown, gọi `GET /api/v1/employer/posts/{postId}/recruitment-rounds` và dùng `number` của từng đợt. API này yêu cầu vai trò `EMPLOYER`; mobile ứng viên có thể hiển thị nhãn đợt từ từng item nhưng hiện chưa có API riêng để liệt kê mọi đợt của một tin.

Contract đầy đủ: [interview-api.md](interview-api.md).
