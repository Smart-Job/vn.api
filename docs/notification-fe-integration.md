# Thông báo realtime (in-app) — tích hợp FE

Cập nhật 2026-11-05. Áp dụng cho cả web ứng viên và web nhà tuyển dụng (cùng API, phân biệt theo token).

## 1. Cách hệ thống chạy

```
Nghiệp vụ (nộp hồ sơ, đổi trạng thái, mời PV, gói VIP...)
   └─ commit ─► ApplicationEvent / InterviewEvent / job thanh toán
                  ├─ *EmailListener      → email (như cũ)
                  └─ *NotificationListener → bảng notifications ─ commit ─► SSE tới tab đang mở
```

- Mỗi thông báo **luôn được lưu** vào hộp thư (`notifications`), kể cả khi người nhận offline. Online thì nhận thêm event SSE ngay lập tức.
- Event SSE chỉ được gửi **sau khi commit**, nên `id` nhận được luôn tra được bằng API danh sách.
- Thông báo mới lưu cả bản tiếng Việt và tiếng Anh. API danh sách trả `title` / `content` theo `Accept-Language: vi|en`; khi không có header thì dùng cài đặt `language` của user. Các thông báo cũ chỉ có bản dịch đã lưu lúc tạo nên giữ nguyên nội dung cũ.
- Tham khảo từ Flexin: `PushLog` + `InAppNotificationPublisher` (publish after commit) + `InAppNotifyListener` (mỗi pod chỉ gửi cho client nối vào chính nó). SmartHire dùng **SSE** thay vì Socket.IO vì chỉ cần server → trình duyệt, không thêm port / thư viện; khi chạy nhiều instance bật `APP_NOTIFICATION_REDIS_FANOUT=true` để đi qua Redis pub/sub giống Flexin.

## 2. Kết nối realtime

`GET /api/v1/notifications/stream` — `Content-Type: text/event-stream`

Xác thực (chọn một):

| Cách | Khi nào |
|---|---|
| Header `Authorization: Bearer <accessToken>` | Dùng `@microsoft/fetch-event-source` (khuyên dùng: gửi được header, tự retry, đổi token được) |
| Query `?access_token=<accessToken>` | Dùng `EventSource` gốc của trình duyệt (không gửi được header). **Chỉ** endpoint này nhận query token |

Các event:

| event | data | Ý nghĩa |
|---|---|---|
| `connected` | `{ "unreadCount": 3 }` | Gửi ngay khi mở kết nối — dùng để set huy hiệu chuông |
| `notification` | `{ "notification": NotificationResponse, "unreadCount": 4 }` | Có thông báo mới: chèn lên đầu danh sách, hiện toast, cập nhật huy hiệu |
| `unread-count` | `{ "unreadCount": 0 }` | Số chưa đọc đổi do tab/thiết bị khác đọc / đọc hết / xóa |

- Server gửi comment `: ping` mỗi 25s (giữ kết nối qua nginx/Cloudflare) — bỏ qua.
- Server tự đóng kết nối sau 30 phút → FE nối lại (lấy access token mới nếu đã refresh). Access token hết hạn sau 15 phút nên khi nối lại bằng token cũ sẽ nhận **401**: refresh token rồi mở lại.
- Tối đa 5 kết nối / người; mở tab thứ 6 thì tab cũ nhất bị đóng.

Ví dụ (fetch-event-source):

```ts
import { fetchEventSource } from '@microsoft/fetch-event-source';

const ctrl = new AbortController();
fetchEventSource(`${API}/api/v1/notifications/stream`, {
  signal: ctrl.signal,
  headers: { Authorization: `Bearer ${getAccessToken()}`, 'Accept-Language': selectedLanguage },
  openWhenHidden: true,
  async onopen(res) {
    if (res.status === 401) { await refreshToken(); throw new Error('retry'); }
  },
  onmessage(msg) {
    const data = msg.data ? JSON.parse(msg.data) : null;
    if (msg.event === 'connected' || msg.event === 'unread-count') setUnread(data.unreadCount);
    if (msg.event === 'notification') {
      setUnread(data.unreadCount);
      prependNotification(data.notification);
      toast(data.notification.title, data.notification.content);
    }
  },
  onerror() { return 3000; }, // retry sau 3s
});
// logout: ctrl.abort()
```

Ví dụ (EventSource gốc):

```ts
const es = new EventSource(`${API}/api/v1/notifications/stream?access_token=${token}`);
es.addEventListener('notification', (e) => { const d = JSON.parse(e.data); /* ... */ });
es.addEventListener('unread-count', (e) => setUnread(JSON.parse(e.data).unreadCount));
es.onerror = () => { /* EventSource tự nối lại; nếu 401 thì es.close(), refresh token, tạo EventSource mới */ };
```

EventSource gốc không đặt được header `Accept-Language`; luồng dùng ngôn ngữ trình duyệt. Nếu cần chọn ngôn ngữ độc lập với trình duyệt, dùng `fetch-event-source` như trên. Sau khi đổi ngôn ngữ, mở lại luồng SSE để event mới dùng ngôn ngữ vừa chọn.

## 3. Hộp thư

| Method | Path | Mô tả |
|---|---|---|
| POST | `/api/v1/notifications/search` | Body `{ page, size, unreadOnly?, targetType? }` → `PageResponse<NotificationResponse>`, mới nhất trước |
| GET | `/api/v1/notifications/unread-count` | `{ unreadCount }` |
| PUT | `/api/v1/notifications/{id}/read` | Đánh dấu đã đọc (404 nếu không phải của mình) |
| PUT | `/api/v1/notifications/read-all` | Đọc hết |
| DELETE | `/api/v1/notifications/{id}` | Xóa một thông báo |

`message` của các response trên cũng dùng cùng ngôn ngữ request. FE nên gửi `Accept-Language: vi|en` theo ngôn ngữ đang chọn.

`NotificationResponse`:

```json
{
  "id": 1,
  "type": "APPLICATION_STATUS_CHANGED",
  "targetType": "APPLICATION",
  "targetId": 1,
  "title": "Hồ sơ được cập nhật trạng thái",
  "content": "Hồ sơ ứng tuyển vị trí Customer Success Executive tại ... đã chuyển sang trạng thái \"NTD đã xem hồ sơ\".",
  "link": "https://web.phhjob.click/applications/1",
  "read": false,
  "readAt": null,
  "createdAt": "2026-10-29T14:25:01.700Z"
}
```

Bấm vào thông báo: gọi `PUT /{id}/read` rồi điều hướng theo `link` (cùng link với email), hoặc tự route theo `targetType` + `targetId`.

## 4. Danh sách loại thông báo

| type | Người nhận | targetType |
|---|---|---|
| `APPLICATION_SUBMITTED` | Ứng viên | APPLICATION |
| `APPLICATION_NEW_CANDIDATE` | NTD | APPLICATION |
| `APPLICATION_STATUS_CHANGED` (REVIEWING / INTERVIEW / OFFER / HIRED / REJECTED) | Ứng viên | APPLICATION |
| `APPLICATION_WITHDRAWN` | NTD | APPLICATION |
| `INTERVIEW_INVITED`, `INTERVIEW_RESCHEDULED`, `INTERVIEW_UPDATED`, `INTERVIEW_RESCHEDULE_ACCEPTED`, `INTERVIEW_RESCHEDULE_REJECTED`, `INTERVIEW_CANCELLED` | Ứng viên | INTERVIEW |
| `INTERVIEW_CONFIRMED`, `INTERVIEW_DECLINED`, `INTERVIEW_RESCHEDULE_REQUESTED` | NTD | INTERVIEW |
| `INTERVIEW_REMINDER` | Cả hai | INTERVIEW |
| `SUBSCRIPTION_ACTIVATED`, `SUBSCRIPTION_EXPIRING`, `SUBSCRIPTION_EXPIRED` | Chủ công ty | SUBSCRIPTION |
| `CALL_MINUTES_SHORTFALL` | NTD | SUBSCRIPTION (`targetId` null) |
| `POST_EXPIRING`, `FEATURED_ENDED` | NTD | POST |

Thêm loại mới (BE): thêm giá trị vào `NotificationType`, thêm 2 key `NOTIFICATION_<TYPE>_TITLE/_CONTENT` vào cả `messages-vi/en.properties`, gọi `notificationService.notify(...)` từ listener tương ứng.

## 5. Cấu hình

| Biến môi trường | Mặc định | |
|---|---|---|
| `APP_NOTIFICATION_STREAM_TIMEOUT` | `30m` | Server đóng stream sau thời gian này |
| `APP_NOTIFICATION_HEARTBEAT_INTERVAL` | `25s` | Chu kỳ ping |
| `APP_NOTIFICATION_MAX_STREAMS_PER_USER` | `5` | Số tab tối đa / người |
| `APP_NOTIFICATION_REDIS_FANOUT` | `false` | `true` khi chạy ≥ 2 instance API (dùng Redis của `app.cache.redis`) |
| `APP_NOTIFICATION_REDIS_CHANNEL` | `smartjob:notifications` | Kênh pub/sub |

Nginx phía trước API: endpoint stream đã trả `X-Accel-Buffering: no`; cần `proxy_read_timeout` > 25s (mặc định 60s là đủ) và `proxy_http_version 1.1`.
