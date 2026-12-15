# TIDEUS Virtual Engine

**TIDEUS** is a Windows PC monitor/controller with an Android companion. It is designed for a PC and phone you own.

## Download builds
When GitHub Actions completes successfully, open the **Actions** tab and download these workflow artifacts:
- `TIDEUS-Windows-EXE` — Windows executable
- `TIDEUS-Android-APK` — Android debug APK
- `TIDEUS-Source` — source archive

The workflow verifies the source archive checksum, runs the Windows Python tests, builds and smoke-tests the EXE, then builds and lints the Android APK.

## Features
- Monitor CPU utilization, physical cores/threads, current frequency, physical RAM and Windows pagefile.
- Report firmware virtualization state.
- Monitor BlueStacks process state and best-effort NVIDIA GPU utilization, VRAM and temperature when `nvidia-smi` is installed.
- Detect display refresh rates and request 240 Hz only if Windows reports the mode at the current resolution.
- Pair Android with Windows using an expiring one-time code and HTTPS. The PC stores token hashes; Android encrypts its token with Android Keystore.
- Use Tailscale private networking for same-Wi-Fi and cross-network connections without opening a public router port.
- Remotely launch/stop BlueStacks, apply a bounded host CPU-affinity profile, and request supported 240 Hz mode.

## Install / connect
1. Install Tailscale on the Windows PC and Android phone; sign both into the same private tailnet.
2. On Windows, create a TLS certificate for the PC's Tailscale MagicDNS name with `tailscale cert YOUR-PC-NAME.YOUR-TAILNET.ts.net`.
3. Put the generated certificate and key in `windows/certs/device.crt` and `windows/certs/device.key` in the extracted source before running the PC app, or set `TIDEUS_CERT` and `TIDEUS_KEY`.
4. Run `windows/run_windows.bat` (Python 3.11+ required). For the EXE, use the GitHub Actions artifact.
5. Run `windows/allow_tailscale_firewall.ps1` as Administrator to allow port 8765 only from Tailscale IPv4 addresses.
6. Open TIDEUS PC and copy its HTTPS address and pairing code into TIDEUS Mobile. Pair once; the phone stores its credential securely.

Never port-forward port 8765 or expose the management API directly to the public internet. Keep Windows Firewall enabled.

## Build locally
Windows:
```powershell
cd windows
py -m pip install -r requirements.txt pytest httpx pyinstaller
py -m pytest -q
py -m PyInstaller --clean --onefile --windowed --name TideusVirtualEngine --collect-submodules fastapi --collect-submodules uvicorn --collect-submodules pydantic tideus_pc.py
```

Android: open `android/` in Android Studio, sync Gradle, then build the debug APK. The CI uses Gradle 8.9, Android Gradle Plugin 8.7.3, JDK 17 and Android SDK 35.

## Hardware facts
- The 8 GB guest RAM value is a target/profile; it does not create physical RAM. Configure actual guest RAM and CPU in BlueStacks' supported Performance settings.
- Windows pagefile is disk-backed virtual memory and is much slower than physical RAM.
- CPU affinity changes which host logical processors BlueStacks may use; it does not create CPU threads or change guest vCPU settings.
- A 240 Hz request cannot make a monitor support a mode it does not advertise. Game FPS depends on the game, BlueStacks, GPU and monitor.

## Recovery
The previous Tirror project was retained on branch `archive/tirror-before-tideus` before replacing the default branch.
