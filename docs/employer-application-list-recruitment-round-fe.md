# FE: Đợt tuyển trên màn danh sách hồ sơ ứng tuyển

## Mục tiêu

Màn **Hồ sơ ứng tuyển** của nhà tuyển dụng cần cho biết mỗi hồ sơ thuộc đợt tuyển nào và cho phép xem hồ sơ theo từng đợt của một tin. Màn chi tiết bài đăng đã có danh sách đợt và nút **Xem hồ sơ**; nút này cần mở đúng phạm vi trên màn danh sách.

Đây là hướng dẫn triển khai FE dựa trên contract BE hiện có. Các API bên dưới có tiền tố `/api/v1`, yêu cầu Bearer token của `EMPLOYER`, và dữ liệu nằm trong trường `data` của `ApiResponse`.

## Hành vi giao diện

| Phạm vi | Bộ lọc đợt | Danh sách |
| --- | --- | --- |
| **Tất cả tin tuyển dụng** | Ẩn hoặc vô hiệu hóa; không gửi `recruitmentRound`. | Hiện tất cả hồ sơ, kèm tên tin và nhãn `Đợt N` trên từng dòng. Số đợt chỉ có ý nghĩa trong từng tin. |
| **Một tin được chọn** | Gọi API danh sách đợt; có lựa chọn **Tất cả đợt** và từng `Đợt N`. | Lọc theo `postId`; nếu chọn một đợt thì lọc thêm `recruitmentRound`. |
| **Đi từ nút Xem hồ sơ của một đợt** | Chọn sẵn tin và số đợt của nút vừa bấm. | Chỉ hiện hồ sơ thuộc đúng tin và đợt đó. |

Đề xuất khi người dùng chọn một tin trực tiếp trên màn danh sách: chọn đợt có `current: true` theo mặc định và cho phép đổi sang **Tất cả đợt**. `current` nghĩa là đợt **mới nhất**, không đảm bảo tin đang nhận hồ sơ. Khi chọn lại **Tất cả tin tuyển dụng**, xóa số đợt đang chọn. Khi đổi tin hoặc đợt, đặt `page = 0`.

Trên mỗi dòng hồ sơ, hiển thị `Đợt {application.recruitmentRound}` cạnh tên tin hoặc trong cột riêng. Giữ nhãn này cả khi đang lọc theo một đợt, để người dùng nhận biết nguồn hồ sơ. `interviewSummary.currentRoundNo` là **vòng phỏng vấn**, không phải đợt tuyển.

## API cần gọi

1. Bộ lọc tin: dùng `POST /employer/posts/search` như hiện tại. Mỗi tin trong response có `id`, `recruitmentRound` và các trường khác.
2. Khi đã chọn tin, gọi `GET /employer/posts/{postId}/recruitment-rounds`. Response là mảng giảm dần theo `number`, mỗi phần tử có `number`, `openedAt`, `closedAt`, `closeReason`, `positions`, `legacy`, `current`.
3. Lấy hồ sơ bằng `POST /employer/applications/search`. Gửi `postId` khi chọn một tin và `recruitmentRound` khi chọn một đợt. Bỏ field `recruitmentRound` để lấy mọi đợt, **kể cả khi đã có `postId`**.
4. Lấy số đếm các tab trạng thái bằng `GET /employer/applications/overview`. Truyền cùng `postId`, `recruitmentRound`, `keyword`, `appliedFrom`, `appliedTo` như request danh sách. API overview tự trả số đếm của mọi trạng thái nên không truyền `statuses` vào đây.

Ví dụ khi chọn đợt 2 của tin 42 và tab **Đang xem xét**:

```http
POST /api/v1/employer/applications/search
Content-Type: application/json

{
  "postId": 42,
  "recruitmentRound": 2,
  "statuses": ["REVIEWING"],
  "page": 0,
  "size": 20
}
```

```http
GET /api/v1/employer/applications/overview?postId=42&recruitmentRound=2
```

Khi chọn **Tất cả đợt**, bỏ `recruitmentRound` ở cả hai request. Khi chọn **Tất cả tin tuyển dụng**, bỏ cả `postId` và `recruitmentRound`. Các bộ lọc từ khóa/ngày phải được giữ đồng nhất giữa danh sách và overview. Dùng `data.items[].recruitmentRound` để hiện nhãn, không suy đoán đợt từ `appliedAt` hoặc ngày của bài đăng.

## Điều hướng từ chi tiết bài đăng

Nút **Xem hồ sơ** của từng dòng đợt chuyển sang màn danh sách với `postId` và `recruitmentRound = round.number`. Ví dụ query state FE có thể là `?postId=42&recruitmentRound=2`; đây là **đề xuất route FE**, không phải API BE. Màn danh sách đọc state này, nạp danh sách đợt của tin và chọn đúng đợt trước khi lấy hồ sơ/overview. Nút **Hồ sơ mọi đợt** chỉ truyền `postId`.

Nếu query có số đợt không thuộc tin đã chọn, bỏ số đợt đó và thông báo ngắn rằng bộ lọc không còn hợp lệ. Khi đổi tin nhanh, chỉ áp dụng response danh sách đợt của tin đang được chọn để tránh hiển thị dữ liệu cũ.

## Trạng thái và dữ liệu cũ

- Đợt có `legacy: true` vẫn hiển thị `Đợt N`. `openedAt`/`closedAt` có thể `null`; hiển thị dấu `—` cho mốc thiếu, không tự suy ra ngày.
- Đợt mới nhất có thể đã đóng hoặc hết hạn. Dùng `closeReason`/`closedAt` của API đợt để ghi trạng thái đợt; không diễn giải `current: true` là “Đang nhận hồ sơ”.
- Khi xem chi tiết một hồ sơ lần đầu, BE có thể đổi `APPLIED` thành `REVIEWING`; tải lại danh sách và overview để số đếm khớp.
- Sau khi mở lại bài, cập nhật chỉ tiêu hoặc nhận offer cuối cùng, tải lại bài, danh sách đợt và số đếm nếu màn này đang mở.

## Tiêu chí nghiệm thu

- [ ] Cùng một tin có đợt 1 và đợt 2: chọn từng đợt chỉ thấy đúng hồ sơ và số đếm trạng thái của đợt đó.
- [ ] Chọn **Tất cả đợt** thấy hồ sơ của cả hai đợt; mỗi dòng có nhãn đợt đúng từ response.
- [ ] Chọn **Tất cả tin tuyển dụng** không áp dụng số đợt cũ của tin vừa bỏ chọn.
- [ ] Nút **Xem hồ sơ** ở chi tiết bài đăng mở đúng tin và đợt; nút **Hồ sơ mọi đợt** mở đúng tin và tất cả đợt.
- [ ] Chuyển tab trạng thái, tìm kiếm, lọc ngày hoặc đổi trang vẫn giữ đúng tin/đợt; đổi tin/đợt đưa về trang 0.
- [ ] Đợt `legacy: true` với mốc thời gian thiếu vẫn hiển thị được và lọc hồ sơ bình thường.

Xem contract và quy tắc nghiệp vụ đầy đủ tại [application-recruitment-round-fe-integration.md](application-recruitment-round-fe-integration.md).
