# Swagger và Bruno — BE Admin

Phạm vi ngày 28/10/2026: 39 API `/api/v1/admin/**`. Không thêm API nghiệp vụ, không thay quyền hoặc hợp đồng của User/Employer/Auth/File.

## Swagger

- Giao diện: `/swagger-ui.html` (chọn nhóm **Backend Admin**).
- JSON riêng Admin: `/v3/api-docs/admin`.
- JSON toàn hệ thống hiện có: `/v3/api-docs`.
- Chọn **Authorize**, nhập access token của Admin. Refresh token không dùng để gọi API nghiệp vụ.

Đã bổ sung 17 mô tả thao tác còn thiếu, tag cho Audit/Lookup/Mẫu CV, quyền cụ thể trên từng operation và mã lỗi có schema JSON. Schema thành công vẫn được suy ra từ kiểu trả về thực của controller, bao gồm response generic, các overview đã thu gọn và mẫu CV dùng `JsonUnwrapped`.

Dashboard mô tả ngày bao gồm cả hai đầu theo giờ Việt Nam, tối đa 366 ngày, DAY/MONTH và `pendingLimit` 1–20. Tổng/trạng thái/hàng đợi là hiện tại; `newInPeriod` và `series` tính theo kỳ. API kiểm duyệt tin không tuyên bố đã triển khai quy trình duyệt bắt buộc trước công khai.

`AdminOpenApiConfiguration` chỉ tùy chỉnh tài liệu cho controller có đường dẫn Admin. Không thay cấu hình chung, handler nghiệp vụ, kiểm quyền hoặc migration. Cần chạy bản BE mới và bật springdoc trong môi trường mới xem được tài liệu mới; launcher demo local đang tắt Swagger nên không đại diện cho Swagger của bản build này.

## Bruno

Collection được cập nhật trong repo `Smart-Job/Bruno`, thư mục `BackendAdmin`, dùng định dạng OpenCollection YAML hiện có. Có **46 request**: 39 Admin, 4 Auth hỗ trợ và 3 File hỗ trợ. Ba request File chỉ tương ứng hai endpoint, vì preview/download khác query `download`.

1. Mở `opencollection.yml`, chọn environment `BackendAdmin Local`, chỉnh `serverUrl` theo BE thực tế.
2. Nhập `adminEmail` và `adminPassword` qua Secret Variables; chạy `Auth/Login Admin` rồi `Admin Me`.
3. Tự chọn ID đối tượng. GET chi tiết để lấy version mới nhất; `verificationRequestVersion` lấy từ hồ sơ, không lấy version công ty.
4. Request ghi mặc định bị khóa bởi `allowAdminWrites=false`. Chỉ bật khi chủ động kiểm tra đúng môi trường/đối tượng. Không tự động chạy các request ghi lên DB chung để trình diễn.
5. Xem README và docs từng request để biết quyền, query, body, response và các trường bắt buộc. Không lưu credential/token thật vào Git; token sau login được giữ ở runtime Bruno.

Đã gỡ 21 request Admin nghỉ, bổ sung 4 dashboard, cập nhật overview/dossier, body/query và file giấy tờ theo policy hiện tại. Không sửa các collection của thành viên khác.

## Kiểm chứng

`AdminOpenApiDocumentationTest` sinh JSON springdoc thật qua MockMvc với service mock; không kết nối DB. Kiểm tra đủ 39 operation, Bearer/quyền, schema response/body, lỗi, ngày/giới hạn và response thu gọn. JSON được ghi ra `target/admin-openapi.json` để đối chiếu với Bruno.

Collection đã được đối chiếu method/path/query/body với JSON Swagger và hợp đồng API, kiểm tra OpenCollection schema, cú pháp script, bắt version/file ID và khóa request ghi. Đây không phải kết quả thực thi các request ghi lên DB hoặc xác nhận server production đã cập nhật.
