# Tạo sơ đồ Use Case Smart Job trong Visual Paradigm Desktop

Plugin được sinh từ `.agents/skills/project-diagram-code/examples/smart-job-overview-use-cases.json` và biên dịch với `openapi.jar` có sẵn trong Visual Paradigm 18.1. Nút plugin tạo **một sơ đồ mới**, gồm 7 actor, 38 use case, các association và 7 quan hệ Include/Extend native. Không dùng AI Diagram Generation hoặc Pipeline.

## Cài vào Visual Paradigm

1. Lưu dự án Visual Paradigm đang mở.
2. Vào **Help > Install Plugin**.
3. Chọn cài từ file ZIP và trỏ tới `docs/diagrams/smart-job-usecase-plugin.zip`.
4. Khởi động lại Visual Paradigm.
5. Bấm nút **Tao Use Case Smart Job** trên thanh công cụ. Plugin sẽ tạo sơ đồ mới trong dự án đang mở; lưu dự án để giữ sơ đồ.

Plugin không sửa sơ đồ AI đã có. Mỗi lần bấm nút sẽ tạo thêm một sơ đồ mới.

## Tạo lại plugin sau khi chỉnh mô hình

Từ thư mục gốc dự án, chạy:

```powershell
& 'C:\Users\ADMIN\AppData\Local\Programs\Python\Python311\python.exe' .agents/skills/project-diagram-code/generate_vp_plugin.py --model .agents/skills/project-diagram-code/examples/smart-job-overview-use-cases.json --out docs/diagrams --vp-home 'D:\Set Up\Visual Paradigm 18.1' --javac 'C:\Program Files\Java\jdk-21\bin\javac.exe'
```

Sau khi tạo lại ZIP, cài lại plugin trong Visual Paradigm để cập nhật.
