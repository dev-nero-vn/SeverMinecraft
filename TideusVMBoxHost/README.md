# Zayvrix Host 0.5.0

Zayvrix uses the upstream AndroidBox Android Emulator runtime. This package is a separate self-hosted control plane; it does not replace or modify AndroidBox.

## What it does
- Reads and creates AndroidBox instances (up to AndroidBox's 16 instance slots).
- Starts and stops real Android Emulator processes on the host PC.
- Uses AndroidBox's gRPC screenshot stream and input bridge for live screen and touch control.
- Displays ping and RX/TX throughput sampled from inside each Android VM.
- Keeps each VM's Android image and app data on the host PC, not the controlling phone.
- Optional autostart for selected VMs when the Host starts.

## Requirements
- Windows 10/11 64-bit or a supported Linux x86_64 host.
- AndroidBox installed, opened once, and its Android system image downloaded.
- CPU virtualization enabled, current GPU drivers, enough host RAM and storage.
- Python 3.12 and Git.
- Phone and Host on the same trusted network for first connection. For remote access, use a private overlay network such as Tailscale. Do not expose port 8765 directly to the public Internet.

## Windows install
1. Install AndroidBox from https://github.com/Wolklaw/Androidbox/releases/latest and open it once.
2. In AndroidBox choose Download and install and finish downloading the Android image.
3. Extract this package to a folder on the PC.
4. Run install-host.ps1 from PowerShell:
   powershell -ExecutionPolicy Bypass -File .\install-host.ps1
5. Run start-host.ps1. Keep the console open. It prints a six-digit pairing code and the Host LAN address.
6. On the PC dashboard, click **Liên kết điện thoại** to show a QR code. Scan it with the phone camera and open it with Zayvrix; the APK fills in the Host address and pairs automatically. Manual fallback: enter `http://HOST-IP:8765` in Host settings and type the six-digit PIN printed in the Host console.

## Optional: start Host on Windows login\nRun install-autostart.ps1 once. This registers the Host to start when your Windows user signs in. Run uninstall-autostart.ps1 to remove it. Windows and the PC must remain awake; autostart does not prevent Windows sleep.\n\n## Linux
Install AndroidBox and its prerequisites from the upstream project first. Create a Python 3.12 virtual environment, install both requirements.txt files, set TIDEUS_ANDROIDBOX_SOURCE to the AndroidBox checkout, then run:
uvicorn app:app --host 0.0.0.0 --port 8765

## Important
- The Host PC must remain powered on and awake for VMs to run. This is self-hosted, not an always-on commercial cloud.
- AndroidBox is MIT licensed. Its source is downloaded separately by the setup script; preserve its upstream LICENSE and notices.
- AndroidBox supports up to 16 VM slots. Each instance needs real host CPU, RAM, disk and GPU resources.
- Audio streaming and remote file browsing are not included in this MVP.
- Only pair over trusted Wi-Fi or a private VPN. When Windows Firewall asks, allow Python on Private networks only. The server has a one-time PIN plus a persistent random bearer token. HTTPS termination is not built in.
