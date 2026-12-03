#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")"

if ! command -v python3 >/dev/null 2>&1; then
  echo "Thiếu Python 3. Hãy chạy bash scripts/setup-host.sh"
  exit 1
fi

if [[ ! -d .venv ]]; then
  python3 -m venv .venv
fi

.venv/bin/python -m pip install --disable-pip-version-check -r requirements.txt
echo
echo "TIDEUS LINUX đang chạy tại http://127.0.0.1:8787"
echo "Chỉ cho phép truy cập từ Linux host cục bộ."
echo "Nhấn Ctrl+C để tắt dashboard."
exec .venv/bin/uvicorn backend.main:app --host 127.0.0.1 --port 8787
