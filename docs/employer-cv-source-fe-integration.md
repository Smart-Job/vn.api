# Bàn giao FE — xem CV gốc trong đơn ứng tuyển

Áp dụng cho màn chi tiết đơn của **nhà tuyển dụng**. Các API dưới đây đã có tiền tố `/api/v1` và cần `Authorization: Bearer <employerAccessToken>`. Backend chỉ trả đơn thuộc tin của tài khoản nhà tuyển dụng đang đăng nhập.

## Luồng hiển thị

1. Lấy chi tiết đơn như hiện tại: `GET /api/v1/employer/applications/{applicationId}`.
2. Lấy đúng CV đã nộp: `GET /api/v1/employer/applications/{applicationId}/resume`. Đọc `data.resumeSource` và `data.sourceFile` trong wrapper `ApiResponse`.
3. Nếu `resumeSource === "UPLOADED"` và `sourceFile?.filePath` có giá trị, tải tệp gốc qua `sourceFile.filePath` bằng HTTP client có Bearer token. Dùng khung xem PDF hiện có; với DOCX, dùng khung xem hỗ trợ DOCX hoặc cho tải xuống.
4. Các trường hợp còn lại tiếp tục dựng CV từ `html`/`templateHtml` và dữ liệu các mục như hiện tại. Đơn đã nộp trước thay đổi này không có thông tin tệp gốc nên đi theo nhánh HTML.

Ví dụ phần dữ liệu của `GET .../resume` khi đơn dùng CV tải lên:

```json
{
  "data": {
    "resumeSource": "UPLOADED",
    "sourceFile": {
      "id": 55,
      "fileName": "CV-Nguyen-Van-A.pdf",
      "type": "resume-source",
      "filePath": "https://api.example.com/api/v1/employer/applications/31/resume/source-file",
      "key": "resume-source/CV-Nguyen-Van-A.pdf"
    },
    "html": "<div class=\"cv-page\">...</div>",
    "templateHtml": null
  }
}
```

`sourceFile.filePath` có thể là URL tuyệt đối hoặc đường dẫn tương đối, tùy cấu hình API. Nó đã trỏ tới endpoint theo **đơn ứng tuyển**; FE không cần ghép ID tệp thành URL `/files/{id}/download`. `ApplicationResponse.resumeId` cũng không dùng để tìm tệp: CV trong thư viện của ứng viên có thể đã sửa hoặc xóa.

## Tải tệp có xác thực

`GET /api/v1/employer/applications/{applicationId}/resume/source-file` trả **dữ liệu PDF/DOCX**, không có wrapper JSON. Mặc định `Content-Disposition: inline`; thêm `?download=true` để nhận `attachment`.

```ts
const apiOrigin = new URL(api.defaults.baseURL ?? '/', window.location.href).origin;
const resumeUrl = new URL(`/api/v1/employer/applications/${applicationId}/resume`, apiOrigin).href;
const resume = (await api.get(resumeUrl)).data.data;

if (resume.resumeSource === 'UPLOADED' && resume.sourceFile?.filePath) {
  // api là HTTP client hiện có, tự đính kèm Bearer token.
  const fileUrl = new URL(resume.sourceFile.filePath, apiOrigin).href;
  const file = await api.get(fileUrl, { responseType: 'blob' });
  const previewUrl = URL.createObjectURL(file.data);
  // Dùng previewUrl cho khung xem; gọi URL.revokeObjectURL(previewUrl) khi đóng/đổi đơn.
}
```

Không đặt `sourceFile.filePath` trực tiếp vào `iframe src` nếu trình duyệt không gửi được Bearer token. Với PDF, có thể xem Blob URL trong iframe. Với DOCX, trình duyệt thường không hiển thị trực tiếp; dùng khung xem DOCX đang có hoặc nút tải. Khi tải xuống, gọi cùng URL với `download=true` và giữ Bearer token. Đặt tên tệp từ `sourceFile.fileName`.

## Lỗi và tương thích

| Trường hợp | Cách xử lý ở FE |
| --- | --- |
| `resumeSource` vắng mặt/`BUILDER`, hoặc `sourceFile` là `null` | Dựng CV từ HTML như trước. |
| Tải `source-file` trả `404` | Tệp không còn hoặc đơn không thuộc nhà tuyển dụng này; không thử URL tệp chung. Nếu đã lấy được nội dung CV, cho xem bản HTML và báo không mở được tệp gốc. |
| Trả `401` | Chạy luồng làm mới phiên/đăng nhập của app. |

Tệp CV nguồn hiện chỉ chủ tệp tải được qua `/api/v1/files/{id}/download`. Nhà tuyển dụng phải dùng endpoint theo đơn. Trước khi ứng viên nộp CV tải lên, màn nộp đơn cần nói rõ: **“Tệp CV gốc sẽ được chia sẻ với nhà tuyển dụng của tin này khi bạn nộp đơn.”**

Contract đầy đủ: [application-api.md](application-api.md), mục 6.4.
