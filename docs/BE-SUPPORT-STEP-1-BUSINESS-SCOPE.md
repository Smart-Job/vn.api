# Bước 1 — Nghiệp vụ hỗ trợ người dùng V1

Ngày 28/10/2026. Đây là **bản đề xuất để người phụ trách dự án xem và chốt trước bước 2**. Chưa có code, API, bảng dữ liệu hoặc quyền mới nào được triển khai từ tài liệu này. Các tên trạng thái/quyền dưới đây là tên dự kiến.

## 1. Mục tiêu và giới hạn

Employer hoặc Jobseeker liên hệ bộ phận Admin để được hỗ trợ khi dùng nền tảng. Admin là người thật trả lời. Mỗi cuộc hỗ trợ gắn với **một tài khoản người yêu cầu**, không gắn quyền đọc cho tất cả nhân sự cùng công ty.

Ví dụ: doanh nghiệp hỏi về hồ sơ xác minh, tin bị ẩn hoặc cách sử dụng; ứng viên báo không gửi được đơn hoặc gặp vấn đề với mẫu CV. Nội dung chat chỉ là trao đổi hỗ trợ. Admin vẫn phải dùng API nghiệp vụ và quyền tương ứng khi muốn xử lý công ty/tin/tài khoản; module chat không cấp thêm quyền đó.

V1 gồm tin nhắn chữ, lịch sử, tiếp nhận/phân công, số tin chưa đọc, kết thúc và mở lại cuộc hỗ trợ, gửi khi người nhận không online. Realtime được bổ sung ở bước 4 của lộ trình, sau khi luồng lưu trữ và API cơ bản đã kiểm tra được.

Ngoài V1: chat Employer–Jobseeker, chat nhóm, khách chưa đăng nhập, bot AI, ảnh/file/ghi âm, gọi thoại/video, sửa/xóa/thu hồi tin, ghi chú nội bộ riêng, email/SMS/push bên ngoài ứng dụng, tự đóng theo thời gian và cam kết thời gian phản hồi.

## 2. Ai được sử dụng

### Employer và Jobseeker

- Phải đăng nhập bằng tài khoản còn hoạt động, chưa bị xóa và đã xác minh email, theo điều kiện JWT đang có.
- Employer **không cần công ty đã VERIFIED** để được hỏi hỗ trợ; công ty chưa nộp/bị từ chối xác minh vẫn có thể cần trợ giúp.
- Chỉ tạo, đọc, gửi và đánh dấu đã đọc cuộc hỗ trợ do chính tài khoản đó mở. Người dùng khác, kể cả cùng công ty, không được tham gia.
- Không được chọn một Admin bất kỳ để nhắn riêng; gửi vào hộp thư hỗ trợ để Admin tiếp nhận.
- Không truyền `senderId`, loại tài khoản hoặc quyền để tự xác nhận danh tính. BE lấy danh tính từ phiên đăng nhập.

**Giới hạn cần biết:** người chưa đăng nhập, chưa xác minh email hoặc bị khóa tài khoản không dùng được chat trong ứng dụng. V1 này không giải quyết kênh liên hệ khi mất quyền đăng nhập; nhóm cần công bố kênh liên hệ ngoài ứng dụng đang có nếu muốn hỗ trợ trường hợp đó. Không mở lỗ bỏ qua điều kiện JWT để xử lý riêng cho chat.

### Admin

Loại tài khoản phải thực sự là `ADMIN`; tên role hoặc chuỗi authority giống Admin không đủ. Quyền đề xuất:

- `support_read`: xem hộp thư, cuộc hỗ trợ và lịch sử tin. Admin có quyền này được đọc các cuộc hỗ trợ của hệ thống để có thể tiếp nhận/chuyển xử lý.
- `support_reply`: cùng với `support_read`, cho phép nhận cuộc chưa có người phụ trách, trả lời cuộc đang phụ trách và trả về hàng chờ.
- `support_manage`: cùng với `support_read`, cho phép phân công/chuyển người phụ trách, xử lý trường hợp Admin cũ không còn khả dụng và kết thúc cuộc hỗ trợ theo nhiệm vụ quản lý.

Không tự cấp các quyền này cho mọi Admin hoặc mọi role hiện có. Việc tạo/cấp quyền phải có kế hoạch triển khai riêng. Không phục hồi API quản lý role động đã gỡ.

Admin chỉ có `support_read` không gửi tin hoặc nhận xử lý. Người có `support_manage` muốn tự nhận và trả lời vẫn phải có `support_reply`. Với V1, chỉ Admin đang được phân công mới gửi câu trả lời; Admin quản lý có thể chuyển cho mình nếu đủ điều kiện rồi mới trả lời.

## 3. Bắt đầu một cuộc hỗ trợ

Người dùng bấm **Liên hệ hỗ trợ**, nhập chủ đề và tin đầu tiên. Chủ đề dài 1–120 ký tự sau khi bỏ khoảng trắng đầu/cuối; mỗi tin dài 1–2.000 ký tự, chỉ văn bản thuần, không nhận nội dung chỉ có khoảng trắng. Người dùng chọn một nhóm vấn đề:

- Tài khoản.
- Xác minh doanh nghiệp.
- Tin tuyển dụng.
- Ứng tuyển.
- CV/mẫu CV.
- Khác.

Nhóm vấn đề chỉ giúp lọc hộp thư; chọn Ứng tuyển/CV không làm Admin có quyền đọc đơn hoặc CV cá nhân. Không tự tải dữ liệu nhạy cảm theo ID hoặc đường dẫn ghi trong tin nhắn.

Mỗi tài khoản có tối đa **một cuộc chưa kết thúc**, tính cả chờ tiếp nhận và đang xử lý. Lịch sử các cuộc đã kết thúc được giữ lại. Khi tạo trùng do hai tab hoặc bấm lại, BE không tạo cuộc thứ hai; FE dẫn về cuộc đang mở và giữ nội dung đang soạn để người dùng quyết định gửi tiếp. Không âm thầm bỏ tin đầu hoặc tự gửi lặp nội dung.

Tạo cuộc hỗ trợ và lưu tin đầu phải cùng thành công hoặc cùng thất bại. Admin chưa online không cản trở việc gửi yêu cầu. Admin không chủ động tạo cuộc hỗ trợ mới thay người dùng trong V1.

## 4. Trạng thái và người phụ trách

Ba trạng thái được đề xuất:

- `OPEN` — Chờ tiếp nhận: chưa có Admin phụ trách. Người dùng được gửi thêm tin. Admin đủ quyền được nhận xử lý; chưa gửi câu trả lời trước khi nhận.
- `IN_PROGRESS` — Đang xử lý: có một Admin phụ trách. Người dùng và Admin đó được gửi tin khi tài khoản/quyền còn hợp lệ.
- `RESOLVED` — Đã giải quyết: chỉ đọc lịch sử. Muốn trao đổi tiếp phải mở lại hoặc tạo cuộc hỗ trợ mới theo quy tắc bên dưới.

Các chuyển trạng thái hợp lệ:

1. Người dùng tạo cuộc và tin đầu → `OPEN`.
2. Admin đủ quyền bấm **Nhận xử lý** → `IN_PROGRESS`, ghi người phụ trách.
3. Admin phụ trách bấm **Trả về hàng chờ** và nhập lý do 1–500 ký tự → `OPEN`, bỏ người phụ trách hiện tại, giữ lịch sử.
4. Admin quản lý phân công một Admin hợp lệ vào cuộc `OPEN` → `IN_PROGRESS`; chuyển một cuộc đang xử lý cho người khác thì vẫn `IN_PROGRESS` và lưu người cũ/mới cùng lý do.
5. Admin phụ trách có `support_reply`, hoặc Admin có `support_manage`, bấm **Đã giải quyết**, nhập tóm tắt 1–500 ký tự → `RESOLVED`. Cuộc còn `OPEN` chỉ Admin quản lý được kết thúc và phải ghi lý do, ví dụ yêu cầu trùng hoặc người dùng không còn cần hỗ trợ.
6. Chính người yêu cầu mở lại một cuộc `RESOLVED`, kèm một tin mới giải thích vấn đề còn tồn tại → `OPEN`, xóa phân công hiện tại và giữ lịch sử người từng xử lý. Không mở lại nếu tài khoản đã có cuộc chưa kết thúc khác; giữ tin nháp và dẫn tới cuộc đó.

V1 chỉ Admin kết thúc cuộc hỗ trợ. Người dùng có thể đề nghị kết thúc qua tin nhắn. Admin không tự mở lại cuộc đã giải quyết; người dùng chủ động mở lại cùng vấn đề hoặc tạo yêu cầu mới cho vấn đề khác, khi chưa có cuộc đang mở.

Mất kết nối, hết phiên hoặc Admin logout **không** làm đổi trạng thái/nhả phân công. Nếu Admin phụ trách bị khóa, bị xóa hoặc mất quyền hỗ trợ, cuộc cần được đánh dấu **cần phân công lại** trên hộp thư; đây là dấu hiệu vận hành, không phải trạng thái thứ tư. Admin quản lý chuyển/trả về hàng chờ; hệ thống không tự cấp bù quyền cho người cũ.

Hai Admin nhận đồng thời chỉ có một người thành công; người còn lại tải lại cuộc hỗ trợ. Gửi tin/đóng/chuyển người xử lý trên trạng thái đã cũ phải được từ chối để tải lại, không âm thầm ghi đè.

## 5. Tin nhắn, đã đọc và mất kết nối

- Mỗi tin có người gửi xác thực, thời điểm do server xác định và ID ổn định. Hiển thị theo thứ tự server, có tiêu chí phụ bằng ID; không dùng đồng hồ máy khách để quyết định thứ tự.
- Người dùng và Admin phụ trách gửi khi người nhận offline được. “Đã gửi” nghĩa là server đã lưu thành công, không đồng nghĩa người nhận đang online hoặc đã đọc.
- Lưu DB thành công rồi mới báo tin mới. Lưu thất bại thì không hiện thành công hoặc phát một tin không tồn tại trong lịch sử.
- Gửi lại cùng một lần gửi do retry/mạng chập chờn không sinh tin trùng. Hai tin có cùng chữ nhưng là hai lần gửi chủ động khác nhau vẫn là hai tin.
- Lịch sử cần tải theo trang; tải lại trang/kết nối lại lấy phần còn thiếu từ server, không xóa lịch sử hoặc ghi lại các tin đã có.
- “Chưa đọc” tính trên tin của phía còn lại; không đếm tin tự gửi hoặc sự kiện hệ thống. Chỉ tăng mốc đã đọc tới tin thực sự được tải/hiển thị, không đánh dấu các tin mới đến sau đó.
- Người dùng có mốc đọc riêng. Mỗi Admin có mốc đọc riêng; một Admin đọc không tự đánh dấu đã đọc cho tất cả Admin khác.
- Khi mở lại cuộc hỗ trợ, giữ lịch sử và mốc đọc đã có. Khi chuyển người phụ trách, Admin mới có thể đọc lại đầy đủ; không giả định người mới đã đọc vì người cũ đã đọc.
- Hết hạn access token phải ngừng dùng phiên realtime đó; FE làm mới qua luồng Auth hiện có rồi kết nối lại. Không thay chính sách logout/thu hồi phiên của toàn hệ thống trong module này.
- BE phải kiểm quyền khi đọc/gửi/đăng ký nhận tin và khi phát tin riêng, không dựa vào việc đã vào trang chat một lần. Khi tài khoản/quyền không còn hợp lệ, không tiếp tục phát nội dung riêng cho phiên cũ.

Nếu người yêu cầu bị khóa/xóa sau khi đã mở cuộc hỗ trợ, họ không tiếp tục chat bằng tài khoản đó; Admin vẫn được tra cứu lịch sử theo quyền và kết thúc/phân công xử lý nội bộ, nhưng không gửi thêm câu trả lời chat tới tài khoản không còn hợp lệ. Khi tài khoản được khôi phục, luồng đọc/mở lại tuân theo trạng thái cuộc hỗ trợ đang có.

## 6. Thông tin trên các màn hình

### Web Employer/Jobseeker

Có nút Liên hệ hỗ trợ; cuộc đang mở; danh sách các cuộc đã giải quyết; chủ đề/nhóm vấn đề; trạng thái; tên hiển thị của Admin phụ trách; lịch sử tin và số tin chưa đọc. Có nhập/gửi tin và mở lại khi đủ điều kiện. Không hiển thị email nội bộ, quyền hoặc các cuộc hỗ trợ khác của Admin.

### Web Admin

Hộp thư hiển thị chủ đề, nhóm vấn đề, người yêu cầu, loại EMPLOYER/JOB_SEEKER, trạng thái, người phụ trách, tin gần nhất, thời điểm có tin và số chưa đọc. Có bộ lọc Chờ tiếp nhận / Tôi phụ trách / Cần phân công lại / Đã giải quyết, lọc loại tài khoản và tìm chủ đề hoặc người yêu cầu. Hàng chờ ưu tiên yêu cầu chờ lâu; danh sách trao đổi ưu tiên tin gần nhất. Bước 2 sẽ chốt phân trang/sort cụ thể.

Trong màn chi tiết có hội thoại và các nút theo quyền/trạng thái: Nhận xử lý, Trả về hàng chờ, Chuyển người phụ trách, Đã giải quyết. Hành động quản trị lưu người thao tác, thời gian và lý do/tóm tắt. Thay đổi trạng thái không sửa nội dung tin cũ.

Cuộc hỗ trợ không tự thay trạng thái xác minh công ty, tin tuyển dụng, đơn ứng tuyển hoặc tài khoản. Việc đã xác minh công ty cũng không tự đóng cuộc hỗ trợ. Những hành động đó vẫn là luồng nghiệp vụ riêng.

## 7. Phần riêng và phần cần phối hợp

### Có thể xây thành module hỗ trợ riêng

Logic cuộc hỗ trợ/tin nhắn/trạng thái/phân công; kiểm quyền theo cuộc; controller/service/DTO riêng; lưu trữ riêng; thông báo realtime theo người tham gia; test, Swagger và Bruno riêng. Không thêm trường chat vào entity User/Company/Post/Application chỉ để phục vụ hỗ trợ.

Bản demo Admin và màn người dùng giả lập có thể đặt riêng để kiểm tra hai phiên trước khi sửa FE chính. Không tự thêm demo vào commit BE, theo yêu cầu đã chốt của dự án.

### Tái sử dụng nhưng không tự sửa trong bước 1

- `UserRole` hiện có ADMIN, EMPLOYER, JOB_SEEKER; danh tính người dùng từ `CurrentUserPrincipal`/JWT hiện có. Không thêm tài khoản hoặc loại role để mô phỏng.
- Đọc tên, loại, trạng thái tài khoản và quyền cần thiết; không lấy password/token, CV, đơn hoặc hồ sơ công ty để gửi cùng response chat.
- API quản trị hiện có tiếp tục hoạt động độc lập. 39 API Admin hiện tại không thay đổi bởi tài liệu bước 1; số API mới sẽ xác định ở bước 2.

### Phải lập kế hoạch phối hợp ở bước sau

- **Cấu hình bảo mật/kết nối WebSocket và origin:** xem cách tích hợp với JWT/SecurityConfig hiện tại; không tự mở rộng đường dẫn công khai hoặc nới bảo vệ để kết nối được.
- **Permission và cấp quyền:** `PermissionSeedingJob` hiện liệt kê cố định các nhóm quyền, nên việc thêm quyền cần chọn cách đăng ký/khởi tạo rõ ràng. Tạo permission và gán permission cho role hiện có là hai việc riêng; không tự sửa/cấp quyền DB chung.
- **Migration/lịch sử/phân công/mốc đã đọc:** chốt ở bước 2, thử trên DB riêng. Không chạy migration hoặc ghi vào DB chung chỉ để làm bước thiết kế.
- **Hai FE Employer/Jobseeker:** người phụ trách cần gắn nút/màn chat, gửi token và xử lý kết nối. Chỉ làm BE Admin không tạo ra được chat hai chiều hoàn chỉnh trên ba web.
- **Web Admin chính và triển khai:** cần thống nhất màn hỗ trợ, quyền hiển thị, cấu hình proxy WebSocket và số instance BE. Redis đang dùng làm cache không tự cung cấp sẵn cơ chế phát chat giữa nhiều instance.

Theo giới hạn người dùng đã đặt: hạng mục cần sửa BE chung hoặc phần của người khác phải được tách ra để phối hợp, không âm thầm làm kèm. Cần xác định rõ những phần này trước khi hứa hoàn thành realtime trên hệ thống thật.

## 8. Các tình huống bắt buộc kiểm tra ở bước triển khai

1. Employer có công ty chưa xác minh vẫn tạo và gửi được yêu cầu khi tài khoản hợp lệ.
2. Jobseeker gửi khi không có Admin online; sau đó Admin nhận và đọc đủ tin.
3. Hai tab tạo cùng lúc chỉ có một cuộc chưa kết thúc; nội dung nháp không bị mất.
4. Hai Admin nhận đồng thời chỉ một người thành công; Admin còn lại không gửi nhầm vào cuộc đã được người khác nhận.
5. Người dùng khác đoán ID, cùng công ty hoặc giả senderId vẫn không đọc/gửi/nhận tin của người khác.
6. Admin chỉ đọc không nhận/trả lời/chuyển/đóng; Admin không phụ trách không gửi câu trả lời.
7. Gửi lại do mất mạng không tạo tin trùng; tải lại/kết nối lại vẫn đủ lịch sử.
8. Đọc lịch sử khi có tin đến đồng thời không đánh dấu nhầm tin chưa hiển thị là đã đọc.
9. Đóng và gửi cùng lúc, hoặc chuyển người phụ trách và trả lời cùng lúc, không lưu trạng thái/tin trái quy tắc.
10. Mở lại cần tin mới và không vượt giới hạn một cuộc đang mở; giữ lịch sử quyết định cũ.
11. Tài khoản/quyền bị thu hồi hoặc token hết hạn không tiếp tục dùng phiên realtime cũ.
12. Lỗi lưu dữ liệu không báo gửi thành công; retry có kết quả xác định. Nội dung hiển thị dạng text, không chạy HTML/script.
13. Module hỗ trợ không mở lại các API Admin đã gỡ, không trao quyền đọc CV/đơn và không thay luồng tuyển dụng/xác minh.

## 9. Kết quả của bước 1 và điểm chốt trước bước 2

Người phụ trách dự án cần xem các lựa chọn V1: chỉ tài khoản đăng nhập hợp lệ; một cuộc chưa kết thúc mỗi tài khoản; người dùng chủ động mở; một Admin phụ trách; chỉ Admin kết thúc; người yêu cầu được mở lại kèm tin mới; ba quyền hỗ trợ riêng; chat chữ trước.

Nếu các lựa chọn này được đồng ý, bước 2 sẽ thiết kế dữ liệu, API/quyền, quy tắc cạnh tranh và danh sách file cần sửa, trong đó tách rõ phần module riêng với các điểm tích hợp chung. Chưa triển khai bước 2 chỉ từ tài liệu này.

**Đối chiếu mã nguồn dùng để thiết kế:** UserRole, CurrentUserPrincipal, JwtAuthenticationFilter, AdminAccessPolicy, SecurityConfig, PermissionSeedingJob và WebConfig hiện có. Chỉ đọc source; không đọc/ghi DB hoặc thay cấu hình chạy. Chưa sửa code, thêm dependency, chạy ứng dụng, cập nhật Swagger/Bruno, commit/push hoặc thay đổi ba web trong bước 1.
