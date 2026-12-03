#!/usr/bin/env bash
set -Eeuo pipefail

if [[ "${EUID}" -eq 0 ]]; then
  echo "Chạy script bằng tài khoản thường, không dùng sudo trước toàn bộ lệnh."
  echo "Script sẽ tự gọi sudo tại những bước cần quyền quản trị."
  exit 1
fi

if ! command -v apt-get >/dev/null 2>&1; then
  echo "Hiện chỉ hỗ trợ host Ubuntu/Debian dùng apt."
  exit 1
fi

echo "== TIDEUS LINUX · Thiết lập host một lần =="
echo "Cài Docker, ADB, scrcpy, Python và công cụ kernel..."
sudo apt-get update
sudo apt-get install -y docker.io adb scrcpy python3 python3-venv python3-pip kmod
sudo systemctl enable --now docker

NEED_RELOGIN=0
if ! id -nG "$USER" | tr ' ' '\n' | grep -qx docker; then
  echo "Thêm $USER vào nhóm docker để app có thể quản lý container."
  echo "Lưu ý: nhóm docker có quyền tương đương quyền quản trị root trên host."
  sudo usermod -aG docker "$USER"
  NEED_RELOGIN=1
fi

INSTANCE_LIMIT=6
DEVICES=""
for n in $(seq 1 "$INSTANCE_LIMIT"); do
  for kind in binder hwbinder vndbinder; do
    [[ -n "$DEVICES" ]] && DEVICES+=","
    DEVICES+="$kind$n"
  done
done

echo "Cấu hình 18 binder device có đúng vai trò (tối đa 6 máy, 3 device/máy)..."
printf 'binder_linux\n' | sudo tee /etc/modules-load.d/tideus-redroid.conf >/dev/null
printf 'options binder_linux devices=%s\n' "$DEVICES" | sudo tee /etc/modprobe.d/tideus-redroid.conf >/dev/null

NEED_REBOOT=0
if [[ -d /sys/module/binder_linux ]]; then
  CURRENT="$(cat /sys/module/binder_linux/parameters/devices 2>/dev/null || true)"
  if [[ "$CURRENT" != "$DEVICES" ]]; then
    echo
    echo "Binder đang được nạp với cấu hình khác: ${CURRENT:-không đọc được}."
    echo "Không tự ý gỡ module đang dùng vì có thể làm hỏng Android container hiện tại."
    echo "Đã lưu cấu hình mới. Khởi động lại Linux rồi chạy lại script."
    NEED_REBOOT=1
  fi
else
  if ! sudo modprobe binder_linux "devices=${DEVICES}"; then
    echo
    echo "Không nạp được binder_linux."
    echo "Kernel hiện tại có thể thiếu CONFIG_ANDROID_BINDER_IPC hoặc module tương ứng."
    echo "Hãy cài đúng gói kernel modules cho kernel hiện tại hoặc dùng kernel có Binder hỗ trợ."
    exit 1
  fi
fi

MISSING=()
for n in $(seq 1 "$INSTANCE_LIMIT"); do
  for kind in binder hwbinder vndbinder; do
    device="/dev/$kind$n"
    if [[ ! -e "$device" ]]; then
      MISSING+=("$device")
    fi
  done
done

if (( ${#MISSING[@]} > 0 )); then
  echo
  echo "Chưa thấy đủ binder node: ${MISSING[*]}"
  echo "Cấu hình đã được lưu. Khởi động lại Linux rồi chạy lại script."
  NEED_REBOOT=1
else
  echo "Binder OK: đã thấy đủ 18 node."
fi

echo
echo "== Kết quả =="
docker --version
adb version | head -n 1
scrcpy --version | head -n 1
python3 --version

if [[ "$NEED_REBOOT" -eq 1 ]]; then
  echo
  echo "CẦN KHỞI ĐỘNG LẠI LINUX để nạp cấu hình Binder mới."
elif [[ "$NEED_RELOGIN" -eq 1 ]]; then
  echo
  echo "ĐĂNG XUẤT/ĐĂNG NHẬP LẠI để quyền nhóm docker có hiệu lực."
else
  echo
  echo "Host đã qua bước thiết lập cơ bản."
fi

echo
echo "Tiếp theo:"
STATE_DIR="${HOME}/.local/share/tideus-linux"
mkdir -p "$STATE_DIR"
chmod 700 "$STATE_DIR"
TOKEN_FILE="$STATE_DIR/api-token"
if [[ ! -s "$TOKEN_FILE" ]]; then
  python3 -c 'import secrets; print(secrets.token_urlsafe(32))' > "$TOKEN_FILE"
  chmod 600 "$TOKEN_FILE"
fi
echo
echo "MÃ GHÉP ĐÔI TIDEUS LINUX (nhập trong APK):"
cat "$TOKEN_FILE"
echo
echo "Không gửi mã này cho người lạ; không mở port 8787 ra Internet."

echo "  cd TideusLinux"
echo "  TIDEUS_BIND=0.0.0.0 bash run.sh"
echo "Mở trình duyệt Linux tại http://127.0.0.1:8787"
