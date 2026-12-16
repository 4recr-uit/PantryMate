# Xóa bếp chỉ dành cho Owner

Trong My kitchens, chỉ thẻ bếp mà tài khoản hiện tại là Owner có dấu ⋮.
Nhấn ⋮, kiểm tra tên bếp trong hộp thoại rồi chọn Delete hoặc Cancel.

## Hành vi

- ViewModel kiểm tra vai trò và chặn gửi yêu cầu xóa trùng.
- Repository đọc lại bếp trong transaction và kiểm tra Owner.
- Transaction xóa document bếp, các inventory liên kết (bao gồm ID cũ) và shopping của bếp. Nếu bất kỳ thao tác nào lỗi, toàn bộ transaction thất bại.
- Listener cập nhật danh sách bếp trên các tài khoản thành viên. Máy đang mở bếp đã bị xóa quay về My kitchens.
- Demo chỉ xóa dữ liệu cục bộ.

## Bước cần làm trên Firebase thật

Thay toàn bộ Rules đang triển khai bằng nội dung firestore.rules trong thư mục gốc rồi Publish.
Rules mới kiểm tra Owner trên server cho thao tác xóa kitchens, inventories và shopping.
Rules cũ đã gửi trước đây chặn delete nên chức năng xóa bếp thật sẽ báo lỗi cho đến khi Publish bản mới.

Không xóa bếp thật trong quá trình kiểm thử tính năng này.

## Kết quả kiểm thử

- Build app, APK test và lint: đạt; lint 0 lỗi, 59 cảnh báo.
- 25 unit test đạt, gồm Owner/Member, chặn xóa trùng, lỗi/xử lý retry và đồng bộ xóa qua hai ViewModel.
- 44 test Firestore Rules trên emulator đạt, gồm Member/ngoài bếp bị chặn, Owner xóa transaction và xác nhận không còn inventory/shopping mồ côi.
- Instrumentation: 9 bài đạt, 2 bài bỏ qua theo điều kiện (Firebase thật cần opt-in và chế độ thiếu cấu hình); cả hai test UI xóa bếp mới đều đạt.
- Log: app/build/delete-kitchen-final.log, app/build/rules-validation/delete-run.log, app/build/delete-kitchen-ui-tests.log.
