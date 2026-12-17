# Chống xung đột nguyên liệu

Dùng Firestore transaction hiện có, không thêm thư viện, database hay công nghệ mới.

- Ingredient có revision: Long mặc định 0. Không cần thêm field thủ công cho dữ liệu cũ.
- Thêm mới chỉ chấp nhận ID chưa tồn tại. Sửa/xóa phải gửi bản gốc lúc mở form.
- Trong transaction, so sánh bản gốc với nguyên liệu mới nhất (cả revision và nội dung). Sửa thành công tăng revision của riêng món đó.
- Sửa hai món khác nhau không xung đột. Sửa một món đã bị xóa không tự tạo lại; xóa một món đã bị sửa cũng bị chặn.
- Form giữ bản gốc và nội dung qua xoay màn hình, không lấy dữ liệu live làm phiên bản gốc mới.
- Khi xung đột, giữ nội dung đang nhập. Keep editing tiếp tục giữ form, Load latest chủ động thay form bằng bản mới để chỉnh lại.
- Khi món đã bị xóa, có Close hoặc Save as new. Save as new giữ nội dung nhưng đổi sang ID mới, chỉ tạo khi người dùng bấm Save.
- Demo và Firestore dùng cùng logic trong Inventory. Luồng shopping -> pantry không thay đổi.

Không cần đổi Rules hiện tại vì revision nằm trong phần tử của mảng ingredients. Cần cập nhật app trên các máy cùng chỉnh sửa để tất cả lần sửa đều tăng revision. Đây là bảo vệ xung đột của app, không thay thế Rules kiểm soát quyền truy cập.

Xác minh: build app và APK test đạt; 23 unit test liên quan đạt, gồm 9 bài InventoryConflictTest mới, 5 bài demo và 9 bài chuyển shopping vào kho. Không chạy test UI/emulator. Có thêm ca UI về giữ snapshot qua recreate và Load latest để chạy khi cần.
Log: app/build/ingredient-conflict-build.log.
