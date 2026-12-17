@echo off
setlocal
cd /d "%~dp0..\server-manager"
if not exist ".venv\Scripts\python.exe" (
  py -3.11 -m venv .venv
  if errorlevel 1 (
    echo Khong tao duoc Python 3.11 environment. Hay cai Python 3.11+ va bat Add Python to PATH.
    pause
    exit /b 1
  )
)
".venv\Scripts\python.exe" -m pip install --upgrade pip
".venv\Scripts\python.exe" -m pip install -r requirements.txt
if errorlevel 1 (
  echo Cai thu vien that bai.
  pause
  exit /b 1
)
echo.
echo Lang Xeko Server Manager dang mo tai http://127.0.0.1:8787
echo Dung may tinh nay de giu server Minecraft hoat dong.
".venv\Scripts\python.exe" -m uvicorn app:app --host 0.0.0.0 --port 8787
pause
