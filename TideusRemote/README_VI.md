# Tideus Remote

Ứng dụng điều khiển điện thoại Android theo kiểu remote desktop/máy ảo: Host chia sẻ màn hình đang chạy, Viewer hiển thị màn hình trong khung lớn và chuyển thao tác chạm sang Host.

## Hai ứng dụng
- `HostApp`: cài trên điện thoại cần chia sẻ màn hình (Android 8.1/API 27+).
- `ViewerApp`: cài trên điện thoại điều khiển (Android 8.1/API 27+).
- `server`: signaling WebSocket để ghép Host/Viewer bằng mã phòng.

## Cách dùng
1. Triển khai `TideusRemote/server` lên máy chủ có HTTPS/WSS. Có thể dùng `render.yaml` làm cấu hình khởi tạo Render.
2. Mở Host, nhập địa chỉ `wss://...`, bật tùy chọn cho phép điều khiển, bấm Bắt đầu và chấp thuận hộp thoại chia sẻ màn hình Android.
3. Host hiển thị mã phòng 6 số.
4. Mở Viewer, nhập cùng địa chỉ WSS và mã phòng, bấm Kết nối.
5. Chạm/kéo trực tiếp trong khung màn hình; nút Quay lại/Home/Ứng dụng gần đây gửi lệnh hệ thống qua AccessibilityService.
6. Trên Host, chủ thiết bị phải tự bật dịch vụ Trợ năng Tideus Remote trước khi cho phép điều khiển. Tắt chia sẻ từ thông báo hoặc trong ứng dụng khi xong.

## Giới hạn
- Đây là prototype: phải build và kiểm thử trên thiết bị thật trước khi dùng.
- WebRTC hiện cấu hình STUN công khai; một số mạng di động/NAT nghiêm ngặt cần TURN riêng để kết nối ổn định.
- Android 8.1 không cho ứng dụng thông thường tắt hoàn toàn màn hình vật lý mà vẫn đảm bảo MediaProjection tiếp tục cung cấp khung hình như scrcpy. Host phải giữ phiên chia sẻ có thông báo; không có tính năng chạy ẩn hoặc bỏ qua xác nhận.
- Chủ máy Host phải đồng ý chia sẻ màn hình; quyền điều khiển cần bật thủ công trong Trợ năng.
- Chế độ chạm hỗ trợ tap, long-press, swipe và nút điều hướng hệ thống cơ bản; chưa giả lập bàn phím, đa điểm hoặc mọi thao tác phần cứng.

## Build
GitHub Actions build hai APK debug độc lập, sau đó đính kèm vào artifact `TideusRemote-Android-APKs`.
