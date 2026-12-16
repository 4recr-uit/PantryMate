# Sửa giao diện và hồ sơ xác thực (16/12/2026)

## Nguyên nhân và thay đổi

- Helper Fragment.go bị đặt lệnh navigate vào nhánh return khi đã ở màn hình đích. Khi đích khác màn hình hiện tại, hàm không làm gì. Đã sửa để chỉ bỏ qua khi đích trùng; nút sắp hết hạn, thành viên, thêm/sửa nguyên liệu, thông báo, công thức và các liên kết đăng nhập/đăng ký hoạt động trở lại.
- Tên tài khoản trước đây lấy FirebaseAuth.currentUser.displayName, trong khi đăng ký lưu tên vào users/{uid}.displayName trên Firestore. AuthUiState hiện giữ hồ sơ Firestore, được tải trước khi công bố phiên đã xác thực, cả sau đăng nhập và khi khôi phục phiên.
- Trang chủ, danh sách thành viên và bảng tài khoản dùng cùng hồ sơ. Bảng tài khoản theo dõi cập nhật trạng thái theo vòng đời view. Tên trống dùng phần tên email, không dùng Alex Morgan của demo.
- Khi đổi UID hoặc chuyển giữa tài khoản thật và demo, dữ liệu cục bộ/bộ lọc/công thức của phiên trước được đặt lại; cập nhật cùng UID giữ nguyên các chỉnh sửa trong phiên. Thoát demo không đăng xuất phiên Firebase thật đang có.
- Đăng xuất xóa hồ sơ khỏi trạng thái auth và dọn phiên giao diện.

## Xác minh

- assembleDebug và assembleDebugAndroidTest: đạt với google-services.json của dự án pantrymate-997ef, package com.pantrymate.
- JVM: 12 bài đạt, gồm 6 bài mới về khôi phục hồ sơ, đợi hồ sơ trước khi đăng nhập thành công, thiếu hồ sơ, lỗi tải hồ sơ, lưu tên đăng ký và đổi tài khoản.
- Emulator API 36: 7 bài UI đạt; bài kiểm tra thiếu cấu hình được bỏ qua vì đã có Firebase.
- Firebase thật: bài LiveFirebaseAuthTest đạt. Dùng FirebaseApp phụ để tạo tài khoản tạm, ghi/đọc hồ sơ Anh Tuan, kiểm tra khôi phục phiên, đăng xuất và đăng nhập lại. Hồ sơ và tài khoản tạm đã được xóa trong finally. Không gửi email xác minh trong bài test này.
- Lint: 0 lỗi, 58 cảnh báo. git diff --check đạt.

Bài Firebase thật chỉ chạy khi truyền liveFirebase=true, không tự tạo tài khoản khi chạy bộ test mặc định:

    adb shell am instrument -w -r -e liveFirebase true -e class com.pantrymate.LiveFirebaseAuthTest com.pantrymate.test/androidx.test.runner.AndroidJUnitRunner

Log nằm trong app/build/ui-auth-live-build.log, app/build/ui-auth-device-tests.log và app/build/ui-auth-live-test.log.

## Giới hạn hiện tại

Kho nguyên liệu, bếp, thành viên và mua sắm vẫn dùng DemoRepository trong bộ nhớ. Xác thực và hồ sơ là Firebase thật; các thao tác bếp/kho chưa được lưu đồng bộ lên Firestore và mất khi tiến trình kết thúc. Đây là phần tích hợp dữ liệu tiếp theo, không phải chức năng được xác nhận bởi bài test hồ sơ.
