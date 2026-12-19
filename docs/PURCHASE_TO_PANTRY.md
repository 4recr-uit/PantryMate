# Chuyển món shopping vào pantry

- Tick món chưa mua mở ngay form nguyên liệu hiện có, điền sẵn tên/số lượng/đơn vị. Không ghi purchased trước khi lưu.
- Back/hủy form: món vẫn nằm trong shopping và chưa tick.
- Save: một transaction thêm nguyên liệu vào inventory và xóa mục tương ứng khỏi shopping. Lỗi ghi không xóa mục mua sắm.
- Hạn sử dụng và nơi bảo quản vẫn bắt buộc. Form giữ dữ liệu qua xoay màn hình.
- Hai người chuyển cùng món không tạo trùng. Nếu nguyên liệu đã có sau một lần chuyển thành công, thử lại không ghi đè; nếu món nguồn bị xóa/sửa trước khi chuyển thì báo lỗi.
- pantryIngredientId chỉ còn để đọc và dọn các mục đã chuyển bởi bản cũ; luồng mới không ghi marker này.
- Checkbox không còn bị reset về trạng thái cũ trong click handler, và không tự lưu trạng thái view riêng với dữ liệu danh sách, tránh chớp tick.
- Không thêm thư viện, màn hình, collection hoặc Rules mới.

Kiểm tra lần sửa này chỉ gồm build app và unit test PurchaseToPantryTest. Không chạy lại bộ test emulator/UI; người dùng tự kiểm tra thao tác.
