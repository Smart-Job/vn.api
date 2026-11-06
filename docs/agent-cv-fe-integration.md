# Tạo CV qua trợ lý AI: tích hợp FE

Người dùng mô tả thông tin của mình trong khung chat, trợ lý tự dựng CV. **CV chỉ được tạo sau khi người dùng chọn template.**

FE không cần gọi API mới. Vẫn dùng `POST /api/v1/agent/chat`, có thêm:

- Request: trường `templateRevisionId`.
- Response: trường `action`.

Tài liệu chung về API chat: `docs/agent.md`.

---

## 1. Luồng

```text
Người dùng: "Tạo CV giúp mình, mình là Backend Developer, 3 năm Java ở công ty ABC..."
   │
   ▼  POST /agent/chat { message, conversationId? }
Response: reply = "Bạn chọn một mẫu nhé", action.type = SELECT_RESUME_TEMPLATE      ← chưa có CV nào
   │
   ▼  FE gọi POST /resume-templates/search rồi hiện danh sách mẫu
Người dùng chọn một mẫu
   │
   ▼  POST /agent/chat { message: "Mình chọn mẫu Modern", conversationId, templateRevisionId }
Response: reply = "Đã tạo CV...", action.type = RESUME_CREATED, action.resumeId = 12 ← CV đã được lưu
   │
   ▼  FE hiện nút mở CV: /cv/edit/12
```

---

## 2. FE cần làm

### Bước 1: xử lý `action` sau mỗi lượt chat

Hiển thị `reply` như bình thường, rồi xem `data.action`:

| `action` | FE làm gì |
| --- | --- |
| `null` | Không làm gì thêm |
| `type = SELECT_RESUME_TEMPLATE` | Mở danh sách template (bước 2) |
| `type = RESUME_CREATED` | Hiện nút mở CV theo `action.resumeId` (bước 4) |

```ts
type AgentAction =
  | { type: 'SELECT_RESUME_TEMPLATE' }
  | { type: 'RESUME_CREATED'; resumeId: number; resumeTitle: string };

interface AgentChatResponse {
  reply: string;
  conversationId: number | null;
  resumeId: number | null;
  jobs: HomeJob[];
  action: AgentAction | null; // mới
}
```

### Bước 2: lấy danh sách template

Dùng API đã có, cần token. API này chỉ trả về các mẫu đang hoạt động:

```http
POST /api/v1/resume-templates/search
{ "page": 0, "size": 20 }
```

Mỗi mẫu dùng các trường: `name`, `nameEn`, `description`, `thumbnailUrl`, và **`revisionId`**.

### Bước 3: gửi template đã chọn

```http
POST /api/v1/agent/chat
Authorization: Bearer <accessToken>

{
  "message": "Mình chọn mẫu Modern",
  "conversationId": 55,
  "templateRevisionId": 3
}
```

- `templateRevisionId` lấy từ **`revisionId`** của template, **không phải `id`**.
- `conversationId` là **bắt buộc về mặt nghiệp vụ**. BE đọc thông tin người dùng đã mô tả từ lịch sử đoạn chat. Thiếu nó thì BE không có gì để dựng CV, trừ khi chính `message` có đủ thông tin.
- `message` không được rỗng. Nên gửi câu có tên mẫu, vì câu này sẽ hiện trong đoạn chat.

### Bước 4: mở CV vừa tạo

Khi nhận `RESUME_CREATED`, hiện nút dẫn tới `/cv/edit/{resumeId}`, tên CV là `action.resumeTitle`.

CV này có dữ liệu có cấu trúc và `version.html = null` cho đến khi màn soạn CV lưu lần đầu. Nó có `resumeSource = BUILDER` và `version.templateHtml` để mở editor. CV từ `POST /resumes/import` có `resumeSource = UPLOADED`, xem file gốc qua `sourceFile` và không mở editor.

---

## 3. Bắt buộc lưu ý

1. **Chỉ gửi `templateRevisionId` đúng một lần, ngay sau khi người dùng chọn mẫu.** Mỗi lần gửi có giá trị này có thể tạo thêm một CV mới.
   - Khóa nút chọn trong lúc chờ để tránh bấm hai lần.
   - Sau khi có response, xóa giá trị này. Các tin nhắn sau không được gửi kèm.
2. **Có `templateRevisionId` thì lượt đó chỉ tạo CV.** Trợ lý không tìm việc hay trả lời việc khác. Nếu người dùng muốn hỏi việc khác, FE đóng danh sách mẫu và gửi tin nhắn thường.
3. **Không có `RESUME_CREATED` nghĩa là chưa có CV.** Lượt tạo CV có thể trả `action: null` với HTTP 200 (xem mục 4). Chỉ dựa vào `action`, không dựa vào nội dung `reply`.
4. **Chờ response lượt 1 xong mới hiện danh sách mẫu.** Tin nhắn được lưu bất đồng bộ ngay sau đó, nên người dùng phải có thời gian chọn mẫu thì lịch sử mới kịp có đủ.
5. Mỗi lượt có thể mất **vài chục giây**, nhất là lượt tạo CV. Giữ trạng thái "đang trả lời…".

---

## 4. Các trường hợp không tạo được

| Tình huống | Kết quả | FE làm gì |
| --- | --- | --- |
| Khách chưa đăng nhập muốn tạo CV | HTTP 200, `action: null`, `reply` nhắc đăng nhập | Hiển thị `reply` |
| Đã đủ 20 CV (lượt 1) | HTTP 200, `action: null`, `reply` nhắc xóa bớt CV | Hiển thị `reply` |
| Người dùng chưa mô tả gì ("tạo CV cho mình") | HTTP 200, `action: null`, `reply` hỏi thêm thông tin | Hiển thị `reply`, người dùng trả lời tiếp |
| Đã chọn mẫu nhưng thông tin quá ít (chỉ có tên, liên hệ) | HTTP 200, `action: null`, `reply` hỏi thêm | Hiển thị `reply`. Mô tả thêm xong, trợ lý sẽ mời chọn mẫu lại |
| Lỗi khi lưu CV | HTTP 200, `action: null`, `reply` mời thử lại | Hiển thị `reply` |
| `templateRevisionId` sai hoặc mẫu đã tắt | HTTP 400 `RESUME_TEMPLATE_NOT_FOUND` | Báo lỗi, tải lại danh sách mẫu |
| Đã đủ 20 CV (lúc chọn mẫu) | HTTP 400 `RESUME_LIMIT_EXCEEDED` | Báo lỗi |
| Gửi `templateRevisionId` không có token | HTTP 401 | Chuyển sang đăng nhập |
| LLM lỗi hoặc quá thời gian | HTTP 503 `AGENT_UNAVAILABLE` | Cho thử lại |

---

## 5. Ví dụ response

Lượt 1, mời chọn mẫu:

```json
{
  "data": {
    "reply": "Mình đã ghi nhận thông tin của bạn. Bạn chọn một mẫu CV để mình tạo nhé!",
    "conversationId": 55,
    "resumeId": null,
    "jobs": [],
    "action": { "type": "SELECT_RESUME_TEMPLATE" }
  }
}
```

Lượt 2, đã tạo CV:

```json
{
  "data": {
    "reply": "Mình đã tạo xong \"CV Backend Developer\". Bạn mở ra để xem và chỉnh sửa nhé!",
    "conversationId": 55,
    "resumeId": null,
    "jobs": [],
    "action": { "type": "RESUME_CREATED", "resumeId": 12, "resumeTitle": "CV Backend Developer" }
  }
}
```

Trường `resumeId` ở ngoài là CV người dùng **đính kèm** khi hỏi, không phải CV vừa tạo. CV vừa tạo nằm ở `action.resumeId`.

---

## 6. Giới hạn hiện tại

- **`action` không được lưu.** `GET /agent/conversations/latest` và `/{id}` không trả `action`. Nếu tải lại trang lúc đang chọn mẫu, danh sách mẫu mất; người dùng nhắn lại "tạo CV" để được mời chọn lại. Nút mở CV cũng mất, nhưng CV vẫn nằm trong danh sách CV của họ.
- **Trợ lý chỉ đọc 10 tin nhắn gần nhất**, mỗi tin tối đa 2000 ký tự. Thông tin mô tả ở quá xa sẽ không được dùng.
- **Trợ lý không tự thêm thông tin người dùng chưa nêu.** Thiếu họ tên hoặc email thì BE lấy từ tài khoản. Kinh nghiệm thiếu chức danh sẽ để trống, người dùng phải điền trên màn soạn CV.
- Chưa dựng các mục phụ (giải thưởng, hoạt động, sở thích…), người dùng thêm trên màn soạn CV.
