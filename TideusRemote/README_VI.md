# Tideus Remote 1.0.6

Hai ứng dụng Android:
- **Tideus Remote Host** — cài trên điện thoại được điều khiển (Android 8.1/API 27+).
- **Tideus Remote Controller** — cài trên điện thoại điều khiển (Android 8.1/API 27+).

## Ghép thiết bị
1. Signaling server đã được triển khai trên Render tại `https://tideus-remote-signaling.onrender.com` (WebSocket dùng `wss://tideus-remote-signaling.onrender.com`). Endpoint `/health` trả `ok: true`.
2. Host tạo ID và Token ngẫu nhiên, lưu tại thiết bị và hiển thị để sao chép. **Giữ kín cả hai**: ID hoặc Token đều có thể dùng để gửi yêu cầu ghép thiết bị.
3. Controller nhập **một trong hai** (ID hoặc Token) một lần. Ứng dụng lưu thông tin ghép trên máy và tự dùng lại ở những lần mở sau.
4. Host cần bật chia sẻ màn hình, cho phép Trợ năng và giữ dịch vụ nền hoạt động.
5. Chạm/kéo trong màn hình truyền trực tiếp; các nút Back/Home/Recent, bàn phím văn bản, âm lượng và nguồn gửi lệnh tới Host. Controller có chế độ toàn màn hình với thanh điều khiển dọc bên trái (Back/Home/Recent) và nút Khôi phục để trở về bố cục ban đầu.

## Điều khiển nguồn và âm thanh
- Âm lượng tăng/giảm/tắt tiếng điều chỉnh luồng âm thanh media trên Host.
- **Nguồn** mở menu nguồn Android; **Tắt màn hình** dùng quyền Quản trị thiết bị để khóa màn hình; **Đánh thức** gửi yêu cầu đánh thức màn hình trong thời gian ngắn.
- Android thông thường không cho ứng dụng bên thứ ba bật điện thoại đã tắt nguồn hoàn toàn hoặc tắt nguồn hoàn toàn từ xa. Khóa màn hình cũng có thể làm thay đổi nội dung MediaProjection trên một số thiết bị.

## Chạy nền và giới hạn nền tảng
- Host dùng foreground service kèm thông báo thường trực và partial WakeLock; vuốt giao diện Host khỏi màn hình đa nhiệm không chủ động dừng dịch vụ.
- Android vẫn có thể dừng tiến trình khi người dùng buộc dừng, khởi động lại máy, thu hồi quyền chia sẻ màn hình, hoặc hệ thống/nhà sản xuất giới hạn nền. Sau khi khởi động lại điện thoại, người dùng phải mở Host và cấp lại quyền chia sẻ màn hình.
- Host phải đang online để Controller kết nối. Máy chủ signaling giữ trạng thái thiết bị online trong bộ nhớ; khi máy chủ khởi động lại, Host cần kết nối đăng ký lại.
- WebRTC hiện chỉ dùng STUN công khai, chưa cấu hình TURN. Một số mạng NAT nghiêm ngặt, mạng doanh nghiệp hoặc nhà mạng có CGNAT có thể không kết nối được; vì vậy chưa thể cam kết hoạt động trên mọi mạng Internet. Cần cấu hình dịch vụ TURN đáng tin cậy và kiểm thử thiết bị thật để hoàn thiện phần này.
- Cả hai ứng dụng dùng URL máy chủ đặt trong `SIGNALING_URL` ở hai module Android.

## Build
GitHub Actions workflow `.github/workflows/tideus-remote-apk.yml` tạo hai APK debug trong artifact `TideusRemote-Android-APKs`. Bản 1.0.6 giữ Host trong foreground service độc lập với giao diện, phát hiện dịch vụ đã chạy để không yêu cầu bật lại/chấp thuận chia sẻ màn hình lần nữa, giữ CPU hoạt động trong thời gian Host bật và thêm yêu cầu miễn tối ưu pin. Việc chạy liên tục vẫn phụ thuộc Android/Vivo không buộc dừng ứng dụng; sau khi thiết bị khởi động lại hoặc thu hồi MediaProjection, chủ máy phải cấp quyền lại. Bản 1.0.6 bổ sung chế độ toàn màn hình Controller và thanh điều khiển bên trái; versionCode được tăng để cài cập nhật. Build thành công xác nhận biên dịch; cần kiểm tra trên điện thoại Android thật để xác nhận truyền màn hình, chạm/vuốt và quyền Trợ năng trên Vivo 1718 và Galaxy A07.