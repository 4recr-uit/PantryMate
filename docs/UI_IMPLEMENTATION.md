# Triển khai giao diện PantryMate

## Tích hợp PR #1 với feat/auth

Giao diện mới sử dụng AuthUiState và AuthEvent của nhánh auth. Đăng ký tạo tài khoản Firebase, lưu hồ sơ có họ tên và gửi email xác minh; sau thành công quay lại đăng nhập. Đăng nhập chỉ phát trạng thái thành công sau kiểm tra hồ sơ. Khi thiếu cấu hình Firebase, các nút xác thực bị khóa và nút demo vẫn dùng được. Các Fragment/layout thử nghiệm cũ đã được thay thế bằng bộ màn hình UI mới.

Kiểm tra tích hợp ngày 15/12/2026: assembleDebug và 6 unit test đạt; lintDebug có 0 lỗi, 56 cảnh báo. Chạy AndroidJUnitRunner trực tiếp trên emulator API 36 ghi nhận 6 test, 0 thất bại, 0 bỏ qua, gồm test hồi quy thiếu cấu hình Firebase. Runner gặp DeadObjectException lúc ngắt UiAutomation sau khi test hoàn tất; tác vụ Gradle connectedDebugAndroidTest ghi 0 test nên không dùng báo cáo đó làm bằng chứng test đạt. Log runner thiết bị được lưu trong app/build/merge-device-runner.log. Chưa kiểm thử dịch vụ Firebase thật do thiếu google-services.json.

Các phần kết quả kiểm thử UI ban đầu bên dưới được giữ làm lịch sử triển khai.

## Phạm vi triển khai và các phần được giữ nguyên

Dự án hiện có 12 màn hình Fragment dùng XML, 4 bottom sheet Material, các bố cục phần tử danh sách dùng chung, hệ thống thiết kế Material 3 và cấu trúc một Activity với `MainActivity`/`NavHostFragment`. Toàn bộ giao diện mới sử dụng Android Views và ViewBinding. Các thư viện Compose và file giao diện Compose cũ chưa được sử dụng vẫn được giữ lại để tránh thay đổi cấu hình build ngoài phạm vi công việc.

`AuthRepo`, `AuthViewModel`, `AuthState`, các mô hình người dùng và cách hoạt động hiện có của Firestore được giữ nguyên. Lệnh đăng xuất vô điều kiện khi khởi động trong Activity cũ đã được bỏ để người dùng có thể duy trì trạng thái đăng nhập. Thay đổi chưa commit có sẵn trong `.idea/gradle.xml` không bị chỉnh sửa. Phần tích hợp PR #1 ghép nhánh UI với feat/auth; không đổi quy tắc bảo mật Firestore.

## Các màn hình

| Màn hình | Chức năng đã triển khai |
| --- | --- |
| Khởi động — Splash | Logo hình bát và chiếc lá, khẩu hiệu, chỉ báo tải; điều hướng theo trạng thái xác thực hiện có, không thêm thời gian chờ giả. |
| Đăng nhập — Login | Kiểm tra email/mật khẩu, bật/tắt hiển thị mật khẩu, trạng thái tải và thông báo lỗi từ lớp xác thực, gọi chức năng đăng nhập hiện có, có lối vào bản demo riêng. |
| Đăng ký — Signup | Kiểm tra họ tên, email, mật khẩu và xác nhận mật khẩu; gọi đăng ký Firebase, tạo hồ sơ có họ tên và gửi email xác minh; quay lại đăng nhập sau khi thành công. Nút demo riêng vẫn có sẵn. |
| Danh sách bếp | Hai thẻ bếp kèm vai trò và số thành viên; bottom sheet tạo/tham gia bếp; trạng thái tải, trống, lỗi và thử lại. |
| Trang chủ — Home | Chuyển bếp, tài khoản, cảnh báo, lời chào, số nguyên liệu và số sắp hết hạn, nguyên liệu nên dùng trước, lối tắt công thức, tiến độ mua sắm và thành viên. |
| Thành viên bếp | Tên bếp, số lượng và danh sách thành viên, nhãn chủ bếp/thành viên, mã mời và sao chép mã vào bộ nhớ tạm Android. |
| Kho nguyên liệu — Inventory | Tìm kiếm, bộ lọc nơi bảo quản chọn một mục, trạng thái hạn sử dụng, sửa nguyên liệu, nút nổi để thêm mới, trạng thái tải/trống/lỗi và thử lại. |
| Biểu mẫu nguyên liệu | Dùng chung cho thêm/sửa; danh sách chọn đơn vị và nơi bảo quản, bộ chọn ngày Material, kiểm tra dữ liệu, lưu và xác nhận trước khi xóa. |
| Công thức AI — AI Recipes | Trạng thái ban đầu/đang tạo/thành công/trống/lỗi, thử lại, tóm tắt nguyên liệu đang có và ba công thức mẫu cục bộ. |
| Chi tiết công thức | Hình minh họa cục bộ, thời gian nấu/số khẩu phần, nguyên liệu có sẵn và còn thiếu kèm định lượng, các bước được đánh số, thêm nguyên liệu thiếu vào danh sách mua sắm. |
| Mua sắm — Shopping | Tiến độ; bộ lọc All/To Buy/My Items/Purchased; bottom sheet thêm/sửa; phân công, nhận/bỏ nhận, đánh dấu đã mua/hoàn tác và xác nhận trước khi xóa. |
| Thông báo — Notifications | Nhóm đã hết hạn và sắp hết hạn riêng biệt, thông tin hạn sử dụng, biểu tượng cảnh báo, trạng thái trống và liên kết đến màn hình sửa nguyên liệu. |

Bốn bottom sheet gồm `CreateKitchenBottomSheet`, `JoinKitchenBottomSheet`, `ShoppingItemBottomSheet` và `AccountBottomSheet`. Phần tài khoản sử dụng chức năng đăng xuất gốc khi Firebase đã được cấu hình. Các thao tác xóa và đăng xuất có hộp thoại xác nhận Material.

## Hệ thống thiết kế và tài nguyên

- Màu thương hiệu `#347A50`, màu nền khối `#E4F0E5`, nền ứng dụng `#F7F8F4`, bề mặt trắng và các màu cảnh báo/lỗi/chữ/đường viền theo yêu cầu.
- Biểu tượng và nền cảnh báo/lỗi giữ màu tương ứng; chữ dùng biến thể đậm hơn để nhãn hạn sử dụng cỡ nhỏ dễ đọc.
- Các vai trò màu primary, secondary, tertiary, surface và container của Material 3 đều được cấu hình theo bảng màu của ứng dụng, bao gồm trạng thái chọn của chip và thanh điều hướng.
- Phông sans/Roboto hệ thống; tiêu đề màn hình 24sp, tiêu đề mục 18sp, nội dung 16sp, chú thích 12sp.
- Khoảng cách dùng chung 4/8/12/16/24/32dp; bán kính bo góc thẻ 16dp, nút/ô nhập 12dp; vùng chạm tối thiểu 48dp.
- `content_screen.xml` dùng chung thanh công cụ, tiêu đề, các vùng tính năng/thống kê/tiến độ tùy chọn, bộ lọc, phần hiển thị trạng thái, danh sách và nút thao tác. Mỗi Fragment cấu hình những vùng cần dùng; kho nguyên liệu và mua sắm có nút nổi để thêm mới.
- `item_content.xml` định nghĩa bố cục hàng thống nhất. Tám layout phần tử danh sách dùng lại bố cục này. `PantryListAdapter` sử dụng các lớp binding được sinh tương ứng và DiffUtil; sự kiện được chuyển qua callback, không phụ thuộc vào repository hay Fragment.
- Chuỗi văn bản, thông báo số nhiều về hạn sử dụng/số lượng, mảng đơn vị/nơi bảo quản, style, kích thước, vector cục bộ và nền biểu tượng được tách thành tài nguyên dùng chung. Layout login_layout.xml và các Fragment thử nghiệm cũ được thay bằng giao diện mới trong com.pantrymate.ui.
- Insets xử lý thanh hệ thống, vùng khuyết màn hình và bàn phím. Biểu mẫu và bottom sheet có thể cuộn để thao tác khi bàn phím mở. Binding của Fragment và bottom sheet được giải phóng trong `onDestroyView`; adapter được gỡ khỏi danh sách khi hủy view.

## Điều hướng

`res/navigation/nav_graph.xml` bắt đầu ở Splash và định nghĩa 12 điểm đến. Ngăn xếp điều hướng cũ được đặt lại khi chuyển giữa các luồng xác thực, chọn bếp và ứng dụng chính. Việc chuyển qua lại giữa đăng nhập và đăng ký không tạo các điểm đến trùng lặp.

```text
Khởi động -> Đăng nhập <-> Đăng ký -> Chọn bếp -> Trang chủ
                  \---- Khám phá demo ----/

Thanh điều hướng dưới: Trang chủ | Kho nguyên liệu | Công thức | Mua sắm
Trang chủ -> Thông báo -> Biểu mẫu nguyên liệu
Trang chủ -> Thành viên bếp
Kho nguyên liệu -> Biểu mẫu nguyên liệu (thêm hoặc sửa)
Công thức -> Chi tiết công thức -> Mua sắm
Tài khoản / Chuyển bếp -> Chọn bếp
Đăng xuất từ tài khoản -> Đăng nhập
```

Chỉ Home, Inventory, Recipe và Shopping hiển thị thanh điều hướng dưới. `NavigationUI` liên kết bốn ID menu với các điểm đến và lưu/khôi phục ngăn xếp của từng mục chính. Chọn lại tab đang mở không thực hiện thêm điều hướng. ID nguyên liệu, công thức và mục mua sắm được truyền dưới dạng String trong Bundle; không truyền repository qua điều hướng.

## Trạng thái và dữ liệu demo

`PantryViewModel` quản lý một `DemoRepository` có vòng đời theo Activity và cung cấp `StateFlow` chỉ đọc. Đây là dữ liệu demo trong phiên chạy, kể cả khi người dùng đăng nhập qua lớp xác thực thật. Dữ liệu mẫu không bao giờ được ghi vào Firestore. Mỗi cập nhật phát ra một bản trạng thái mới bất biến, giúp các màn hình liên quan cùng nhận thay đổi về nguyên liệu, mua sắm và bếp. Việc thu thập dữ liệu sử dụng `repeatOnLifecycle(STARTED)`.

Dữ liệu ban đầu có hai bếp, ba thành viên, 12 nguyên liệu với các trạng thái còn hạn/sắp hết hạn/đã hết hạn, ba công thức gợi ý và năm mục mua sắm với các trạng thái phân công/đã mua khác nhau. Bếp thứ hai có kho và danh sách mua sắm độc lập. Bếp mới tạo bắt đầu với dữ liệu trống. Mã tham gia demo là `MAPLE6` và `LOFT24`; mã của bếp mới tạo cũng dùng được trong cùng phiên chạy. Các thao tác này chưa kết nối dịch vụ mời hay quản lý thành viên thực tế.

Ngày được biểu diễn theo ngày lịch địa phương của người dùng, quy đổi thành mốc 00:00 UTC để tương thích với MaterialDatePicker. Cảnh báo gồm nguyên liệu đã hết hạn và nguyên liệu sẽ hết hạn trong vòng ba ngày. Nguyên liệu hết hạn hoặc không đủ số lượng không được tính là có sẵn cho công thức. Hiện tại, việc so sánh số lượng yêu cầu đơn vị khớp nhau; tự động quy đổi đơn vị và cộng gộp nhiều lô nguyên liệu cần được thống nhất khi tích hợp sau này.

Thêm nguyên liệu còn thiếu của công thức vẫn giữ lịch sử các mục đã mua và tránh tạo trùng với mục chưa mua có cùng tên. Thay đổi mua sắm cập nhật tiến độ ngay lập tức. Trạng thái ViewModel và bộ lọc đã chọn được giữ khi thay đổi cấu hình; dữ liệu demo không được lưu bền vững sau khi tiến trình ứng dụng bị kết thúc.

`DataLoadState` hỗ trợ trạng thái đang tải/sẵn sàng/lỗi và thử lại cho danh sách bếp/kho nguyên liệu. `RecipeState` hỗ trợ trạng thái ban đầu/đang tải/thành công/trống/lỗi và thử lại. Nguồn dữ liệu demo đồng bộ thường trả về thành công; không thêm độ trễ giả, không gọi AI bên ngoài và không cố tình tạo lỗi mạng.

## Cấu hình Firebase và công việc tích hợp còn lại

Bản mã nguồn hiện tại chưa có `google-services.json`. Plugin Google Services hiện có vẫn được giữ; tác vụ xử lý cấu hình chỉ được bỏ qua khi không tìm thấy cấu hình ở cấp app hoặc source set. Bản demo có thể build mà không cần tạo thông tin cấu hình giả. `MainActivity.firebaseAvailable` kiểm tra trước khi khởi tạo hoặc sử dụng AuthViewModel hiện có dựa trên Firebase. Màn hình đăng nhập giải thích việc thiếu cấu hình và vẫn cho phép vào bản demo.

Nhánh feat/auth đã cung cấp đăng ký, gửi email xác minh, lưu/kiểm tra hồ sơ và ánh xạ lỗi. UI dùng AuthUiState/AuthEvent; chỉ vào ứng dụng sau LoginSuccess, sau bước kiểm tra hồ sơ. Cần cung cấp cấu hình Firebase hợp lệ để kiểm thử dịch vụ thật. Khi thiếu cấu hình, cả đăng nhập và đăng ký bị vô hiệu hóa, lối vào demo vẫn hoạt động. Không hiển thị chức năng quên mật khẩu vì dự án chưa hỗ trợ.

Lập trình viên 1 tiếp tục phụ trách tích hợp bếp/kho nguyên liệu/Room/Firestore thực tế, xử lý lời mời và phân quyền. Lập trình viên 2 cần kết nối tạo công thức Gemini qua Firebase AI Logic, phân tích kết quả có cấu trúc, xử lý hủy và ánh xạ lỗi; kết nối cập nhật mua sắm cộng tác với repository đã thống nhất; bổ sung lập lịch nhắc hạn sử dụng bằng WorkManager. Hiện tại chưa gửi thông báo Android hay yêu cầu AI thực tế.

## Các hợp đồng dữ liệu cần thống nhất trước khi tích hợp

1. Định danh bếp, cách lưu bếp đang chọn, số thành viên, quyền của chủ bếp/thành viên; kiểm tra mã mời và kết quả tham gia bếp.
2. ID nguyên liệu, chuẩn hóa số lượng/đơn vị, các giá trị enum nơi bảo quản, cách xử lý múi giờ cho dữ liệu chỉ có ngày, ngưỡng cảnh báo hết hạn, cộng gộp các lô và kết quả thao tác xóa.
3. ID mục mua sắm, UID người được phân công có thể để trống, trạng thái đã mua, quyền sửa/nhận/đánh dấu đã mua, giải quyết xung đột và bảo đảm không tạo trùng khi thêm nguyên liệu từ công thức nhiều lần.
4. ID công thức, định lượng cần thiết, cách tính nguyên liệu có sẵn/còn thiếu, thời gian nấu/số khẩu phần/các bước, cấu trúc phản hồi được sinh và trạng thái lỗi AI.
5. Họ tên đăng ký được lưu trong hồ sơ Firestore. Cần thống nhất việc đọc hồ sơ để hiển thị tên người dùng trong toàn ứng dụng.
6. Luồng đọc nên cung cấp danh sách bất biến qua Flow/StateFlow cùng trạng thái tải/lỗi; phương thức cập nhật cần trả về kết quả có thể theo dõi. Sau khi thống nhất hợp đồng, thay thế các mô hình/adapter demo phía sau ViewModel; không coi các mô hình mẫu này là cấu trúc Firestore mới.

Các mô hình mẫu được tách riêng gồm `Kitchen`, `Member`, `Ingredient`, `ShoppingItem`, `RecipeIngredient`, `Recipe`, `KitchenData` và `DemoState` trong `data/demo/DemoRepository.kt`.

## Kiểm tra và kiểm thử

Các lệnh build/kiểm thử sử dụng JDK đi kèm Android Studio đã cài, thông qua `JAVA_HOME`:

```powershell
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug assembleDebugAndroidTest --console=plain
.\gradlew.bat connectedDebugAndroidTest --console=plain
```

Năm bài kiểm thử JVM mới cho repository kiểm tra việc tách dữ liệu giữa các bếp, nguyên liệu hết hạn/không đủ số lượng, tránh thêm trùng từ công thức, cập nhật trạng thái mua sắm dùng chung và kiểm tra tạo/tham gia bếp. `UiFlowTest` kiểm tra việc khởi tạo giao diện và phạm vi hiển thị thanh điều hướng dưới, kiểm tra dữ liệu/chọn ngày/lưu nguyên liệu, thêm từ công thức sang mua sắm, bottom sheet/lưu mục mua sắm, điều hướng/quay lại/chuyển bếp qua các nút trên giao diện. Ảnh chụp được lưu trong thư mục `ui-screenshots` thuộc vùng external-files của ứng dụng trên thiết bị kiểm thử.

Kết quả kiểm tra cuối cùng và danh sách file thay đổi được trình bày bên dưới.

## Kết quả kiểm tra UI trước khi tích hợp auth

Đã xác minh ngày 15 tháng 12 năm 2026:

- `assembleDebug`: thành công. APK: `app/build/outputs/apk/debug/app-debug.apk`.
- `testDebugUnitTest`: 6 bài đạt, 0 bài thất bại, gồm 5 bài kiểm thử repository mới và 1 bài có sẵn.
- `lintDebug`: 0 lỗi, 56 cảnh báo. Cảnh báo gồm mã hiện có, đề xuất cập nhật thư viện và tài nguyên dùng chung chưa được sử dụng; không dùng baseline để ẩn cảnh báo.
- `connectedDebugAndroidTest`: 5 bài đạt, 0 bài thất bại, 0 bài bị bỏ qua, gồm 4 bài kiểm thử UI mới và 1 bài instrumentation có sẵn.
- Thiết bị chạy thử: trình giả lập tạm thời Android 17 / API 37.2 x86_64 không mở cửa sổ, sử dụng system image SDK đã cài và WHPX. Báo cáo kiểm thử thiết bị ở `app/build/reports/androidTests/connected/debug/index.html`; báo cáo JVM và lint cũng nằm trong `app/build/reports`.
- `git diff --check`: đạt. Các file mã nguồn xác thực cần bảo toàn không có thay đổi.
- Ảnh chụp nằm trong `docs/screenshots`, gồm 11 màn hình có thể dừng để quan sát, 4 bottom sheet và 1 trạng thái công thức sau khi tạo. Splash chuyển màn hình ngay, không thêm thời gian chờ giả chỉ để chụp ảnh.

Không còn lỗi biên dịch, liên kết tài nguyên, lỗi lint hay lỗi kiểm thử thiết bị chưa được xử lý. Chưa kiểm thử đăng nhập Firebase thực tế vì bản mã nguồn này thiếu cấu hình ứng dụng Firebase. Dữ liệu dùng chung thực tế, Gemini và thông báo theo lịch vẫn là các hạng mục tích hợp nêu trên. Trước khi phát hành, cần mở rộng kiểm thử trên API tối thiểu và các kích thước thiết bị khác.

Sandbox Windows không khởi chạy được tiến trình do lỗi 1920, nên các lệnh trên máy chủ đã được phê duyệt được sử dụng để kiểm tra repository, chạy Gradle và trình giả lập. File và nhật ký của trình giả lập tạm nằm trong `app/build/ui-avd` và `app/build`, là các thư mục được Git bỏ qua; script tạm dùng để sinh XML đã được xóa.

## Danh sách file thay đổi

Thay đổi có sẵn trong `.idea/gradle.xml` không thuộc lần triển khai này, không được liệt kê bên dưới và vẫn được giữ nguyên.

### Các file đã chỉnh sửa
- `app/build.gradle.kts`
- `app/src/main/java/com/pantrymate/MainActivity.kt`
- `app/src/main/res/layout/login_layout.xml`
- `app/src/main/res/values/colors.xml`
- `app/src/main/res/values/strings.xml`
- `app/src/main/res/values/themes.xml`

### Các file mã nguồn, tài nguyên, kiểm thử và tài liệu đã tạo

- `app/src/androidTest/java/com/pantrymate/UiFlowTest.kt`
- `app/src/main/java/com/pantrymate/data/demo/DemoRepository.kt`
- `app/src/main/java/com/pantrymate/ui/AuthFragments.kt`
- `app/src/main/java/com/pantrymate/ui/BottomSheets.kt`
- `app/src/main/java/com/pantrymate/ui/IngredientFormFragment.kt`
- `app/src/main/java/com/pantrymate/ui/MainFragments.kt`
- `app/src/main/java/com/pantrymate/ui/PantryListAdapter.kt`
- `app/src/main/java/com/pantrymate/ui/UiSupport.kt`
- `app/src/main/java/com/pantrymate/viewmodel/PantryViewModel.kt`
- `app/src/main/res/drawable/bg_icon.xml`
- `app/src/main/res/drawable/ic_account.xml`
- `app/src/main/res/drawable/ic_add.xml`
- `app/src/main/res/drawable/ic_back.xml`
- `app/src/main/res/drawable/ic_check.xml`
- `app/src/main/res/drawable/ic_copy.xml`
- `app/src/main/res/drawable/ic_home.xml`
- `app/src/main/res/drawable/ic_leaf.xml`
- `app/src/main/res/drawable/ic_logo.xml`
- `app/src/main/res/drawable/ic_meal.xml`
- `app/src/main/res/drawable/ic_members.xml`
- `app/src/main/res/drawable/ic_more.xml`
- `app/src/main/res/drawable/ic_notification.xml`
- `app/src/main/res/drawable/ic_pantry.xml`
- `app/src/main/res/drawable/ic_recipes.xml`
- `app/src/main/res/drawable/ic_shopping.xml`
- `app/src/main/res/drawable/ic_switch.xml`
- `app/src/main/res/drawable/ic_warning.xml`
- `app/src/main/res/layout/activity_main.xml`
- `app/src/main/res/layout/bottom_sheet_account.xml`
- `app/src/main/res/layout/bottom_sheet_create_kitchen.xml`
- `app/src/main/res/layout/bottom_sheet_join_kitchen.xml`
- `app/src/main/res/layout/bottom_sheet_shopping_item.xml`
- `app/src/main/res/layout/content_screen.xml`
- `app/src/main/res/layout/fragment_home.xml`
- `app/src/main/res/layout/fragment_ingredient_form.xml`
- `app/src/main/res/layout/fragment_inventory.xml`
- `app/src/main/res/layout/fragment_kitchen_list.xml`
- `app/src/main/res/layout/fragment_kitchen_members.xml`
- `app/src/main/res/layout/fragment_login.xml`
- `app/src/main/res/layout/fragment_notification.xml`
- `app/src/main/res/layout/fragment_recipe.xml`
- `app/src/main/res/layout/fragment_recipe_detail.xml`
- `app/src/main/res/layout/fragment_shopping.xml`
- `app/src/main/res/layout/fragment_signup.xml`
- `app/src/main/res/layout/fragment_splash.xml`
- `app/src/main/res/layout/item_content.xml`
- `app/src/main/res/layout/item_expiring_ingredient.xml`
- `app/src/main/res/layout/item_ingredient.xml`
- `app/src/main/res/layout/item_kitchen.xml`
- `app/src/main/res/layout/item_member.xml`
- `app/src/main/res/layout/item_notification.xml`
- `app/src/main/res/layout/item_recipe.xml`
- `app/src/main/res/layout/item_recipe_ingredient.xml`
- `app/src/main/res/layout/item_shopping.xml`
- `app/src/main/res/menu/bottom_navigation.xml`
- `app/src/main/res/menu/screen_actions.xml`
- `app/src/main/res/navigation/nav_graph.xml`
- `app/src/main/res/values/arrays.xml`
- `app/src/main/res/values/dimens.xml`
- `app/src/main/res/values/plurals.xml`
- `app/src/test/java/com/pantrymate/DemoRepositoryTest.kt`
- `docs/UI_IMPLEMENTATION.md`

Các ảnh PNG được lưu trong `docs/screenshots/`; xem tên file cụ thể trong thư mục này.

### Liên kết nhanh đến ảnh chụp

[Trang chủ](screenshots/home.png) · [Kho nguyên liệu](screenshots/pantry.png) · [Công thức sau khi tạo](screenshots/recipes-generated.png) · [Chi tiết công thức](screenshots/recipe-detail.png) · [Mua sắm](screenshots/shopping.png) · [Tài khoản](screenshots/account.png)

Hàm hỗ trợ chụp ảnh trong kiểm thử instrumentation chờ các chuyển tiếp hiển thị/trợ năng ổn định trước khi chụp. Cách này không làm ứng dụng chậm thêm.

Lần chạy instrumentation trực tiếp cuối cùng để chụp ảnh cũng đạt cả 5 bài kiểm thử sau khi tắt hiệu ứng chuyển động trên trình giả lập tạm. Toàn bộ 16 ảnh PNG đã được cập nhật. Trình giả lập tạm sau đó đã được dừng.
