# Đề xuất việc cho Backend để cải thiện trải nghiệm

Cập nhật: 08/11/2026. Danh sách gom từ lúc làm FE cho 3 app (ứng viên, tuyển dụng, admin). Mỗi mục nêu **vấn đề**, **FE đang tạm xử lý thế nào**, và **đề xuất API**. Các nhận định đã được đối chiếu lại với code backend trong working tree nhánh `dev` ngày 08/11/2026. Thứ tự trong mỗi nhóm là mức ưu tiên.

**Trạng thái triển khai:** Mục **1.1 đã được code và kiểm tra bằng test**, nhưng thay đổi còn ở working tree backend, chưa commit/deploy. FE chỉ nên bỏ phần xử lý tạm sau khi API của môi trường FE sử dụng đã được cập nhật.

Ký hiệu ưu tiên: **P1** là FE đang sai hoặc thiếu rõ rệt; **P2** là FE làm được nhưng tốn nhiều lệnh gọi hoặc chỉ đúng một phần; **P3** là nên có.

---

## 1. Dùng chung cả hệ thống

### 1.1. Mã lỗi ổn định trong payload lỗi — Đã code ở BE (P1)
- **Trước đây:** lỗi chỉ có `statusCode` và `message` đã dịch theo ngôn ngữ. Các khoá như `APPLICATION_POSITIONS_FILLED` chỉ nằm trong backend.
- **Đã triển khai:** response lỗi có thêm `code` ở cấp cao nhất. Với lỗi dùng `ErrorMessage`, giá trị là tên enum; lỗi không có mã riêng dùng mã `COMMON_*` theo loại lỗi. Các luồng lỗi xác thực, validation, MVC và Support cũng trả `code`. `statusCode`, `message` và `data` vẫn giữ; riêng Support vẫn giữ thêm `data.code` để tương thích.
- **Ví dụ khi vị trí đã tuyển đủ:**

  ```json
  {
    "success": false,
    "statusCode": 400,
    "code": "APPLICATION_POSITIONS_FILLED",
    "message": "Vị trí tuyển dụng đã đủ số lượng"
  }
  ```

- **FE cần cập nhật:** dùng `code` để phân nhánh xử lý, dùng `message` để hiển thị. Khi API mới đã được triển khai lên môi trường FE, có thể bỏ lượt gọi lại `apply-eligibility` chỉ để suy ra lý do sau khi nộp đơn thất bại. Vẫn dùng `apply-eligibility` nếu cần kiểm tra điều kiện trước khi nộp.

### 1.2. Cờ `hasPassword` cho người dùng — P1
- **Hiện tại:** FE đoán tài khoản đăng nhập bằng Google qua `loginMethod` lưu ở trình duyệt. Đổi máy hoặc xoá dữ liệu trình duyệt là khoá nhầm hoặc mở nhầm nút đổi mật khẩu.
- **Đề xuất:** `GET /users/me` trả `hasPassword: boolean`, kèm `authProviders: ["GOOGLE", ...]` nếu tiện.

### 1.3. Đẩy sự kiện thay vì để FE hỏi lại — P2
- **Hiện tại:** FE hỏi lại 10 giây một lần, tối đa khoảng 10 phút, ở hai chỗ: AI chấm CV (danh sách và chi tiết đơn phía tuyển dụng) và AI rà soát tin (admin).
- **Đề xuất:** backend đã có kênh SSE thông báo; mở rộng kênh đó để phát sự kiện `application.ai.completed` và `post.risk.completed` kèm id (và trạng thái `FAILED`/`UNAVAILABLE` khi phù hợp), rồi FE tải lại tài nguyên tương ứng.

### 1.4. OpenAPI đầy đủ và đúng — P2
- **Hiện tại:** nhiều schema không khai `required`, và có trường FE đã đọc sai tên (`viewUrl`/`url` thay vì `filePath`).
- **Đề xuất:** khai `required` và enum đầy đủ, để FE sinh model tự động bằng `openapi-typescript` và bắt lệch tên ngay lúc build.

---

## 2. Ứng viên

### 2.1. `needsAction` của phỏng vấn cho phía ứng viên — P1
- **Hiện tại:** `InterviewServiceImpl.search` đặt `filter.setNeedsAction(null)`, và `needsAction` chỉ được tính cho phía tuyển dụng. Vì vậy bộ lọc "cần tôi trả lời" trên màn phỏng vấn của ứng viên không có tác dụng.
- **FE tạm xử lý:** lọc `SCHEDULED + upcoming` rồi tự bỏ những buổi đang có yêu cầu dời lịch.
- **Đề xuất:** với ứng viên, `needsAction = true` khi buổi phỏng vấn đang SCHEDULED, ứng viên chưa xác nhận và không có yêu cầu dời lịch nào đang chờ. Bộ lọc dùng cùng quy tắc này.

### 2.2. Tìm phỏng vấn theo từ khoá — P1
- **Hiện tại:** `filter.setKeyword(null)` ở phía ứng viên, nên ô tìm trên màn phỏng vấn bị bỏ qua.
- **Đề xuất:** cho ứng viên tìm theo tên tin và tên công ty.

### 2.3. Danh sách đơn có tóm tắt offer — P2
- **Hiện tại:** `POST /applications/search` không có `offer`, nên ô "Việc cần làm" ở trang chủ phải gọi chi tiết từng đơn OFFER (giới hạn 5 đơn) để biết hạn trả lời.
- **Đề xuất:** thêm `offerStatus`, `offerExpiresAt` và `canRespondOffer` vào từng dòng của danh sách.

### 2.4. Sắp xếp và lọc theo lúc đổi trạng thái — P2
- **Hiện tại:** danh sách luôn sắp theo `createdAt` giảm dần, nên một đơn nộp đã lâu nhưng vừa đổi trạng thái có thể nằm ngoài trang đầu.
- **Đề xuất:**
  - `ApplicationFilterRequest` nhận `sort: "statusChangedAt,desc"` và `statusChangedFrom`.
  - Thêm cờ `unseenChange: boolean` (ứng viên chưa xem lần đổi trạng thái mới nhất) để FE hiện dấu chấm "mới".

### 2.5. API tổng hợp "việc cần làm" — P3
- **Hiện tại:** ô "Việc cần làm" gọi tới 8 lệnh.
- **Đề xuất:** `GET /me/pending-actions` trả về `{interviews: [...], offers: [...], recentChanges: [...], counts: {...}}`.

### 2.6. Lọc CV theo nguồn ở backend — P2
- **Hiện tại:** backend giới hạn tối đa **20 CV mỗi tài khoản**. FE phải lấy danh sách rồi tự chia hai tab "Tạo trên web" và "Tải lên"; phân trang trong từng tab vì thế không phản ánh đúng truy vấn backend.
- **Đề xuất:** `searchResumes` nhận `resumeSource: BUILDER | UPLOADED`.

### 2.7. Chấm độ hoàn thiện CV — P3
- **Đề xuất:** trả `completeness: {percent, missingSections: [...]}` ở chi tiết CV, để FE hiện thước đo và gợi ý mục còn thiếu. Logic nằm ở backend để thống nhất với AI chấm CV.

### 2.8. Định dạng ảnh CV — P3
- **Hiện tại:** ảnh CV chỉ nhận JPG/PNG, ảnh WEBP bị từ chối.
- **Đề xuất:** nhận thêm WEBP, hoặc nêu rõ danh sách định dạng hợp lệ trong `message` hay một API cấu hình, để FE kiểm tra trước khi tải lên.

### 2.9. Link phòng họp trong phỏng vấn trực tuyến — P3
- **Hiện tại:** buổi phỏng vấn không có trường link. Tệp `.ics` đang trỏ về trang `/interviews/{id}`.
- **Đề xuất:** nếu sau này có link phòng họp ngoài, trả về `meetingUrl`.

---

## 3. Nhà tuyển dụng

### 3.1. Phễu tuyển dụng tính theo lịch sử — P1
- **Hiện tại:** `GET /employer/dashboard/overview` chỉ có số đơn theo trạng thái **hiện tại**. Đơn bị từ chối ở bước phỏng vấn chỉ được tính ở bước đầu, nên tỉ lệ chuyển đổi FE vẽ bị thấp hơn thực tế (trên màn có ghi chú việc này).
- **Đề xuất:** trả về `funnel: {applied, reviewed, interviewed, offered, hired}`, đếm số đơn **đã từng đạt** mỗi bước theo `application_status_history`, lọc được theo `postId` và `recruitmentRound`.

### 3.2. Lượt xem trên dashboard — P2
- **Hiện tại:** lượt xem chi tiết chỉ có theo từng tin và từng ngày (`/employer/posts/{id}/stats`). Bộ đếm `impressions` hiện chỉ ghi **lượt hiển thị trong khối nổi bật**, không phải toàn bộ lượt hiển thị tin.
- **Đề xuất:** thêm `views` tổng của công ty theo khoảng thời gian. Chỉ dùng `impressions` cho phễu toàn hệ thống nếu backend bổ sung cách ghi nhận lượt hiển thị của mọi tin.

### 3.3. Số đã tuyển trên danh sách tin — P2
- **Hiện tại:** muốn hiện "Đã tuyển X/Y" trên từng dòng của danh sách tin thì phải gọi overview cho từng tin. FE mới hiện ở chi tiết tin.
- **Đề xuất:** `EmployerPostResponse` có `hiredCount` và `applicationCount` của đợt hiện tại, cùng `newApplicationCount` (số đơn chưa xem).

### 3.4. Chế độ xem dạng bảng cột với hơn 100 đơn — P2
- **Đối chiếu lại:** `BaseFilter.MAX_SIZE = 100` là giới hạn **mỗi request**, không phải tổng số đơn có thể xem. API tìm đơn đã nhận `statuses: [X]` và `page`, nên FE có thể phân trang riêng từng cột ngay với API hiện tại.
- **Đề xuất còn lại:** nếu muốn giảm số request lúc mở bảng, thêm API `board` trả N đơn đầu của mỗi cột kèm tổng số. FE cần tiếp tục tải trang sau cho từng cột khi cuộn.

### 3.5. Overview nhận `keyword` — P3
- **Hiện tại:** khi đang tìm theo từ khoá, số đếm trên các cột không khớp với kết quả tìm, nên FE phải tự đếm các thẻ đã tải.
- **Đề xuất:** `GET /employer/applications/overview` nhận cùng `keyword`, `appliedFrom` và `appliedTo` với API tìm kiếm.

### 3.6. Đổi trạng thái nhanh và hàng loạt — P2
- **Hiện tại:** dòng trong danh sách không có `allowedNextStatuses`, nên muốn đổi trạng thái phải mở chi tiết. Lần mở đầu còn tự chuyển APPLIED sang REVIEWING.
- **Đề xuất:**
  - Danh sách trả `allowedNextStatuses` cho từng dòng.
  - Thêm `PATCH /employer/applications/status` nhận `[{id, version, toStatus, ...}]` để xử lý hàng loạt.
  - Thêm `POST /employer/applications/{id}/mark-viewed`, tách việc đánh dấu đã xem khỏi việc mở chi tiết.

### 3.7. Gia cố điều kiện nhận đơn theo `paidUntil` — P2 (P1 nếu có dữ liệu lệch)
- **Đối chiếu lại:** bảng đợt tuyển suy ra `closeReason = EXPIRED` khi `paidUntil` đã qua, còn `isOpenForApplications` chưa kiểm tra trực tiếp `paidUntil`. Tuy nhiên luồng đăng/gia hạn tin hiện giữ `expireDate <= paidUntil`, nên chưa có bằng chứng ứng viên nộp được sau hạn trong luồng bình thường.
- **Đề xuất:** kiểm tra trực tiếp `paidUntil` ở điều kiện nhận đơn và truy vấn tin đang mở, đồng thời rà dữ liệu cũ xem có bản ghi `expireDate > paidUntil` hoặc `expireDate` rỗng khi `paidUntil` đã hết. Nếu sản phẩm muốn vẫn nhận đơn sau thời hạn hiển thị, cần chốt lại ý nghĩa `paidUntil` và cách đánh dấu `EXPIRED` trước khi sửa.

### 3.8. API trạng thái khởi động của doanh nghiệp — P3
- **Hiện tại:** danh sách khởi động trên dashboard phải gọi 3 API: thông tin công ty, danh sách tin, gói dịch vụ.
- **Đề xuất:** dashboard overview trả thêm `onboarding: {companyVerified, hasPublishedPost, hasPlan}`.

### 3.9. So sánh ứng viên — P3
- **Đề xuất:** `POST /employer/applications/compare` nhận 2–3 id, trả điểm AI, kỹ năng khớp và chưa khớp, kinh nghiệm và kết quả phỏng vấn cùng một hình dạng, để FE dựng bảng so sánh.

---

## 4. Admin

### 4.1. Lọc và sắp xếp tin theo rủi ro AI — P1
- **Hiện tại:** `AdminPostFilterRequest` không có trường lọc rủi ro, và API tìm tin bỏ qua `sortBy`/`sortDirection`. Phần tóm tắt và bộ lọc rủi ro trên FE chỉ áp dụng được cho **trang đang xem**.
- **Đề xuất:** `POST /admin/posts/search` nhận `riskLevels: [HIGH, MEDIUM]`, `riskStatus` và sắp xếp được theo `riskScore desc`. Trả thêm số đếm theo mức rủi ro của toàn bộ kết quả lọc.

### 4.2. Vị trí của câu trích dẫn — P2
- **Hiện tại:** `evidence` chỉ là một chuỗi, và backend chỉ kiểm tra chuỗi đó có xuất hiện đâu đó trong toàn bộ nội dung tin. FE phải tự dò, nên không tô sáng được trích dẫn nằm ở lương, tên công ty hay kinh nghiệm (vì các trường này hiển thị đã định dạng lại).
- **Đề xuất:** mỗi finding có `field` (title, description, salary, ...) cùng `start` và `end` tính trên văn bản đã chuẩn hoá.

### 4.3. Mô tả dạng văn bản thuần — P3
- **Hiện tại:** AI đọc mô tả đã bỏ HTML (Jsoup `.text()`, cắt ở 7000 ký tự) trong khi API trả HTML gốc. Trích dẫn vắt qua hai khối HTML có thể không khớp khi FE dò.
- **Đề xuất:** trả kèm `descriptionText` đúng bản AI đã đọc.

---

## 5. Gợi ý thứ tự làm
1. **1.1 mã lỗi đã code ở BE:** chờ deploy rồi FE chuyển sang xử lý theo `code`.
2. Nhóm P1 tiếp theo: **1.2 hasPassword**, **2.1/2.2 phỏng vấn ứng viên**, **4.1 lọc theo rủi ro**.
3. **3.6 tách việc xem chi tiết khỏi đổi trạng thái**, **3.1 phễu theo lịch sử** và **3.3 số đã tuyển trên danh sách tin**: ưu tiên cho màn quản lý tuyển dụng.
4. **3.7 paidUntil:** rà dữ liệu trước; ưu tiên nâng lên P1 nếu phát hiện bản ghi lệch hoặc API nhận đơn sau hạn.
5. Còn lại làm dần. Khi backend có trường mới, báo để FE bỏ phần tạm xử lý tương ứng.
