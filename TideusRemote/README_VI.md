# Tideus Remote — bộ mã nguồn Android

**Mục tiêu:** điện thoại A (Host) chia sẻ màn hình; điện thoại B (Viewer) xem và gửi thao tác chạm sang A. Thiết kế hướng tới Android 8.1 trở lên.

> Đây là prototype, chưa phải APK đã biên dịch và chưa được kiểm thử trên Vivo 1718.

## Thành phần dự kiến

- `HostApp/`: ứng dụng trên máy cần chia sẻ màn hình.
- `ViewerApp/`: ứng dụng trên máy xem/điều khiển.
- `server/`: signaling server ghép Host và Viewer bằng mã phòng.

## Giới hạn quan trọng

Ứng dụng Android thông thường không thể tự tắt hẳn màn hình vật lý trong khi vẫn capture như `scrcpy --turn-screen-off`. Host phải được chủ máy cho phép chia sẻ màn hình qua hộp thoại Android. Điều khiển chạm cần chủ máy tự bật AccessibilityService. Không có chức năng truy cập ẩn hoặc vượt qua các hộp thoại cấp quyền.

## Kết nối khác mạng

Signaling server cần được triển khai trên máy chủ công khai, có TLS/WSS. Để kết nối ổn định qua NAT hoặc mạng di động, cần cấu hình TURN server. Chỉ có Internet ở hai thiết bị chưa đủ nếu thiếu signaling và TURN phù hợp.

## Biên dịch và kiểm thử

Mở riêng hai project Android bằng Android Studio, dùng JDK 17 và Android SDK theo cấu hình Gradle. Sau khi tải dependency, build APK debug cho từng project. Cần kiểm thử thực tế trên Android 8.1 và các thiết bị mục tiêu trước khi phát hành.

## Trạng thái

- Đã tạo bộ ZIP mã nguồn trong cuộc trò chuyện.
- Có khung Host, Viewer, WebRTC và signaling server.
- Chưa xác nhận build APK thành công.
- Chưa triển khai server công khai/TURN.
- Chưa có chức năng tắt hẳn màn hình như scrcpy.

Tải gói ZIP gốc từ tệp đính kèm trong cuộc trò chuyện ChatGPT; thư mục GitHub này hiện là trang thông tin dự án, chưa chứa toàn bộ mã nguồn.


## Cách kích hoạt build APK trên GitHub Actions

Bản ZIP nguồn gốc cần được tải lên cùng nhánh `tideus-remote` tại đúng đường dẫn:

`TideusRemote/source.zip`

ZIP phải giữ thư mục gốc `TideusRemote/` bên trong như gói được tạo trong cuộc trò chuyện. Sau khi commit tệp đó, workflow `Build Tideus Remote APKs` sẽ tự chạy; hai APK debug được xuất thành artifact tên `TideusRemote-Android-APKs`. Chưa có APK nào được build ở thời điểm cập nhật tài liệu này.
