# Đăng nhập Facebook cho PantryMate

App dùng Facebook Login SDK 19.0.1 để lấy credential và Firebase Auth để đăng nhập. Google và Email/Password vẫn dùng luồng hiện có. Có thêm một dependency `facebook-login`; không đổi Firestore Rules hay cấu trúc dữ liệu.

## 1. Tạo và cấu hình Meta App

- Vào [Meta for Developers](https://developers.facebook.com/apps/), tạo/chọn app có use case đăng nhập người dùng bằng Facebook. Tên và vị trí mục trong Dashboard có thể khác theo loại app/use case.
- Trong cấu hình app, thêm nền tảng **Android**:
  - Package: `com.pantrymate`
  - Activity class: `com.pantrymate.MainActivity`
  - Key Hash của chứng chỉ ký bản debug trên máy hiện tại:

    ```text
    zV3SSp8pzmUq/IKTaikI+/HGQgs=
    ```

- Key Hash này là Base64 của fingerprint SHA-1 của chứng chỉ, không phải chuỗi SHA-1 có dấu `:`. Bản release hoặc máy dùng debug keystore khác cần Key Hash tương ứng. Người cài cùng APK không cần Key Hash riêng theo điện thoại.
- Lấy **App ID** và **App Secret** trong Dashboard để dùng ở bước Firebase.

## 2. Bật Facebook trên Firebase

1. Mở đúng project PantryMate → **Authentication → Sign-in method → Facebook**.
2. Enable, nhập **App ID** và **App Secret** của cùng Meta App rồi Save.
3. Sao chép **OAuth redirect URI** Firebase cung cấp. Thêm URI đó vào **Facebook Login → Settings → Valid OAuth Redirect URIs** trên Meta. Giữ nguyên đầy đủ host và đường dẫn do Firebase cung cấp.

App Secret chỉ nhập trên Firebase Console. Không thêm vào Android app, file cấu hình local, log hay Git.

## 3. Cấu hình trên máy

Lấy **Client Token** của Meta App trong phần cài đặt nâng cao/bảo mật của Dashboard. Client Token khác App Secret và khác access token của người đăng nhập.

Copy `facebook.properties.example` thành `facebook.properties` ở thư mục gốc project:

```properties
appId=APP_ID_CUA_META_APP
clientToken=CLIENT_TOKEN_CUA_META_APP
```

- File thật đã được `.gitignore` bỏ qua.
- Chỉ dùng App ID và Client Token trong file này. Client Token cần được đóng gói cho Facebook SDK; không được coi nó như App Secret.
- Gradle sinh App ID, Client Token và scheme `fb<appId>` cho manifest. Không cần tự sửa `AndroidManifest.xml` hoặc thêm chuỗi vào `strings.xml`.
- Build/cài lại sau mỗi lần đổi file. Ví dụ: ` .\gradlew.bat assembleDebug`.
- Nếu chưa có cấu hình, app vẫn build; nút Facebook sẽ thông báo cần cấu hình khi được bấm.

## 4. Cho bạn trong nhóm test

Khi Meta App ở Development mode, dùng tài khoản có vai trò **Admin / Developer / Tester** trong app. Người được mời cần chấp nhận lời mời tương ứng trước khi thử.

Không cần công khai app chỉ để kiểm thử nội bộ bằng các tài khoản có vai trò. Nếu muốn cho người dùng ngoài nhóm đăng nhập, làm theo các yêu cầu xuất bản/Live và quyền truy cập mà Meta Dashboard liệt kê cho chính app đó; có thể gồm chính sách quyền riêng tư, hướng dẫn xóa dữ liệu hoặc quy trình xét duyệt.

## Hành vi trong PantryMate

- Có nút Facebook trên Login và Signup. Chỉ xin `public_profile` và `email`.
- Hủy đăng nhập trả về bình thường, không tạo lỗi giả.
- Access token chỉ được truyền cho Firebase Auth; không lưu vào Firestore hoặc log.
- Hồ sơ `users/{uid}` chỉ được tạo nếu chưa tồn tại. Tên đã sửa trong app không bị ghi đè khi đăng nhập lại.
- Facebook không cung cấp email hoặc người dùng từ chối quyền email: app báo rõ và hướng dẫn cấp quyền hoặc dùng Google/Email-Password.
- Firebase trả email chưa xác minh: vẫn dùng màn xác minh email hiện tại trước khi cho vào bếp. Không tự gán `email_verified=true` và không nới Rules.
- Cùng email với tài khoản Google/Email-Password không có nghĩa Facebook luôn tự liên kết. Nếu Firebase yêu cầu dùng phương thức cũ, app báo để người dùng quay lại đúng phương thức; không tự gộp UID hay di chuyển dữ liệu bằng email.
- Tài khoản không có provider `password` xem hướng dẫn quản lý mật khẩu tại dịch vụ đăng nhập. Tài khoản có mật khẩu PantryMate vẫn đổi mật khẩu trong app.
- Đăng xuất xóa phiên Firebase và phiên Facebook SDK; Google Credential Manager tiếp tục được dọn như trước.
- SDK chỉ khởi tạo khi người dùng bấm Facebook. Đã tắt tự ghi app events, thu thập advertiser ID và product-improvement logging bằng cấu hình SDK.

## Checklist tự test

1. Chưa có `facebook.properties`: mở app/đăng nhập Google và Email như trước; bấm Facebook hiện hướng dẫn cấu hình.
2. Sau cấu hình: Facebook có email và có role tester đăng nhập được từ Login lẫn Signup.
3. Hủy hộp thoại; bấm đăng nhập lại; xoay màn hình trong lúc chọn tài khoản.
4. Tài khoản mới tạo hồ sơ đúng một lần; đăng nhập lại giữ nguyên UID, tên và bếp.
5. Email trùng tài khoản cũ: dữ liệu vẫn theo UID Firebase, lỗi khác phương thức không tạo hồ sơ thay thế.
6. Từ chối chia sẻ email / Facebook chỉ có số điện thoại: có thông báo rõ, không vào bếp bằng hồ sơ thiếu email.
7. Nếu email chưa xác minh: gửi và kiểm tra xác minh được trước khi vào bếp.
8. Đăng xuất rồi đăng nhập lại/chọn tài khoản khác; kiểm tra tài khoản Facebook-only không mở form mật khẩu PantryMate.
9. Kiểm tra thiết bị có và không cài Facebook, có trình duyệt hỗ trợ đăng nhập. App không tự dựng WebView đăng nhập riêng.
10. Kiểm tra App ID, Key Hash, Client Token hoặc quyền tester sai: hiện lỗi và không kẹt loading.

## Tài liệu

- [Firebase: Facebook Login trên Android](https://firebase.google.com/docs/auth/android/facebook-login)
- [Meta: Facebook Login trên Android](https://developers.facebook.com/docs/facebook-login/android/)
- [Meta: vòng đời phát triển và vai trò tester](https://developers.secure.facebook.com/docs/apps/managing-development-cycle)
- [SDK Facebook Android: bản phát hành](https://github.com/meta/facebook-android-sdk/releases)
