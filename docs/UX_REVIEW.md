# PantryMate: kiểm thử trải nghiệm và đề xuất bổ sung

Kiểm tra trên emulator Android đang đăng nhập, với dữ liệu bếp có sẵn, giao diện tiếng Việt. Đây là một lượt kiểm thử trải nghiệm có giới hạn, không phải xác nhận toàn bộ ứng dụng đã đạt kiểm thử.

Không thêm, sửa hay xóa dữ liệu Firebase; không gọi Gemini. Đã thử Light → Dark → Light và khôi phục bộ lọc kho về Mọi người. Các thay đổi code có trước lượt kiểm thử được giữ nguyên.

## Những gì đã thử trực tiếp

| Luồng | Kết quả quan sát |
| --- | --- |
| Mở app và danh sách bếp | Khôi phục được phiên đăng nhập và tải danh sách bếp. |
| Vào bếp, xem Home | Hiện tên bếp, lời chào, số nguyên liệu và số sắp hết hạn. |
| Kho thực phẩm | Hiện nguyên liệu, đơn vị, vị trí, quyền sở hữu và hạn dùng. |
| Lọc Đồ người khác rồi quay về Mọi người | Danh sách thay đổi và trở về đúng trạng thái trong lần thử. Khi trống có thông báo nhưng không có nút xóa bộ lọc. |
| Thêm nguyên liệu, lưu khi chưa nhập tên/hạn dùng | Báo lỗi bắt buộc tại đúng trường. Sau đó hủy form, không tạo nguyên liệu. |
| Shopping trống | Hiện trạng thái trống và mở được form thêm món. Hủy form không tạo món. |
| Công thức đã lưu | Mở được danh sách và chi tiết công thức cũ mà không gọi AI. |
| Chi tiết công thức | Đọc được nguyên liệu, lượng có sẵn và các bước nấu; cần cuộn nhiều. |
| Lịch sử bếp | Mở được màn và trạng thái chưa có lịch sử. Chưa kiểm tra phát sinh bản ghi mới. |
| Settings và Dark mode | Mở được Settings; đổi sang Tối và về Sáng, nhãn và màu thay đổi. Chưa kiểm tra mọi màn ở chế độ tối. |

Chưa kiểm thử trong lượt này: tài khoản mới, đổi tên/mật khẩu thật, thao tác ghi/xóa, tranh chấp hai thiết bị, thông báo nền, lỗi mạng và độ ổn định của AI. Không thấy crash trong các luồng đã thực hiện, nhưng không suy rộng kết quả này sang những luồng chưa thử.

## Các bất tiện quan sát được

1. **Hai nút thêm cùng xuất hiện khi danh sách trống.** Kho sau khi lọc trống và Shopping trống đều có nút thêm trong nội dung cùng nút dấu cộng nổi. Nên chọn một thao tác chính; nếu do bộ lọc, ưu tiên nút Xóa bộ lọc.
2. **Thiếu tên bếp ở các màn làm việc.** Home có tên bếp; Kho, Shopping và Recipes chủ yếu hiện Bếp chung. Với người tham gia nhiều bếp, nên luôn cho biết bếp đang thao tác.
3. **Tab công thức đã lưu nằm dưới khối tạo công thức.** Khi chuyển tab, khối tạo công thức biến mất làm vị trí tab nhảy lên. Nên đặt hai tab cố định ở đầu phần nội dung.
4. **Chi tiết món cần cuộn nhiều trước khi tới cách nấu và thao tác.** Thẻ nguyên liệu và ảnh minh họa mặc định chiếm nhiều chỗ. Nên thu gọn nguyên liệu, cho phép nhảy tới Cách nấu, và giữ các thao tác chính dễ tiếp cận.
5. **Home vẫn có khu vực tiến độ khi Shopping là 0/0.** Không phải lỗi tính toán được xác nhận; về trải nghiệm, có thể thay bằng lời mời thêm món hoặc ẩn thanh tiến độ khi chưa có danh sách.

## Danh sách đề xuất theo ưu tiên

Độ lớn dưới đây là ước lượng tương đối từ code và luồng hiện tại, không phải cam kết thời gian.

| Ưu tiên | Bổ sung | Lợi ích cụ thể | Độ lớn |
| --- | --- | --- | --- |
| P1 | Xóa toàn bộ bộ lọc và chỉ giữ một nút thêm | Thoát trạng thái không tìm thấy nguyên liệu nhanh hơn; giảm nút trùng lặp. | Nhỏ |
| P1 | Luôn hiện tên bếp đang chọn | Giảm nguy cơ thêm đồ hoặc mua sắm nhầm bếp. | Nhỏ |
| P1 | Đưa Gợi ý / Công thức đã lưu lên đầu | Tìm món đã lưu nhanh, không bị nhảy bố cục khi đổi tab. | Nhỏ |
| P1 | Thêm liên tiếp và nhớ lựa chọn gần nhất | Lưu một món rồi tiếp tục nhập món khác; nhớ đơn vị/vị trí, không tự sao chép hạn dùng cũ sang món mới. | Vừa |
| P1 | Nút hạn dùng nhanh | Hôm nay, +3 ngày, +7 ngày và Chọn ngày; luôn hiển thị ngày cụ thể trước khi lưu. | Nhỏ |
| P1 | Đã nấu món này | Xem trước lượng trừ theo công thức, chỉ dùng đồ chung và đồ của mình; ưu tiên lô sắp hết hạn và kiểm tra lại toàn bộ kho trong transaction. | Vừa–lớn |
| P2 | Chế độ nấu từng bước | Chữ lớn, bước trước/sau, hiển thị tiến độ và tùy chọn giữ màn hình sáng trong lúc nấu. | Vừa |
| P2 | Tìm kiếm không phân biệt dấu và chọn sắp xếp | Ví dụ tìm ca chua khớp Cà chua; thêm sắp theo tên, hạn dùng, mới thêm. Không tự nhận hai tên khác ngôn ngữ là cùng nguyên liệu. | Vừa |
| P2 | Gợi ý món đã có khi nhập | Cho biết kho đã có món cùng tên/đơn vị để tránh thêm trùng; vẫn giữ các lô có hạn dùng hoặc chủ sở hữu khác nhau. | Vừa |
| P2 | Cảnh báo sắp hết số lượng | Người dùng đặt ngưỡng từng món, có nút thêm lượng cần mua vào Shopping; không tự quy đổi đơn vị không tương thích. | Vừa |
| P2 | Hoàn tác thao tác nhầm | Sau xóa hoặc ghi nhận dùng, có thời gian hoàn tác; phải kiểm tra phiên bản mới nhất và quyền sở hữu trước khi khôi phục. | Vừa |
| P2 | Lọc và thu gọn lịch sử | Lọc theo nguyên liệu/Shopping/thành viên, người thực hiện, khoảng ngày; xem trước–sau khi mở từng mục. | Vừa |
| P3 | Lập kế hoạch bữa ăn | Chọn món cho các ngày, cộng nhu cầu nguyên liệu và đưa phần thiếu sang Shopping, tránh cộng trùng nhu cầu. | Lớn |
| P3 | Camera nhận diện nguyên liệu | Điền sẵn form từ ảnh rồi yêu cầu kiểm tra trước khi lưu. Nên để sau khi chốt hướng AI tự host. | Lớn |

## Các điểm thấy qua rà code, chưa tái hiện bằng thao tác ghi dữ liệu

- Tìm nguyên liệu hiện dùng so sánh không phân biệt hoa/thường, chưa chuẩn hóa dấu tiếng Việt.
- Kho đang sắp theo hạn dùng; chưa có lựa chọn cách sắp xếp cho người dùng.
- Form thêm nguyên liệu mở với lượng 1, đơn vị pcs và vị trí Fridge; đây là cơ hội giảm nhập lặp, không phải lỗi dữ liệu.
- Lịch sử hiện chỉ hiển thị danh sách theo thời gian; việc tìm một thay đổi cụ thể sẽ khó hơn khi bếp dùng lâu.

## Thứ tự nên làm tiếp

1. Dọn các bất tiện nhỏ: tên bếp, vị trí tab, nút trùng và xóa bộ lọc.
2. Làm nhanh luồng nhập đồ: thêm liên tiếp, nhớ lựa chọn và hạn dùng nhanh.
3. Hoàn thiện vòng sử dụng: Đã nấu món này → xem trước → trừ kho có kiểm tra xung đột.
4. Sau đó mới thêm chế độ nấu, cảnh báo số lượng thấp và các tính năng mở rộng.

Các đề xuất này giữ nguyên đơn vị đo và định dạng giờ. Không yêu cầu thay nhà cung cấp AI hay thêm Firebase Realtime Database.
