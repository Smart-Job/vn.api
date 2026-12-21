# Trợ lý tìm việc AI (`agent`)

Ứng viên hỏi về việc làm bằng ngôn ngữ tự nhiên, có thể đính kèm một CV có sẵn; BE tìm các tin đang mở phù hợp rồi viết câu trả lời. Phần 1–4 dành cho FE, phần 5–9 cho BE.

Đường dẫn có tiền tố `/api/v1`, response bọc trong `ApiResponse` như các API khác (`data`, `message`, `statusCode`, `success`).

---

## 1. Luồng trên màn chat

1. Người dùng gõ câu hỏi.
2. (Tùy chọn) Người dùng đính kèm CV: FE gọi `POST /resumes/search` để lấy danh sách CV của chính họ, cho chọn một CV hoặc không chọn. **Chọn CV là việc của FE**; BE chỉ nhận `resumeId`.
3. FE gọi `POST /agent/chat` với câu hỏi, `resumeId` (nếu có) và `conversationId` (nếu đang tiếp tục một đoạn chat).
4. Hiển thị `reply` (Markdown) và các thẻ việc làm trong `jobs` (tối đa 10).
5. **Đã đăng nhập**: giữ `conversationId` trong response và gửi lại ở câu hỏi sau; BE tự lấy lịch sử, FE không cần gửi `history`. **Khách**: không có `conversationId`, FE tự giữ lịch sử và gửi trong `history`.

Mở màn chat: gọi `GET /agent/conversations/latest` để hiện lại đoạn chat gần nhất; danh sách đoạn chat ở `POST /agent/conversations/search`, mở một đoạn bằng `GET /agent/conversations/{id}` (mục 2b).

Một lượt mất khoảng **9–15 giây** (gọi LLM 2 lần), FE nên hiển thị trạng thái "đang trả lời…" và không cho gửi lặp.

---

## 2. `POST /agent/chat`

**API công khai, không cần token.** Riêng khi gửi `resumeId` (đính kèm CV) hoặc `conversationId` thì phải đăng nhập và gửi `Authorization: Bearer <accessToken>`; thiếu token trả 401.

Có token thì mỗi lượt hỏi đáp được lưu vào đoạn chat: không gửi `conversationId` thì BE tạo đoạn chat mới (tiêu đề là câu hỏi đầu). Tin nhắn được lưu **bất đồng bộ** sau khi trả lời, nên không làm chậm API.

### Request

```json
{
  "message": "Tìm giúp mình việc Java backend ở Hà Nội lương trên 20 triệu",
  "resumeId": 12,
  "conversationId": 55
}
```

| Trường | Bắt buộc | Ràng buộc | Ghi chú |
| --- | --- | --- | --- |
| `message` | Có | 1–2000 ký tự | Câu hỏi hiện tại |
| `resumeId` | Không | CV của chính người gọi, cần token | `null`/bỏ trống = không đính kèm CV |
| `conversationId` | Không | Đoạn chat của chính người gọi, cần token | Bỏ trống = bắt đầu đoạn chat mới. Có giá trị thì BE lấy 10 tin gần nhất từ DB và **bỏ qua `history`** |
| `templateRevisionId` | Không | Template đang hoạt động, cần token | Gửi một lần sau khi người dùng chọn mẫu: lượt đó tạo CV. Xem `docs/agent-cv-fe-integration.md` |
| `history` | Không | Tối đa 50 tin; `role` là `user` hoặc `assistant`; `content` 1–4000 ký tự | Chỉ dành cho khách (không lưu đoạn chat). Cũ → mới, BE dùng 10 tin gần nhất |

### Response

```json
{
  "data": {
    "reply": "Chào bạn, Smart Job đã tìm thấy 2 công việc phù hợp...\n\n1. **Java Backend Developer**...",
    "conversationId": 55,
    "resumeId": 12,
    "jobs": [
      {
        "job": { "id": 101, "title": "Java Backend Developer", "company": { "name": "ABC Tech", "logoUrl": "..." }, "salary": { "...": "..." }, "...": "..." },
        "featured": false,
        "matchScore": 86,
        "matchedSkills": ["Java", "Spring Boot"]
      }
    ]
  },
  "message": "Trợ lý đã trả lời",
  "statusCode": 200,
  "success": true
}
```

| Trường | Ý nghĩa |
| --- | --- |
| `reply` | Câu trả lời dạng Markdown (in đậm, danh sách) |
| `conversationId` | Đoạn chat chứa lượt này, gửi lại ở câu hỏi sau. `null` khi chưa đăng nhập (khách thì lưu `reply` vào `history` với `role: assistant`) |
| `resumeId` | CV đã dùng, `null` nếu không đính kèm |
| `jobs` | Các việc BE đã dùng để trả lời, **tối đa 10**. **Cùng dạng `HomeJobResponse` của `GET /home/featured-jobs`**, FE dùng lại component thẻ việc làm. Rỗng khi câu hỏi không cần tìm việc (vd chào hỏi) |
| `jobs[].matchScore` | Điểm phù hợp 0–100, chỉ có khi tìm theo CV; `null` khi tìm theo tiêu chí |
| `jobs[].matchedSkills` | Kỹ năng trùng với CV (tìm theo CV) hoặc với kỹ năng người dùng hỏi (tìm theo tiêu chí) |
| `jobs[].featured` | Chỉ chính xác khi tìm theo CV; tìm theo tiêu chí luôn `false` |

### Lỗi

| HTTP | `message` (key) | Khi nào |
| --- | --- | --- |
| 400 | `AGENT_VALID_*` | Request sai ràng buộc ở bảng trên |
| 401 | `COMMON_UNAUTHORIZED` | Gửi `resumeId`/`conversationId` mà không có token; hoặc gửi token hết hạn/sai |
| 404 | `RESUME_NOT_FOUND` | `resumeId` không tồn tại hoặc không phải CV của người gọi |
| 404 | `AGENT_CONVERSATION_NOT_FOUND` | `conversationId` không tồn tại hoặc không phải của người gọi |
| 503 | `AGENT_UNAVAILABLE` | Wrapper LLM lỗi, quá thời gian hoặc chưa cấu hình. FE cho phép thử lại |

---

## 2b. Đoạn chat đã lưu (cần token)

| API | Mô tả |
| --- | --- |
| `GET /agent/conversations/latest` | Đoạn chat hoạt động gần nhất kèm toàn bộ tin nhắn. `data = null` nếu chưa có |
| `POST /agent/conversations/search` | Danh sách đoạn chat của người gọi, mới hoạt động trước. Body (tùy chọn): `{ "page": 0, "size": 20, "keyword": "java" }` (`keyword` tìm theo tiêu đề, tối đa 100 ký tự). Trả `PageResponse` |
| `GET /agent/conversations/{id}` | Một đoạn chat kèm tin nhắn; 404 `AGENT_CONVERSATION_NOT_FOUND` nếu không phải của người gọi |

Phần tử danh sách: `{ id, title, lastMessageAt, createdAt }`.

Chi tiết đoạn chat:

```json
{
  "id": 55,
  "title": "Tìm giúp mình việc Java backend ở Hà Nội",
  "lastMessageAt": "2026-10-29T03:00:12Z",
  "createdAt": "2026-10-29T03:00:12Z",
  "messages": [
    { "id": 1, "role": "user", "content": "Tìm giúp mình việc Java...", "resumeId": 12, "jobs": null, "createdAt": "..." },
    { "id": 2, "role": "assistant", "content": "Smart Job đã tìm thấy...", "resumeId": null, "jobs": [ { "job": { "id": 101, "...": "..." }, "matchScore": 86, "...": "..." } ], "createdAt": "..." }
  ]
}
```

`messages[].jobs` là ảnh chụp các thẻ việc lúc trả lời (cùng dạng `jobs` của API chat), nên tin có thể đã đóng hoặc đổi lương sau đó.

Tin nhắn được lưu bất đồng bộ: gọi `latest`/`{id}` ngay sau khi nhận câu trả lời có thể chưa thấy lượt vừa hỏi. FE nên tự thêm lượt vừa hỏi vào màn hình thay vì tải lại.

---

## 3. Các kiểu câu hỏi

| Câu hỏi | BE làm gì | `jobs` |
| --- | --- | --- |
| Nêu tiêu chí: "việc Java ở Hà Nội lương trên 20 triệu", "thực tập remote" | Tìm theo kỹ năng, vị trí, tỉnh, hình thức, loại việc, lương, số năm kinh nghiệm | Có, không có `matchScore` |
| Đính kèm CV: "có việc nào hợp với CV của mình không?" | Chấm điểm giống khối Featured jobs ở trang chủ | Có `matchScore` |
| Đính kèm CV + tiêu chí: "việc theo CV này nhưng ở Hồ Chí Minh" | Tìm theo tiêu chí, kết hợp kỹ năng/kinh nghiệm trong CV | Có |
| Chào hỏi, hỏi chung | Không tìm việc, trả lời trực tiếp | Rỗng |
| Ngoài chủ đề việc làm | Từ chối lịch sự | Rỗng |

Câu trả lời chỉ dựa trên `jobs`; trợ lý được dặn không bịa công việc, công ty hay mức lương.

---

## 4. Lưu ý cho FE

- Khách chưa đăng nhập: ẩn nút đính kèm CV (hoặc yêu cầu đăng nhập), chỉ hỏi theo tiêu chí. Đã đăng nhập thì gửi token như các API khác.
- Token hết hạn thì refresh rồi gửi lại, hoặc gọi không kèm token nếu không đính kèm CV — gửi token hỏng luôn bị 401.
- Đã đăng nhập: chỉ cần gửi `conversationId`; bấm "Đoạn chat mới" thì bỏ `conversationId`. Đổi CV đính kèm giữa chừng vẫn dùng chung đoạn chat.
- Khách: lịch sử do FE giữ trong `history`, chỉ gồm văn bản, không cần gửi lại `jobs`.
- Không tự gắn `resumeId` của người khác: BE luôn kiểm tra CV thuộc người gọi.

---

## 5. Kiến trúc BE

```
POST /api/v1/agent/chat
  AgentController ─► AgentServiceImpl
     0. conversationId? → ConversationService.recentHistory (404 nếu không phải của mình), không thì dùng history
     1. resumeId? → ResumeRepository.findByIdAndUser_Id (404 nếu không phải của mình)
                  → CandidateProfileResolver → AgentResumeSummary (kỹ năng, vị trí, địa điểm, số năm KN)
     2. Bước chọn tool  ── LlmClient.generate ──► wrapper /api/core-ai/llm/generate (Gemini function calling)
          model trả functionCall → AgentToolRegistry → tool.execute(args, AgentContext)
          lặp tối đa max-steps, dừng sớm khi đã có việc
     3. Bước viết câu trả lời ── LlmClient.generate (model AGENT_ANSWER_MODEL) ──► wrapper /api/core-ai/llm/generate
        (AGENT_ANSWER_MODEL trống: LlmClient.chatText ──► wrapper /api/core-ai/chat/text như trước)
          prompt = câu hỏi + CV (nếu có) + danh sách việc (AgentJobSummary, JSON)
     4. Đã đăng nhập mà chưa có conversationId → ConversationService.start (tạo đoạn chat sau khi trả lời thành công)
        publishEvent(ConversationExchangedEvent) ──► ConversationMessageListener (@Async) lưu 2 tin nhắn
  ◄─ AgentChatResponse { reply, conversationId, resumeId, jobs }
```

| Package | Nội dung |
| --- | --- |
| `agent.controller` | `AgentController` |
| `agent.service` | `AgentService`, `impl/AgentServiceImpl` — hai bước ở trên; `ConversationService` — đọc/tạo đoạn chat |
| `agent.entity`, `agent.repository`, `agent.enums` | `Conversation` (bảng `conversations`), `ConversationMessage` (bảng `conversation_messages`, cột `jobs` JSONB) |
| `agent.event` | `ConversationExchangedEvent`, `ConversationMessageListener` — lưu tin nhắn bất đồng bộ |
| `agent.tool` | `AgentTool` (interface), `AgentToolRegistry`, `AgentContext`, `AgentLookupResolver` |
| `agent.tool.impl` | `SearchJobsTool`, `MatchJobsForResumeTool`, `ToolArgs` |
| `agent.llm` | `LlmClient`, `LlmException`, `dto/` (định dạng Gemini và chat/text) |
| `agent.dto` | Request/response, `AgentJobSummary`, `AgentResumeSummary` |
| `agent.config` | `LlmProperties` (`app.llm.*`), `AgentProperties` (`app.agent.*`, gồm cả 2 system prompt) |

Một số quyết định:

- **Hai bước**: `llm/generate` với model mặc định chọn/gọi tool (văn bản model trả ở bước này bị bỏ); câu trả lời viết bằng `llm/generate` với model nhẹ `AGENT_ANSWER_MODEL` (để trống thì dùng `chat/text`). Lịch sử giữa các lượt là văn bản thuần, nên không phải lưu `thoughtSignature` của Gemini qua các request.
- **Trong một request**, lượt `model` có `functionCall` được gửi lại nguyên vẹn kèm `thoughtSignature` (Gemini 3 trả 400 nếu thiếu).
- **Tool chạy trong thread của request**, gọi service có sẵn nên quyền của người đang đăng nhập vẫn giữ nguyên.
- **Công khai nhưng CV cần đăng nhập**: `/agent/chat` nằm trong `permitAll` của `SecurityConfig`; `JwtAuthenticationFilter` vẫn chạy nên có token thì người gọi được nhận diện. Có `resumeId` thì `UserService.getCurrentUserLogin()` bắt buộc đăng nhập (401) rồi mới kiểm tra quyền sở hữu CV.
- **Model không chọn được CV**: `match_jobs_for_resume` không có tham số; CV lấy từ `resumeId` của FE và chỉ khai báo tool khi có CV. Tool không khai báo cho lượt này coi như không tồn tại.
- **Tool lỗi không làm hỏng request**: lỗi được trả cho model dạng `{"error": "..."}` để nó thử cách khác.
- **Không `@Transactional`** ở service: một lượt chat có nhiều lần gọi LLM, không giữ kết nối DB suốt thời gian đó.
- **Lưu tin nhắn bằng sự kiện**: listener dùng `@Async @EventListener` + `REQUIRES_NEW`, không dùng `@TransactionalEventListener` vì service không có giao dịch nên sự kiện sau commit sẽ không chạy. Đoạn chat được tạo đồng bộ (một lệnh insert) để trả `conversationId` ngay, và chỉ tạo khi LLM trả lời thành công. Lưu lỗi chỉ ghi log, câu trả lời đã trả về vẫn đúng.
- **Tối đa 10 việc một lượt**: `AgentContext.MAX_JOBS` chặn cộng dồn qua nhiều lần gọi tool; hai tool cũng lấy tối đa 10.
- CV gửi cho LLM chỉ gồm tiêu đề, headline, vị trí, kỹ năng, địa điểm, số năm kinh nghiệm — **không có email, số điện thoại**.

---

## 6. Tool

### 6.1. `search_jobs`

Định nghĩa function call nằm ở `SearchJobsTool.DECLARATION` (`src/main/java/org/backend/agent/tool/impl/SearchJobsTool.java`). Tham số model có thể điền (đều tùy chọn), ánh xạ sang `PublicPostFilterRequest` của `POST /posts/search`:

| Tham số | Lọc | Ghi chú |
|---|---|---|
| `skills[]` | `skillCodes` | tin có ít nhất một kỹ năng |
| `positions[]` | `jobPositionCodes` | |
| `keyword` | `keyword` | tiêu đề/tên công ty |
| `provinces[]` | `provinceCodes` | |
| `experience_level` | `experienceLevelCode` | |
| `work_types[]` | `workTypes` | `ONSITE\|HYBRID\|REMOTE` |
| `job_types[]` | `jobTypes` | `FULL_TIME\|PART_TIME\|INTERNSHIP` |
| `benefits[]` | `benefitCodes` | |
| `min_salary`, `max_salary` | `salaryMin`, `salaryMax` | VND/tháng; tự gắn `currency=VND`, `includeNegotiable=true` (tin thỏa thuận **được giữ**) |
| `experience_years` | `experienceYears` | khoảng kinh nghiệm của tin phải chứa số năm này |
| `posted_within_days` | `postedWithinDays` | |
| `featured_only` | `featuredOnly` | |
| `sort` | `sort` | `NEWEST\|EXPIRING_SOON`; bỏ trống = mặc định |

Không đưa `companyId`, `wardCode`, `salaryMode` cho model: cần id/mã nội bộ, tên công ty đã đi qua `keyword`.

Xử lý:

1. `AgentLookupResolver` đổi chữ sang mã, cùng luật so khớp với trang chủ (`JobMatchScorer`), ưu tiên trùng khít:
   - kỹ năng → lookup `POST_SKILL` (`matchesSkill`, "java" không khớp "javascript");
   - vị trí → `POST_JOB_POSITION` (`matchesPosition`);
   - phúc lợi → `POST_BENEFIT`, cấp bậc → `POST_EXPERIENCE_LEVEL` (trùng khít, rồi so theo từ như kỹ năng);
   - tỉnh → `provinces` (`matchesProvince`, hiểu "HCM", "Sài Gòn", "HN"…).
   Chữ không nhận ra được trả lại trong `unrecognized`; nếu không có kỹ năng/vị trí nào nhận ra thì chữ kỹ năng/vị trí đầu tiên không nhận ra dùng làm `keyword`.
2. Gọi `EmployerPostService.searchPublicPosts` **một lần** (30 tin) — đúng bộ lọc của `POST /posts/search`, nên chỉ ra tin đang mở của công ty đã xác minh, chưa bị Admin ẩn. Mọi tiêu chí lọc ở DB.
3. Chấm điểm khớp 0–100 (`SearchJobsTool.Criteria`) theo các tiêu chí người dùng nêu mà DB chỉ giữ/loại chứ không phân hạng; chỉ tiêu chí có mặt mới tính trọng số:
   - kỹ năng 50: số kỹ năng yêu cầu tin có / số kỹ năng yêu cầu;
   - lương 25: chắc chắn trong khoảng mong muốn 1, khoảng lương chỉ chạm một phần 0.7, thỏa thuận/không ghi 0.4;
   - từ khóa 15: trùng tiêu đề 1, chỉ trùng tên công ty 0.7;
   - kinh nghiệm 10: khoảng của tin chứa số năm 1, tin không ghi 0.4.
   Vị trí, tỉnh, hình thức, phúc lợi… đã lọc cứng nên không tính. Không có tiêu chí nào để chấm thì giữ thứ tự API. Điểm **chỉ dùng để xếp thứ tự**: không ghi vào `matchScore` của thẻ (vẫn `null` khi tìm theo tiêu chí) và không gửi cho model.
4. Xếp điểm cao trước (bằng điểm thì giữ thứ tự API). Người dùng chọn `sort` thì giữ nguyên thứ tự API. Lấy 10. Prompt trả lời yêu cầu model giới thiệu đúng thứ tự này và không nhắc điểm/phần trăm/xếp hạng; `AgentJobSummary` gửi cho model cũng không có `matchScore` (kể cả điểm theo CV).

Kết quả trả cho model: `total`, `appliedFilters`, `unrecognized`, `jobs` (`AgentJobSummary`, không có mô tả dài).

### 6.2. `match_jobs_for_resume`

Chỉ có khi request có `resumeId`. Gọi `HomeService.getFeaturedJobs(10, resumeId, aiOptions)` — luật lọc trước (kỹ năng 50, vị trí 25, địa điểm 15, kinh nghiệm 10), AI cung cấp trực tiếp `matchScore = aiScore`. Tin AI chấm phải đạt ít nhất 30 điểm; tin bị AI bỏ sót không được dùng điểm luật thay thế. AI không khả dụng hoặc lỗi thì trả gợi ý theo luật nhưng `matchScore = null` (ẩn badge %). Nếu không có việc qua lọc hoặc AI không chấm tin nào đủ điểm (`personalized = false`), tool trả danh sách rỗng kèm gợi ý dùng `search_jobs`, **không** đưa danh sách chung ra như việc phù hợp.

Giống trang chủ: tin đang đẩy nổi bật được ưu tiên trong nhóm qua lọc và đứng trước trong kết quả đạt ngưỡng AI; trong mỗi nhóm xếp điểm AI giảm dần. Việc đẩy nổi bật không đổi điểm phần trăm phù hợp.

### 6.3. `request_resume_template` và `create_resume` (tạo CV qua chat)

Tài liệu cho FE: `docs/agent-cv-fe-integration.md`. Tạo CV là thao tác ghi nên chia hai lượt, người dùng chọn template chính là bước xác nhận:

1. `request_resume_template` (không tham số, có khi chưa chọn template): chỉ kiểm tra đăng nhập và số CV, rồi đặt `action = SELECT_RESUME_TEMPLATE`. Không tạo gì.
2. Request có `templateRevisionId`: `AgentServiceImpl` kiểm tra trước bằng `ResumeService.ensureCanCreate` (lỗi trả thẳng 400/401, không tốn lượt LLM), chỉ khai báo `create_resume` (các tool khác `isAvailable = false`) và gọi model với mode `ANY` để bắt buộc gọi hàm.
3. `create_resume`: model điền nội dung từ lịch sử chat, tham số đi qua `ResumeDraftMapper` như CV đọc từ file (giá trị sai luật bị cắt hoặc bỏ), rồi `ResumeService.createFromDescription` lưu với `resumeSource = BUILDER`. Chỉ có tên/liên hệ thì không tạo. Model không chọn được template: id lấy từ request.

Tool ghi kết quả vào `context.resumeStatus(...)`; có giá trị này thì vòng gọi tool dừng, và bước trả lời nhận thêm mục `CV creation status` để không tự nhận đã tạo CV khi chưa tạo. `action` không lưu vào DB.

### 6.4. Thêm tool mới

1. Tạo class trong `agent.tool.impl`, implement `AgentTool`, đánh dấu `@Component`:
   - `declaration()`: tên (snake_case, duy nhất), mô tả để model biết khi nào dùng, `parameters` theo JSON Schema (`type`, `properties`, `enum`, `description`); không có tham số thì để `null`.
   - `execute(args, context)`: đọc tham số qua `ToolArgs` (sai kiểu coi như không có), gọi service có sẵn, trả `Map`/record (BE tự chuyển sang JSON; list được bọc vào `"result"`). Việc tìm được đưa vào `context.addJobs(...)` nếu muốn FE hiển thị.
   - `isAvailable(context)` nếu tool chỉ dùng được trong một số trường hợp.
2. Cập nhật `app.agent.tool-system-instruction` (trong `AgentProperties`) để model biết khi nào gọi tool mới.
3. Tool ghi dữ liệu (như `create_resume`) phải có bước xác nhận của người dùng trước khi chạy, xem mục 6.3. Các tool khác chỉ đọc.

---

## 7. Wrapper LLM

| API | Dùng ở | Header | Body / Response |
| --- | --- | --- | --- |
| `POST /api/core-ai/llm/generate` | Bước chọn tool | `x-goog-api-key` | Đúng định dạng `generateContent` của Gemini (`systemInstruction`, `contents`, `tools`, `toolConfig`, `generationConfig`). Mode `AUTO`, `thinkingLevel` theo cấu hình |
| `POST /api/core-ai/chat/text` | Bước viết câu trả lời | `Authorization: Bearer` (hiện để trống được) | `user_prompt`, `system_prompt`, `max_token`, `chat_history[{role, content}]` → `{response_code, message, data}`; thành công khi `response_code = 0`, câu trả lời ở `data` |

Đo ngày 05/12/2026: chọn tool (3.8-flash, low) ~2,5 giây; chấm 20 tin 3.8-flash ~12 giây, flash-lite ~3,7 giây, flash-lite 10 tin/600 ký tự ~2 giây; viết trả lời qua `chat/text` ~10,5 giây, qua `llm/generate` flash-lite ~1,2 giây. Wrapper trả lỗi Gemini dưới dạng HTTP 200 + `{"error":...}` (vd 3.8-flash không nhận `thinkingLevel: minimal`); `LlmClient` ghi rõ lỗi này. Trước đó (gemini-3.8-flash): `chat/text` ~5 giây; `llm/generate` không giới hạn suy nghĩ ~40 giây cho một lần chọn hàm (4.600 token suy nghĩ), nên `thinking-level` mặc định là `low`.

---

## 8. Cấu hình

Đặt trong `.env` (đã có trong `.env.example`, `LLM_API_KEY` để trống):

| Biến | Mặc định | Ý nghĩa |
| --- | --- | --- |
| `LLM_BASE_URL` | trống | Địa chỉ wrapper, vd `http://100.113.115.89:8204`. Trống = agent trả 503 |
| `LLM_GENERATE_PATH` | `/api/core-ai/llm/generate` | |
| `LLM_CHAT_PATH` | `/api/core-ai/chat/text` | |
| `LLM_API_KEY` | trống | Key cho `llm/generate`. **Không commit** |
| `LLM_CHAT_TOKEN` | trống | Bearer cho `chat/text`, nếu wrapper bắt buộc |
| `LLM_TIMEOUT` | `90s` | Timeout mỗi lần gọi wrapper |
| `AGENT_MAX_STEPS` | `4` | Số lần gọi `llm/generate` tối đa trong một lượt chat |
| `AGENT_THINKING_LEVEL` | `low` | `minimal` / `low` / `medium` / `high`; trống = mặc định của model |
| `AGENT_MATCH_MODEL` | `gemini-3.5-flash-lite` | Model AI chấm điểm CV–việc làm khi chatbot gọi `match_jobs_for_resume` (gửi qua trường `model` của `llm/generate`). Chỉ luồng này dùng; trang chủ `featured-jobs?ai=true` và các luồng chấm khác vẫn dùng model mặc định của wrapper. Trống = model mặc định |
| `AGENT_MATCH_POOL_SIZE` | `10` | Số tin gửi cho model chấm ở luồng chatbot (trang chủ dùng `HOME_AI_POOL_SIZE`) |
| `AGENT_MATCH_DESCRIPTION_MAX_CHARS` | `600` | Mô tả tin gửi cho model chấm ở luồng chatbot được cắt còn chừng này ký tự |
| `AGENT_MAX_HISTORY_MESSAGES` | `10` | Số tin lịch sử gần nhất gửi cho LLM |
| `AGENT_ANSWER_MAX_TOKENS` | `1500` | Giới hạn token câu trả lời (`maxOutputTokens` của `llm/generate`, hoặc `max_token` của `chat/text`) |
| `AGENT_ANSWER_MODEL` | `gemini-3.5-flash-lite` | Model viết câu trả lời qua `llm/generate`. Trống = dùng `chat/text` như trước. Bước chọn tool không dùng biến này (giữ model mặc định) |

Hai system prompt (`tool-system-instruction`, `answer-system-prompt`) có giá trị mặc định trong `AgentProperties`, có thể ghi đè bằng `app.agent.*`.

Mọi chữ gửi cho model (2 system prompt, mô tả function, nhãn các phần trong prompt, `note` của tool) viết bằng **tiếng Anh**; prompt trả lời yêu cầu model trả lời bằng ngôn ngữ người dùng đang dùng. Tham số function giữ nguyên chữ người dùng (vd "Hà Nội") để `AgentLookupResolver` so khớp với tên tiếng Việt.

---

## 9. Kiểm thử và giới hạn

Test: `AgentServiceTest`, `SearchJobsToolTest`, `MatchJobsForResumeToolTest`, `LlmDtoContractTest` (dùng response thật của wrapper). Chạy `mvn test` bằng JDK 21/22 — JDK 26 làm Lombok lỗi biên dịch.

Giới hạn hiện tại:

- Chỉ đọc, chưa có tool ứng tuyển hay xem chi tiết đơn.
- Lọc lương/kinh nghiệm làm sau khi lấy tối đa 30 tin mỗi truy vấn, nên với dữ liệu lớn có thể sót tin; khi cần, thêm bộ lọc lương vào `PublicPostFilterRequest`.
- **Chưa có giới hạn tần suất gọi (rate limit)** cho `/agent/chat`. Vì API công khai và mỗi lượt gọi Gemini 2 lần, nên thêm rate limit theo IP trước khi mở ra internet.
- Bruno: `Smart Job API Copy - 1/AI/agent` (folder `auth: none`, riêng `Chat - Match By Resume` gửi Bearer `{{accessToken}}`).
