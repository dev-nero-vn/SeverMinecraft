# TIDEUS LINUX — Android Instance Manager

TIDEUS LINUX is a local web dashboard for a Linux host that runs multiple independent Android containers using [redroid](https://github.com/remote-android/redroid-doc).

## The user flow

1. Run the one-time Linux host setup.
2. Start the TIDEUS LINUX dashboard.
3. Press **Tạo máy**, choose a name and Android version.
4. TIDEUS downloads the Android image and creates a dedicated container and persistent `/data` directory.
5. The new machine appears in the dashboard. When its status changes from **Đang tạo** to **Đang chạy**, tap anywhere on its card (or press **Bật & mở máy**). The Android screen opens in a real scrcpy window on the Linux desktop.

There is no manual rootfs upload, rootfs checksum prompt, or per-machine terminal setup in this flow. The Android image is fetched automatically from Docker Hub when the machine is created.

## Host support

First release target: Ubuntu or Debian on a Linux host.

Host requirements:
- ARM64 or x86_64 Linux with Binder IPC kernel support.
- Docker Engine.
- Binder Linux module configured with 18 separate binder devices for the default limit of up to 6 instances (3 devices per instance).
- Android Debug Bridge (`adb`) and `scrcpy`.
- A Wayland or X11 desktop session for the scrcpy screen window.
- Enough physical RAM and storage for the number of Android instances you intend to run.

This project does not create multiple Android machines inside an ordinary Android phone. Redroid containers run on the Linux host; the current browser UI is the local control panel for that host.

## One-time host setup

From the project directory:

```bash
bash scripts/setup-host.sh
```

The script installs host packages, enables Docker, saves the Binder module configuration and checks the expected device nodes. It may request a Linux reboot if Binder was already loaded with a different device list. It may also ask you to log out and log in again after adding your account to the Docker group.

**Security note:** membership in the Docker group grants root-equivalent control over the Linux host. Only add a trusted local account. The manager binds its web API to `127.0.0.1`, and each ADB port is published only on loopback, not on a public or LAN interface.

## Start the dashboard

```bash
bash run.sh
```

Then open this URL in a browser on the same Linux host:

```
http://127.0.0.1:8787
```

The Python virtual environment and app dependencies are created automatically the first time.

## Instance limits and data

- The initial implementation supports up to 6 instances using 18 binder device nodes.
- Each instance has an individual Docker container, binder device triplet, ADB loopback port, and persistent data directory under `~/.local/share/tideus-linux/instances/`.
- Delete removes the container and that instance's stored Android data. This is destructive and is confirmed in the UI.
- Android 14, 15 and 16 64-bit images are offered by the current UI.

## What is implemented now

- Real host status checks for Docker, Binder devices, ADB, scrcpy, display session, CPU count and available RAM.
- Persistent machine records in SQLite.
- Automatic redroid image download and Docker container creation.
- Per-instance persistent Android data, unique binder devices and local-only ADB forwarding.
- Start, stop and delete actions.
- Open the real Android screen with scrcpy after ADB reports Android boot completed.
- Responsive dark dashboard with create-machine dialog and live status refresh.

## Current limitations

- The screen opens in a native scrcpy window on the Linux desktop. It is not embedded as a live video stream inside the web page yet.
- There is no remote Android APK/controller or secure phone-to-host pairing in this first web phase.
- GPU passthrough and hardware encoding depend on the Linux kernel, graphics drivers and host hardware. The initial configuration uses redroid guest rendering for compatibility.
- The CI workflow checks Python syntax and unit tests. It cannot confirm that a particular Linux host exposes Binder devices or that Android finishes booting on that hardware.

## Development checks

```bash
python3 -m unittest discover -s tests -v
python3 -m compileall -q backend
```
