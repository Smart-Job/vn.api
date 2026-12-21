# Thanh toán — Luồng sản phẩm chi tiết (v1.1, 2026-10-28)

> ⚠️ **Hướng kinh doanh đã đổi (2026-10-28): gói VIP theo tháng cho công ty — xem [`vip-subscription-design.md`](vip-subscription-design.md).** Ví nạp tiền, gói đăng tin từng lần, mua nổi bật và mua phút lẻ trong file này **không còn áp dụng**; chỉ phần hạ tầng VNPay (tạo đơn, ký, IPN, QueryDR, MOCK, trang kết quả) còn giá trị.

> **v1.1** — phút gọi phỏng vấn **tặng kèm gói đăng tin** (hướng A đã chốt), mua thêm phút chỉ là phương án phụ; bỏ 60 phút tặng ban đầu, thay bằng 60 phút chuyển đổi cho công ty có sẵn.

> **Mục đích file:** mô tả *người dùng thấy gì, làm gì, hệ thống làm gì* cho mọi tính năng có trả tiền, để các tính năng dính vào nhau thành **một** trải nghiệm, không rời rạc.
> Kỹ thuật (bảng, khóa, IPN, đối soát) nằm ở [`payment-implementation-plan-v2.md`](payment-implementation-plan-v2.md) — file này là **nguồn cho nghiệp vụ và FE**; khi đặt tên/trạng thái, hai file phải khớp.
>
> Ký hiệu: **NTD** = nhà tuyển dụng (HR), **ƯV** = ứng viên. Giá trong file là giá seed, admin sửa được.

---

## 0. Thanh toán để làm gì?

SmartHire có **một ví tiền** cho mỗi công ty. NTD trả tiền cho **hai thứ**: **đăng tin** và **tin nổi bật**. **Phỏng vấn online không bán riêng** — mỗi gói đăng tin **tặng kèm phút gọi**, vì gọi video ngoài thị trường (Meet, Zoom) gần như miễn phí; NTD xem phỏng vấn online là quyền lợi đi kèm khi đăng tin, còn SmartHire vẫn kiểm soát được chi phí VideoSDK.

| Thứ NTD nhận | Vấn đề của NTD | Được gì | Không có thì sao | Lấy ở đâu |
|---|---|---|---|---|
| **Đăng tin** | Cần ƯV nhìn thấy tin và nộp CV | Tin hiển thị công khai, nhận hồ sơ, được AI chấm điểm/xếp hạng, đủ số ngày theo gói | Tin chỉ ở dạng nháp, ƯV không thấy, không nhận hồ sơ | Trả tiền theo gói; **2 lần** Dùng thử 0đ |
| **Tin nổi bật** | Tin chìm giữa nhiều tin khác, ít người ứng tuyển | Tin được ghim ở **3 vị trí** dễ thấy + nhãn “Nổi bật” trong N ngày (§3) | Tin vẫn hiển thị bình thường theo thứ tự mới nhất | Trả tiền theo gói |
| **Phút gọi phỏng vấn** | Muốn phỏng vấn từ xa mà không phải gửi link Zoom/Meet, cần bằng chứng ai đã tham dự | Phòng video ngay trên SmartHire, vào lại khi rớt mạng, nhật ký tham dự từng bên (§4) | Vẫn phỏng vấn **trực tiếp** (ONSITE) miễn phí; không tạo được buổi online mới khi hết phút | **Tặng kèm mỗi gói đăng tin** (Dùng thử 30 · 15 ngày 60 · 30 ngày 120 · 60 ngày 240 phút). Hết thì **mua thêm** (phương án phụ) |

Chuỗi liền mạch: **đăng tin → nhận phút → nhận hồ sơ → phỏng vấn online bằng phút vừa nhận**. NTD đăng nhiều tin thì tự có nhiều phút; chỉ ai phỏng vấn rất nhiều so với số tin mới cần mua thêm.

Ba nguyên tắc để mọi tính năng trả tiền **giống nhau**:

1. **Một ví, một kiểu mua.** Mọi dịch vụ đều: *chọn gói → thấy giá gốc/giá ưu đãi → xác nhận → trừ ví*. Thiếu tiền → nút **“Nạp thêm”** → VNPay → quay về **đúng chỗ đang làm dở** (§1.3).
2. **Giá chốt lúc bấm xác nhận.** Ưu đãi hết hạn giữa chừng → báo giá mới, hỏi lại; không tự trừ giá khác.
3. **Mọi đồng tiền, mọi phút đều có dấu vết.** Lịch sử ví và lịch sử phút ghi lý do từng biến động (“Đăng tin *Java Dev* 30 ngày”, “Nổi bật 7 ngày”, “Buổi PV #31: 42 phút”).

---

## 1. Ví và nạp tiền

### 1.1 Màn hình “Ví & dịch vụ” (một trang trung tâm)

```
┌──────────────────────────────────────────────────────────────┐
│ Số dư ví: 120.000đ                         [ Nạp thêm ]      │
│ Phút gọi: 75 khả dụng · 45 đang giữ  [ Mua thêm phút ]       │
│ Lượt Dùng thử còn: 0 / 2                                     │
├──────────────────────────────────────────────────────────────┤
│ Cần chú ý                                                    │
│  • Tin “Java Dev” hết hạn sau 3 ngày          [ Gia hạn ]    │
│  • Tin “Tester” nổi bật hết sau 1 ngày        [ Gia hạn NB ] │
│  • Buổi PV online 20/11 09:00 đã giữ 45 phút                 │
├──────────────────────────────────────────────────────────────┤
│ Tab: Lịch sử ví | Lịch sử phút | Đơn nạp tiền                │
└──────────────────────────────────────────────────────────────┘
```

Mục “Cần chú ý” gom mọi thứ sắp hết hạn của **cả ba dịch vụ** — đây là chỗ nối các tính năng lại với nhau.

### 1.2 Nạp tiền

| Bước | NTD | Hệ thống |
|---|---|---|
| 1 | Bấm “Nạp thêm”, chọn gói nạp: 100.000đ · 200.000đ · **500.000đ tặng 50.000đ** | Hiện số tiền trả và tiền được cộng |
| 2 | Bấm “Thanh toán VNPay” | Tạo đơn `PENDING` 15 phút, trả link VNPay |
| 3 | Thanh toán bằng thẻ test NCB | VNPay gọi IPN → đơn `SUCCESS`, ví +500.000đ (nạp) +50.000đ (tặng), email “Nạp tiền thành công” |
| 4 | Được VNPay đưa về trang kết quả | Trang hỏi trạng thái đơn mỗi 2 giây: *Thành công* / *Đang xác nhận* / *Thất bại* |
| 5 | Thấy nút **“Tiếp tục …”** nếu đang làm dở (§1.3) | — |

Huỷ đơn, đơn hết hạn, VNPay trả kết quả muộn: xử lý như plan v2 §2.1 và §6.

### 1.3 Quay lại việc đang làm dở (chỗ nối chính giữa các tính năng)

Khi NTD bấm “Nạp thêm” **từ giữa một hành động**, FE gửi kèm `returnContext` lúc tạo đơn:

| Đang làm | `returnContext` | Sau khi nạp thành công, trang kết quả hiện |
|---|---|---|
| Đăng / gia hạn tin | `{action: PUBLISH_POST, postId, packageCode}` | “Tiếp tục đăng tin *Java Dev* — gói 30 ngày 50.000đ” → mở lại hộp xác nhận đăng tin |
| Mua nổi bật | `{action: FEATURE_POST, postId, packageCode}` | “Tiếp tục đẩy nổi bật *Java Dev* — 7 ngày” |
| Mua phút | `{action: BUY_CALL_MINUTES, packageCode}` | “Tiếp tục mua 300 phút” |
| Tạo buổi PV online thiếu phút | `{action: SCHEDULE_INTERVIEW, applicationId}` | “Quay lại đặt lịch phỏng vấn” (form giữ nguyên dữ liệu ở FE) |

Server chỉ **lưu và trả lại** `returnContext` (đã kiểm `action` thuộc danh sách trên, id thuộc công ty mình); **không tự thực hiện** hành động — NTD vẫn phải bấm xác nhận lần nữa với giá hiện tại.

---

## 2. Đăng tin

### 2.1 Luồng

```mermaid
flowchart TD
    A[NTD bấm Đăng tin] --> B{Tin còn hạn đã trả?<br/>paid_until > now}
    B -- Còn --> C[Mở lại ngay, không trừ tiền]
    B -- Không --> D[Hộp chọn gói: Dùng thử / 15 / 30 / 60 ngày]
    D --> E{Đủ tiền / còn lượt Dùng thử?}
    E -- Đủ --> F[Trừ ví hoặc dùng lượt<br/>Tin ACTIVE, hiển thị đúng N ngày]
    E -- Thiếu --> G[Nạp thêm → VNPay → quay lại hộp chọn gói]
    F --> H[ƯV thấy tin, nộp CV, AI chấm điểm]
    H --> I[3 ngày trước hết hạn: email + mục Cần chú ý]
    I --> J{Gia hạn?}
    J -- Có --> R[Chọn gói, trừ tiền<br/>Kỳ mới nối tiếp từ paid_until cũ]
    R --> H
    J -- Không --> K[Hết hạn: tin ngừng hiển thị,<br/>hồ sơ đã nhận vẫn xử lý bình thường]
```

### 2.2 Hộp chọn gói

| Gói | Thời hạn | Giá | Kèm phút gọi | Hiển thị |
|---|---|---|---|---|
| Dùng thử | 30 ngày | 0đ | **30 phút** | “Còn 1/2 lượt” — ẩn khi hết lượt |
| Tin 15 ngày | 15 ngày | ~~35.000đ~~ **30.000đ** | **60 phút** | |
| Tin 30 ngày ⭐ | 30 ngày | ~~60.000đ~~ **50.000đ** | **120 phút** | Chọn sẵn, “Tiết kiệm 17%” |
| Tin 60 ngày | 60 ngày | ~~120.000đ~~ **90.000đ** | **240 phút** | “Ưu đãi đến 31/12” |

Gói có giá > số dư → hiện mờ kèm “Thiếu 20.000đ · Nạp thêm”. Đăng hoặc gia hạn thành công → phút gọi được cộng ngay vào số dư phút của công ty (“+120 phút phỏng vấn online”). Gói nổi bật **không** kèm phút.

### 2.3 Quy tắc NTD cần biết

| Tình huống | Kết quả |
|---|---|
| Đóng tin rồi mở lại khi còn hạn | Không trừ tiền, hạn giữ nguyên |
| Sửa nội dung tin đang chạy | Không trừ tiền, không đổi hạn |
| Tin hết hạn rồi đăng lại | Chọn gói mới, tạo **kỳ đăng mới** bắt đầu từ lúc đăng lại (lịch sử kỳ đăng hiện trong chi tiết tin) |
| **Gia hạn sớm** khi tin còn hạn (nút “Gia hạn”) | Chọn gói, trừ tiền ngay; kỳ đăng mới **nối tiếp** từ `paid_until` cũ (VD còn hạn tới 01/12, gia hạn 30 ngày → tới 31/12). Hạn nhận hồ sơ tự kéo theo hạn mới. Không mất ngày nào |
| Hạn nhận hồ sơ (`expire_date`) | Không được vượt hạn đã trả; muốn dài hơn → chọn gói dài hơn |
| Admin ẩn/từ chối tin đang chạy | Thời gian vẫn trôi; nếu admin khôi phục và NTD bị thiệt, admin bù tiền thủ công (plan v2 §6.6) |
| Tin đang nổi bật mà hết hạn đăng | Nổi bật cũng ngừng hiển thị (§3.4) |

---

## 3. Tin nổi bật

### 3.1 Tin nổi bật khác tin thường ở đâu?

| | Tin thường | Tin nổi bật |
|---|---|---|
| Danh sách tìm kiếm | Xếp theo ngày đăng mới nhất | **Ghim lên khối “Việc làm nổi bật”** ở đầu trang 1 của kết quả tìm kiếm (tối đa 3 tin **khớp bộ lọc ƯV đang chọn**), và vẫn xuất hiện ở vị trí thường trong danh sách |
| Trang chủ | Trong danh sách theo CV, đứng sau tin đang đẩy nổi bật đạt ngưỡng | Tin đang đẩy nổi bật có **AI ≥ 30** đứng đầu danh sách theo CV; trong mỗi nhóm xếp điểm AI giảm dần, giữ nguyên % phù hợp. Không có tin khớp CV thì danh sách chung ưu tiên tin đang đẩy nổi bật, không hiện % phù hợp. Khối quảng bá riêng qua `/posts/featured/search?limit=8` vẫn dùng được |
| Thẻ tin | Thẻ chuẩn | Nhãn **“Nổi bật”**, viền/nền nhấn (FE), ở mọi nơi tin xuất hiện (tìm kiếm, trang chủ, trang công ty, chi tiết) |
| Thời gian | Theo gói đăng tin | Theo gói nổi bật (7/14 ngày), nằm **bên trong** thời gian đăng |
| Hiệu quả | — | NTD xem số lượt hiển thị ở khối nổi bật, lượt xem chi tiết và số hồ sơ **trong** và **ngoài** thời gian nổi bật (§3.6) |

Nổi bật **không** vượt qua bộ lọc: ƯV lọc “Kế toán” thì không thấy tin nổi bật “Java Dev”. Nổi bật chỉ đưa tin **phù hợp** lên trước.

### 3.2 Gói nổi bật

| Mã | Gói | Thời gian | Giá gốc | Giá ưu đãi |
|---|---|---|---|---|
| `FEATURED_7D` ⭐ | Nổi bật 7 ngày | 7 ngày | 70.000đ | **50.000đ** |
| `FEATURED_14D` | Nổi bật 14 ngày | 14 ngày | 130.000đ | **90.000đ** |

### 3.3 Luồng mua

```mermaid
sequenceDiagram
    autonumber
    participant N as NTD
    participant FE
    participant API
    N->>FE: Ở danh sách tin của tôi, bấm "Đẩy nổi bật" trên tin Java Dev
    FE->>API: GET /employer/posts/{id}/feature-quote
    API-->>FE: gói 7/14 ngày, giá đang áp dụng, số ngày đăng còn lại, featuredUntil hiện tại
    N->>FE: Chọn 7 ngày, xác nhận
    FE->>API: POST /employer/posts/{id}/feature {featuredPackageCode, expectedPrice}
    API->>API: Khóa company → post → wallet; kiểm điều kiện §3.4; trừ 50.000đ
    API-->>FE: featuredFrom, featuredUntil
    Note over FE: Thiếu tiền → Nạp thêm (returnContext FEATURE_POST)
```

### 3.4 Điều kiện và thời gian

| Quy tắc | Chi tiết |
|---|---|
| Chỉ tin đang **mở** | `ACTIVE`, `paid_until > now`, `expire_date > now`, công ty `VERIFIED`, không bị `HIDDEN`/`REJECTED` |
| Không vượt thời gian đăng | Ngày kết thúc nổi bật ≤ `paid_until`. Còn 5 ngày đăng mà mua 7 ngày → báo `FEATURED_EXCEEDS_PUBLICATION`: “Tin chỉ còn 5 ngày. Gia hạn tin trước hoặc chọn gói ngắn hơn” (nút **Gia hạn tin** mở hộp §2.2) |
| Bắt đầu ngay | `featured_from = now` |
| Mua thêm khi đang nổi bật | Cộng nối: `featured_until = featured_until cũ + 7 ngày` (vẫn phải ≤ `paid_until`) |
| Tin bị đóng / ẩn / hết hạn đăng giữa chừng | Tin không hiển thị nên nổi bật cũng không hiển thị; thời gian **vẫn trôi** (GĐ1 không tạm dừng). Hộp xác nhận ghi rõ điều này |
| Hết nổi bật | Tin trở về tin thường; email “Tin *Java Dev* hết nổi bật” kèm số liệu §3.6 và nút gia hạn |

### 3.5 Tin nổi bật được sắp xếp thế nào

- **Khối nổi bật trong tìm kiếm** (`POST /api/v1/posts/featured/search`, cùng body bộ lọc với `/api/v1/posts/search`): lấy tin đang nổi bật **khớp bộ lọc**, tối đa 3 tin, theo thứ tự sắp xếp của bộ lọc. FE chỉ gọi ở trang 1.
- **Danh sách thường** (`/api/v1/posts/search`) **giữ nguyên** thứ tự `activeDate DESC` và phân trang hiện tại; tin nổi bật trong danh sách có `featured: true` để FE gắn nhãn. Không đổi contract API tìm kiếm.
- **Trang chủ** gọi cùng endpoint nổi bật không bộ lọc, tối đa 8 tin.
- Mua nổi bật thì xóa cache tìm kiếm công khai như khi đăng tin.

### 3.6 NTD thấy hiệu quả thế nào

Ở chi tiết tin của NTD, mục **“Hiệu quả tin”**:

| Chỉ số | Cách đếm |
|---|---|
| Lượt hiển thị nổi bật | Mỗi lần tin được trả về trong khối nổi bật (đếm theo ngày) |
| Lượt xem chi tiết | Mỗi lần `GET /api/v1/posts/{id}` công khai thành công (đếm theo ngày; không đếm NTD xem tin của mình) |
| Hồ sơ nhận được | Từ bảng `applications` theo ngày nộp |
| So sánh | Trung bình/ngày **trong** thời gian nổi bật vs **ngoài** thời gian nổi bật |

Lưu ở bảng `post_daily_stats(post_id, stat_date, featured_impressions, detail_views)`, tăng bằng `INSERT … ON CONFLICT DO UPDATE` (không chặn request nếu lỗi). Đây là thứ giúp NTD **thấy được** tiền nổi bật mang lại gì.

---

## 4. Phỏng vấn online và phút gọi

### 4.1 Phỏng vấn online khác phỏng vấn thường ở đâu?

| | Trực tiếp (ONSITE) | Online trên SmartHire (ONLINE) |
|---|---|---|
| Chi phí | Miễn phí | Trừ **phút gọi** (đã được tặng kèm gói đăng tin) theo thời lượng gọi thực tế |
| Cần chuẩn bị | Địa điểm, người liên hệ | Không gì cả — ƯV và NTD vào bằng trình duyệt, không cài app, không gửi link ngoài |
| Vào phòng | — | Nút “Vào phòng” mở từ 10 phút trước giờ hẹn đến 30 phút sau giờ kết thúc |
| Rớt mạng | — | Bấm “Vào lại”, cùng phòng, thời lượng cộng dồn |
| Bằng chứng tham dự | NTD tự đánh dấu hoàn thành / vắng mặt | Nhật ký vào/rời phòng, **số giây NTD, ƯV, và cả hai cùng có mặt**, tổng thời lượng gọi — hiện ở chi tiết buổi và tóm tắt trên hồ sơ |
| Nhắc lịch, đổi giờ, ƯV đề xuất giờ khác | Có | Có (như nhau) |
| Đóng phòng | — | Tự đóng khi hết giờ; hoàn thành/huỷ là đóng ngay |

Nói gọn: **đăng tin là có phút phỏng vấn online**; phút dùng cho phòng video và bằng chứng tham dự. Mọi luồng phỏng vấn khác (vòng, đề xuất giờ, đánh giá) giữ nguyên và miễn phí.

> Thay đổi so với hiện tại: hôm nay buổi ONLINE không giới hạn. Sau khi bật tính năng, phút đến từ gói đăng tin; công ty có sẵn trước đó được tặng **60 phút chuyển đổi** một lần để không bị chặn đột ngột. Buổi đã đặt lịch trước khi bật vẫn chạy bình thường.

### 4.2 Phút đến từ đâu

| Nguồn | Bao nhiêu | Khi nào | Ghi chú |
|---|---|---|---|
| **Kèm gói đăng tin** (nguồn chính) | Dùng thử 30 · 15 ngày 60 · 30 ngày 120 · 60 ngày 240 | Ngay khi đăng hoặc gia hạn thành công | Mỗi kỳ đăng cộng đúng một lần; gia hạn là kỳ mới nên cộng tiếp |
| Chuyển đổi (một lần) | 60 | Lúc bật tính năng, cho công ty đã có từ trước | Ghi lý do “Tặng chuyển đổi” |
| **Mua thêm** (phương án phụ) | 60 phút 30.000đ · 300 phút 120.000đ | Khi phút khả dụng không đủ, hoặc NTD tự mua ở “Ví & dịch vụ” | Chỉ hiện nổi bật khi thiếu phút; không quảng cáo như dịch vụ chính |

Phút **không gắn với tin** cụ thể: phút từ tin “Kế toán” dùng được để phỏng vấn ứng viên tin “Java Dev”. Phút không hết hạn trong GĐ1 và không đổi ra tiền. Tin bị đóng/hết hạn **không** thu hồi phút đã tặng.

Chi phí thật (để tự kiểm): 120 phút × 2 người × ~$0.004 ≈ 24.000đ trên gói 30 ngày 50.000đ — vẫn có lãi kể cả khi NTD dùng hết phút.

### 4.3 Luồng một buổi online — từ đặt lịch đến trừ phút

```mermaid
sequenceDiagram
    autonumber
    participant N as NTD
    participant U as ƯV
    participant API
    participant V as VideoSDK
    N->>API: Tạo buổi ONLINE 45 phút (hồ sơ #15)
    API->>API: Phút khả dụng 75 ≥ 45 → giữ 45 (khả dụng còn 30)
    API-->>N: Buổi #31 SCHEDULED · "Đã giữ 45 phút"
    API-->>U: Email mời phỏng vấn (ƯV không thấy gì về phút)
    U->>API: Xác nhận
    Note over N,U: 10 phút trước giờ hẹn
    N->>API: Vào phòng → tạo phòng VideoSDK
    U->>API: Vào phòng (không kiểm phút)
    N-->>V: Gọi 42 phút (ƯV rớt mạng 1 lần, vào lại)
    N->>API: Đánh dấu Hoàn thành
    API->>V: Đóng phòng, lấy thời lượng các phiên
    API->>API: 42 phút 10 giây → làm tròn 43 phút<br/>Trừ 43, nhả 2 phút giữ dư
    API-->>N: Chi tiết buổi: "Đã dùng 43 phút · NTD 43' · ƯV 40' · cả hai 40'"
```

### 4.4 Các tình huống

| Tình huống | Phút |
|---|---|
| Không đủ phút khi tạo buổi online | Báo “Cần 45 phút, bạn còn 30 phút” + ba lựa chọn: **Mua thêm phút** (returnContext `SCHEDULE_INTERVIEW`), **Chuyển sang Trực tiếp**, hoặc gợi ý “Đăng/gia hạn tin để nhận thêm phút” |
| Sửa thời lượng 45 → 60 | Giữ thêm 15 (thiếu thì báo như trên) |
| Đổi online → trực tiếp, chưa gọi | Nhả toàn bộ 45 |
| Huỷ buổi / ƯV từ chối trước khi gọi | Nhả toàn bộ, không trừ gì |
| ƯV vắng, NTD ngồi chờ 12 phút rồi bấm “Vắng mặt” | Trừ 12 phút (phòng có mở là có tốn phí VideoSDK) |
| Gọi dưới 1 phút (thử mic/camera) | Không trừ |
| Gọi lố quá 45 phút (tối đa đến 30 phút sau giờ kết thúc) | Trừ thêm từ phút khả dụng; nếu hết thì trừ tới 0, ghi “thiếu N phút”, email nhắc mua thêm. Không cắt ngang cuộc gọi (GĐ1) |
| NTD quên bấm hoàn thành | Job đóng phòng khi hết giờ và tự quyết toán |
| Dời lịch sau khi đã gọi một phần | Phút giữ không đổi; thời lượng phòng cũ + phòng mới cộng dồn khi quyết toán |

Trong phòng, NTD thấy **“Còn khoảng 12 phút đã giữ”** (chỉ thông tin). ƯV không thấy gì về phút.

---

## 5. Ví dụ xuyên suốt: Công ty ABC trong 6 tuần

| Ngày | Việc | Ví | Phút | Ghi chú |
|---|---|---|---|---|
Cột “Phút” ghi *số dư phút* và *phút đang giữ*; khả dụng = số dư − đang giữ.

| Ngày | Việc | Ví | Phút | Ghi chú |
|---|---|---|---|---|
| 01/11 | Công ty được xác minh, ví tạo tự động | 0đ | 0 | Lượt Dùng thử 2/2 |
| 01/11 | Đăng “Java Dev” — Dùng thử 30 ngày | 0đ | **30** | +30 phút kèm Dùng thử; Dùng thử 1/2 |
| 03/11 | Đăng “Tester” — Dùng thử 30 ngày | 0đ | **60** | +30 phút; Dùng thử 0/2 |
| 05/11 | Đăng “Kế toán” → chọn Tin 30 ngày 50.000đ → thiếu → **Nạp 500k tặng 50k** → quay lại → đăng | 550.000 → **500.000đ** | **180** | +120 phút kèm gói 30 ngày |
| 06/11 | “Java Dev” ít hồ sơ → **Nổi bật 7 ngày** 50.000đ | **450.000đ** | 180 | Nổi bật 06/11 → 13/11, trong hạn đăng 01/12; gói nổi bật không kèm phút |
| 10/11 | Tạo 2 buổi online 45 phút (Java Dev, Kế toán) | 450.000đ | 180, giữ **90** | Khả dụng 90 — không phải mua gì |
| 12/11 | Buổi 1 gọi 42 phút 10 giây | 450.000đ | **137**, giữ 45 | Trừ 43, nhả 2 phút dư |
| 13/11 | Hết nổi bật “Java Dev” | — | — | Email kèm số liệu (ví dụ): xem/ngày 18 → 55, hồ sơ/ngày 0,5 → 2,1 trong thời gian nổi bật |
| 14/11 | Buổi 2: ƯV từ chối trước giờ | 450.000đ | 137, giữ **0** | Nhả 45 |
| 18/11 | Vòng 2: tạo 3 buổi 60 phút. Buổi 1, 2 giữ 120 → buổi 3 **bị chặn** (cần 60, còn 17) → **Mua thêm 60 phút** 30.000đ → quay lại tạo được | **420.000đ** | **197**, giữ **180** | Phương án phụ; returnContext `SCHEDULE_INTERVIEW` |
| 28/11 | Email “Java Dev hết hạn sau 3 ngày” → **gia hạn sớm** Tin 30 ngày | **370.000đ** | **317**, giữ 180 | Kỳ mới nối tiếp 01/12 → 31/12; +120 phút |
| 10/12 | Ưu đãi gói 60 ngày hết, giá về 120.000đ | — | — | Hộp chọn gói tự hiện giá gốc |

Doanh thu SmartHire (sandbox): **500.000đ** (tiền VNPay). Tiền tặng 50.000đ hiển thị riêng. Tiền NTD đã dùng: 50k (đăng) + 50k (nổi bật) + 30k (mua thêm phút) + 50k (gia hạn) = 180.000đ; còn lại trong ví 370.000đ. Phút: nhận kèm gói 30 + 30 + 120 + 120 = 300, mua thêm 60, đã dùng 43, đang giữ 180 cho 3 buổi vòng 2.

---

## 6. Thông báo — nối các dịch vụ lại với nhau

| Sự kiện | Kênh | Nội dung / nút |
|---|---|---|
| Nạp tiền thành công | Email + mục Cần chú ý | Số tiền, tiền tặng, số dư; nút “Tiếp tục …” nếu có returnContext |
| Tin sắp hết hạn (3 ngày trước) | Email + Cần chú ý | Số hồ sơ đã nhận; nút **Gia hạn** |
| Tin hết hạn | Email | Nút **Đăng lại** |
| Nổi bật sắp hết (1 ngày trước) / đã hết | Email + Cần chú ý | Số liệu hiệu quả §3.6; nút **Gia hạn nổi bật** |
| Đăng / gia hạn tin thành công | Thông báo trong trang | “+120 phút phỏng vấn online” |
| Phút khả dụng < 30 | Cần chú ý | Nút **Mua thêm phút**, gợi ý tin sắp hết hạn có thể gia hạn để nhận thêm phút |
| Quyết toán buổi có “thiếu phút” | Email | Số phút thiếu; nút **Mua thêm phút** |
| Ví không đủ cho gói mặc định sau khi tiêu | Cần chú ý | Nút **Nạp thêm** |

Email dùng `EmailTemplateCode` mới, gửi sau commit, lỗi gửi không ảnh hưởng giao dịch.

---

## 7. Phía ứng viên

ƯV **không bao giờ trả tiền** và không thấy ví/phút. ƯV chỉ thấy:

- Khối “Việc làm nổi bật” và nhãn “Nổi bật” trên thẻ tin.
- Buổi phỏng vấn online: nút “Vào phòng”, không bị chặn vì NTD hết phút (phút đã giữ lúc đặt lịch).
- Tin hết hạn đăng thì biến khỏi tìm kiếm như hiện nay; hồ sơ đã nộp vẫn theo dõi được.

---

## 8. Phía admin

| Màn hình | Nội dung |
|---|---|
| Gói | Gói nạp, gói đăng tin (kèm **số phút gọi tặng**), gói nổi bật, gói phút mua thêm: giá gốc, giá ưu đãi, thời hạn ưu đãi, giới hạn lượt, bật/tắt, gói mặc định |
| Đơn nạp tiền | Lọc trạng thái, xem log VNPay, kiểm tra lại (QueryDR) |
| Ví công ty | Số dư, lịch sử ví, lịch sử phút, kỳ đăng, lượt nổi bật, điều chỉnh tiền/phút có lý do |
| Phỏng vấn online | Buổi đang giữ phút, buổi chờ quyết toán quá hạn, buổi “thiếu phút” |
| Thống kê (sandbox) | Doanh thu nạp; tiền tiêu theo dịch vụ (đăng tin / nổi bật / phút); số tin nổi bật đang chạy; phút tặng kèm gói / mua thêm / đã dùng / đang giữ (tỉ lệ dùng phút giúp chỉnh số phút tặng); lượt Dùng thử đã dùng |
| Đối soát | Số dư ví = sổ cái; phút = sổ cái phút; đơn SUCCESS ↔ bút toán nạp; kỳ đăng ↔ bút toán trừ tiền + bút toán tặng phút; nổi bật/mua phút ↔ bút toán trừ |

---

## 9. Bảng tổng hợp: mọi thứ NTD có thể mua

| Mua gì | Ở đâu | Trừ khi nào | Ghi vào | Hết hạn |
|---|---|---|---|---|
| Nạp tiền | Ví & dịch vụ | VNPay báo thành công | Đơn nạp + lịch sử ví | Không |
| Gói đăng tin (**kèm phút gọi**) | Bấm Đăng tin / Gia hạn | Lúc xác nhận đăng | Kỳ đăng + lịch sử ví + lịch sử phút (phút tặng) | Tin theo số ngày gói; phút không hết hạn (GĐ1) |
| Gói nổi bật | Bấm Đẩy nổi bật trên tin đang mở | Lúc xác nhận | Lượt nổi bật + lịch sử ví | Theo số ngày gói, ≤ hạn đăng |
| Mua thêm phút (phụ) | Khi thiếu phút lúc đặt lịch / Ví & dịch vụ | Lúc xác nhận | Lịch sử ví + lịch sử phút | Phút không hết hạn (GĐ1) |
| (Dùng phút) | Đặt lịch online | Giữ lúc đặt lịch, trừ lúc quyết toán | Lịch sử phút theo buổi | — |

---

## 10. Liên kết với plan kỹ thuật

| Phần trong file này | Plan v2 |
|---|---|
| §1 Ví, nạp tiền, `returnContext` | §2.1, §2.4, cổng C–E |
| §2 Đăng tin | §2.2, §2.3, §2.5, cổng B–C |
| §3 Tin nổi bật | §2.7, cổng H |
| §4 Phút gọi | §2.6, cổng G |
| §6 Thông báo, §8 Admin | cổng F (+ phần admin của G, H) |
