# Đăng nhập Google cho PantryMate

Ứng dụng dùng Firebase Auth và Credential Manager, với các thư viện đã có trong project. Không thêm backend, database hay dependency mới.

## Cấu hình trên Firebase

1. Mở đúng Firebase project đang dùng trong `app/google-services.json`.
2. Vào **Authentication → Sign-in method → Add new provider → Google**. Bật Google, chọn email hỗ trợ của project rồi **Save**. Giữ Email/Password đang bật.
3. Vào **Project settings → General → Your apps**, chọn Android app **com.pantrymate**.
4. Trong **SHA certificate fingerprints**, thêm SHA-1 của chứng chỉ ký APK. Bản debug trên máy hiện tại dùng:

   ```text
   CD:5D:D2:4A:9F:29:CE:65:2A:FC:82:93:6A:29:08:FB:F1:C6:42:0B
   ```

   SHA-256 tương ứng, nếu cần đăng ký thêm:

   ```text
   4A:D9:B8:8E:45:08:6F:0B:CC:AE:2C:C3:9B:87:37:23:40:1E:18:15:76:76:E8:A7:3F:B4:F3:FB:53:94:B1:D3
   ```

5. Tải lại **google-services.json** sau khi bật Google và thêm SHA. Thay file tại:

   ```text
   E:\AndroidProject\PantryMate\app\google-services.json
   ```

6. Build và cài lại app. Bấm **Tiếp tục với Google**, chọn tài khoản và hoàn tất hộp thoại Google.

File cấu hình tại thời điểm triển khai chưa có Web OAuth client. Google Services plugin cần cấu hình mới để sinh `default_web_client_id`. Code kiểm tra tài nguyên này lúc chạy nên project vẫn build được trước khi cấu hình, nhưng chưa đăng nhập Google được.

Không cần dán client ID vào code. Không đưa client secret, mật khẩu hay token vào app.

## Debug, release và máy của bạn cùng nhóm

- SHA là của **chứng chỉ ký APK**, không phải của điện thoại. Hai người cài cùng APK có cùng SHA.
- Nếu bạn cùng nhóm tự build bằng debug keystore của máy họ, thêm SHA của keystore đó vào cùng Android app trên Firebase.
- Lấy SHA bằng `./gradlew signingReport` hoặc ` .\gradlew.bat signingReport` trên PowerShell.
- Bản release cần đăng ký SHA của chứng chỉ ký release thực tế. Nếu phát hành qua Google Play App Signing, đăng ký SHA chứng chỉ app signing của Play. Không dùng SHA debug thay cho release.
- Google Sign-In và App Check debug token là hai cấu hình khác nhau; phần Google này không thay đổi thiết lập App Check cho AI.

## Hành vi trong app

- Có nút Google trên cả màn đăng nhập và đăng ký.
- Hủy hộp thoại Google không được coi là lỗi đăng nhập.
- App dùng trạng thái xác minh email do Firebase trả về, không tự đánh dấu email đã xác minh.
- Nếu UID chưa có hồ sơ Firestore, app tạo `users/{uid}` gồm `uid`, `email`, `displayName`. Transaction chỉ tạo khi chưa tồn tại, không ghi đè hồ sơ cũ.
- Tên đã sửa trong PantryMate được giữ khi đăng nhập Google lại.
- Tài khoản chỉ có Google không bị yêu cầu nhập mật khẩu PantryMate để đổi mật khẩu. Settings hiển thị hướng dẫn quản lý mật khẩu tại Google. Tài khoản có provider `password` vẫn đổi mật khẩu như cũ.
- Đăng xuất xóa phiên Firebase và yêu cầu Credential Manager xóa trạng thái lựa chọn cũ. Lỗi dọn Credential Manager không giữ người dùng trong phiên Firebase.

## Tài khoản đã có cùng email

Firebase xác định tài khoản/UID khi nhận credential Google. App không tự tìm hồ sơ bằng email, không gộp dữ liệu giữa các UID và không tự xóa tài khoản cũ.

Nếu Firebase trả lỗi tài khoản đang dùng phương thức khác, app hướng dẫn đăng nhập bằng phương thức hiện có. Luồng liên kết provider thủ công trong Settings chưa được thêm trong thay đổi này.

## Checklist tự test

- Tài khoản Google mới: tạo đúng một UID/hồ sơ, tên hiển thị đúng và vào danh sách bếp.
- Google đã dùng trước đó: đăng nhập lại giữ nguyên hồ sơ và bếp.
- Đổi tên trong app rồi đăng xuất/đăng nhập Google: tên không bị tên Google ghi đè.
- Đăng nhập Google từ cả Login và Signup; hủy hộp thoại và bấm lại.
- Đăng xuất rồi chọn một tài khoản Google khác: không lẫn dữ liệu.
- Thử email đã có tài khoản Email/Password: kiểm tra UID và dữ liệu hiện có. Nếu có thông báo khác phương thức, dùng phương thức cũ; không tạo tài khoản thay thế để né lỗi.
- Tài khoản chỉ có Google: Settings không mở form mật khẩu PantryMate. Email/Password vẫn đổi mật khẩu được.
- Mất mạng, Google provider chưa bật, SHA sai hoặc file cấu hình cũ: hiện lỗi và thoát loading.
- Thử trên máy thật hoặc emulator có Google Play services. Người dùng phải có thể chọn hoặc thêm tài khoản Google.

## Có cần đổi Firestore không?

Không cần thêm field/collection hoặc publish Rules mới riêng cho tính năng này. Hồ sơ vẫn dùng cấu trúc `users/{uid}` hiện tại. Rules yêu cầu email verified của project vẫn được giữ.

## Tài liệu chính thức

- [Firebase: Google Sign-In trên Android](https://firebase.google.com/docs/auth/android/google-signin)
- [Android: Credential Manager và nút Google Sign-In](https://developer.android.com/identity/sign-in/credential-manager-siwg-implementation)
- [Firebase: liên kết nhiều phương thức với một tài khoản](https://firebase.google.com/docs/auth/android/account-linking)
