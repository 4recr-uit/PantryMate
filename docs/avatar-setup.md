# Avatar có sẵn, đồng bộ bằng Firestore

App có 10 avatar local và lựa chọn chữ tên. Chọn ở Tài khoản → Đổi ảnh đại diện, sau đó nhấn Lưu.

## Firebase cần làm

1. Vào Firestore Database → Rules, dán toàn bộ `firestore.rules` đã cập nhật trong project, rồi Publish.
2. Cài bản app mới lên các thiết bị dùng để test. Không cần Storage, thêm thẻ, nâng Blaze hoặc tải lại google-services.json chỉ để dùng avatar local.
3. Không cần tạo field thủ công. Khi chọn avatar, app tự lưu `avatarId` trong `users/{uid}` và `kitchens/{kitchenId}.members.{uid}`.

`avatarId = 0` hoặc chưa có field: chữ tên. `1..10`: bơ, cà chua, cà rốt, bông cải, nấm, chanh, dâu, bí đỏ, trứng, đậu Hà Lan. ID phải giữ nguyên ý nghĩa ở các phiên bản sau; không lưu Android drawable resource ID lên Firestore.

Ảnh nằm sẵn trong app. Hồ sơ và thành viên vẫn có listener Firestore để nhận thay đổi từ máy khác. Chưa bấm Lưu hoặc nhấn Hủy không đổi ảnh.

## Tự test

- Chọn từng avatar, Lưu, đăng xuất/đăng nhập lại.
- Mở cùng tài khoản trên hai máy: đổi trên máy này, máy kia nhận cùng ảnh.
- Tài khoản khác cùng bếp thấy đúng ảnh trong danh sách thành viên.
- Tạo/tham gia bếp mới: avatar theo hồ sơ hiện tại.
- Chọn Chữ tên để quay về mặc định; đổi tên thì chữ tên thay đổi theo.
- Hủy chọn hoặc mất mạng khi lưu: không báo lưu thành công giả, ảnh đã lưu trước đó vẫn dùng được.
- Rời/kick/chuyển quyền và sửa tên vẫn hoạt động ở bếp cũ chưa có avatarId.

Bản upload ảnh từ thư viện và Firebase Storage đã được gỡ. Các ảnh icon app trong assets/branding được giữ nguyên.
