# Lang Xeko Server Manager

Bộ quản lý máy chủ Minecraft tự host tại nhà. Máy tính Windows chạy server Minecraft; trang web quản trị mở trên LAN/Wi-Fi; APK Android là ứng dụng điều khiển để mở cùng trang quản trị trên điện thoại.

## Có gì trong bản đầu

- Paper (plugin) hoặc Fabric (mod phía server), tải tự động từ nguồn dự án chính thức.
- Geyser + Floodgate để Java và Bedrock cùng vào một server.
- Kho tìm kiếm/cài plugin hoặc mod từ Modrinth; tải lên và gỡ tệp JAR.
- Bảng điều khiển web responsive: trạng thái, IP, cổng, console/log, cấu hình, sao lưu ZIP.
- Địa chỉ LAN tự phát hiện: Java mặc định TCP 25565; Bedrock mặc định TCP/UDP 19132.
- Xác thực mật khẩu quản trị, hash PBKDF2, token phiên; script cho Windows Firewall và tự chạy khi đăng nhập Windows.
- APK Android để mở và lưu địa chỉ trang quản trị của host.

## Cấu trúc chạy

**Host Windows**: chạy windows/run_windows.bat. Đây là máy chạy tiến trình Java của Minecraft và cần được bật trong lúc chơi.

**Trang web quản trị**: mở http://IP-MAY-HOST:8787 từ trình duyệt bất kỳ cùng Wi-Fi.

**Android APK**: cài APK, nhập URL trang quản trị ở cùng Wi-Fi, sau đó đăng nhập bằng mật khẩu xuất hiện trong cửa sổ host lần chạy đầu tiên.

## Cài và chạy trên Windows 10/11

1. Cài Java 25 trở lên (64-bit) để chạy bản Minecraft mới nhất; với Minecraft 1.20–1.21.11 cần Java 21, Minecraft 1.17–1.19 cần Java 17. Cài Python 3.11 trở lên.
2. Giải nén gói LangXeko-Windows-Host vào một thư mục riêng.
3. Chạy windows/run_windows.bat. Lần đầu sẽ tự tạo môi trường Python và cài thư viện.
4. Lưu mật khẩu quản trị được in trong cửa sổ console.
5. Mở http://127.0.0.1:8787 trên host hoặc http://IP-LAN:8787 trên điện thoại cùng Wi-Fi.
6. Trong Tổng quan, chọn Paper hoặc Fabric, phiên bản Minecraft rồi bấm cài server.
7. Đọc Minecraft EULA, đánh dấu xác nhận, rồi mới bấm Khởi động.
8. Bấm Cài Geyser + Floodgate. Khởi động server một lần để Geyser sinh config, bấm Áp dụng cấu hình Bedrock, rồi restart.

Chạy windows/allow_lan_firewall.ps1 bằng PowerShell Run as Administrator nếu Windows Firewall chưa cho phép kết nối. Script chỉ mở cổng Minecraft và giới hạn trang quản trị vào LocalSubnet trên hồ sơ Private.

Để tự mở trình quản lý khi đăng nhập Windows, chạy windows/install_autostart.ps1. Tùy chọn tự mở server nằm trong Cấu hình của trang quản trị.

## Kết nối trong mạng nhà

| Phiên bản | Địa chỉ | Cổng | Giao thức |
|---|---|---:|---|
| Java | IP-LAN-của-host | 25565 | TCP |
| Bedrock (điện thoại) | IP-LAN-của-host | 19132 | UDP và TCP |
| Trang quản trị | http://IP-LAN-của-host:8787 | 8787 | HTTP trong LAN |

Ví dụ: nếu trang quản trị hiển thị IP 192.168.1.20, Java nhập 192.168.1.20:25565, Bedrock nhập IP 192.168.1.20, cổng 19132.

Các địa chỉ này dùng trong cùng mạng LAN/Wi-Fi. Người chơi ở mạng khác không tự vào được; cần cấu hình mạng riêng hoặc dịch vụ tunnel hỗ trợ UDP. Không chuyển tiếp cổng 8787 của trang quản trị ra Internet.

## Paper, Fabric và khả năng chơi chung

- Paper + Geyser + Floodgate là cấu hình mặc định nên chọn nếu ưu tiên Java + Bedrock và plugin.
- Fabric mở thư mục mods và cho cài mod server-side. Mod bắt buộc cài ở client Java không tự được cài cho Bedrock.
- Geyser chuyển đổi giao thức, không biến toàn bộ mod Java thành addon Bedrock. Mod thêm block, item, giao diện hoặc cơ chế client-side có thể không tương thích với Bedrock.
- Không có giới hạn người chơi nhỏ do ứng dụng ép đặt; max-players có thể chỉnh cao. Số người chơi thực tế vẫn phụ thuộc CPU, RAM, ổ đĩa và đường truyền của host.

## Bảo mật và dữ liệu

- Đổi mật khẩu mặc định ở tab Cấu hình.
- Không chia sẻ mật khẩu quản trị. Không cài JAR không rõ nguồn.
- Dữ liệu server, thế giới, plugin/mod và backup nằm trong server-manager/data/.
- Không mở trang quản trị ra Internet và không tắt Windows Firewall.
- Backup nên thực hiện khi server đã dừng.

## Build

GitHub Actions tự kiểm tra backend Python và build APK Android. Tải APK từ tab Actions → Build Lang Xeko → Artifacts → LangXeko-Android-APK; gói host Windows nằm trong artifact LangXeko-Windows-Host.
