# Zayvrix Node Server 0.9.0

A lightweight Android 8-compatible local network server app intended for the Vivo 1718 (Android 8.1 / SDK 27).

## What this app does
- Runs a small HTTP API and dashboard on port 8765.
- Starts as an Android foreground service with an ongoing notification.
- Acquires a partial CPU wake lock and Wi-Fi lock while the service is running.
- Registers a boot receiver to request service restart after Android restarts.
- Reports device model, Android version, RAM, storage, battery level/temperature, LAN addresses and whether `/dev/kvm` exists.
- Provides PIN pairing and a persistent bearer token for local API requests.

## Important limitations
- This is a LAN Node/API host, **not an Android virtual machine host**.
- It does not bundle QEMU and does not create additional Android instances.
- The stock Vivo 1718 is a Snapdragon 450 / ARM64 phone with 4 GB RAM class hardware; the published device record identifies it as Vivo V7 codename 1718 and Android 8.1. See [device record](https://devcheck.app/devices/vivo/1718).
- No root/KVM has been confirmed on this phone. The app checks whether `/dev/kvm` exists but does not attempt to bypass Android security or root the device.
- TCG software emulation of a second Android system would be extremely slow and could overheat or destabilize this phone. The cooling fan does not add CPU/RAM or hardware virtualization support.
- A phone server is reachable by other devices on the same LAN. It is not automatically reachable from the public Internet or mobile carrier networks.

## Install through ADB
This project can be installed on the Vivo even when its display is broken, as long as ADB is already authorized.

1. Install the APK with `adb install -r Zayvrix-Vivo-Node-Server-0.9.0.apk`.
2. Launch the app once with `adb shell monkey -p com.tideus.vmbox 1`. The app starts the Node service immediately.
3. Read the connection address and pairing PIN with `adb logcat -s ZayvrixNode:I`.
4. From another device on the same trusted Wi-Fi, open `http://VIVO-LAN-IP:8765` and enter the PIN.
5. The browser stores a bearer token after pairing and can display the Node status and device metrics.

The service requests restart after boot. Open the app once after installation to enable the boot receiver. Android/OEM power management can still stop services, so 24/7 availability is not guaranteed. Android 8 background restrictions make a foreground service and persistent notification necessary for a long-running visible service; see [Android background execution limits](https://developer.android.com/about/versions/oreo/background).

## API
- `GET /api/v1/health` public basic health and LAN addresses.
- `POST /api/v1/pair` JSON body `{"pin":"123456"}`, returns a bearer token.
- `GET /api/v1/status` bearer-authenticated device facts.
- `GET /api/v1/metrics` bearer-authenticated RAM/storage/battery metrics.
- `POST /api/v1/server/stop` bearer-authenticated stop request.

Do not expose port 8765 directly to the public Internet. Use only on a trusted local network. The HTTP connection is not encrypted; do not send passwords or sensitive data through it.

## Battery and cooling
Use a stable charger and place the phone on a hard, ventilated surface. A fan can improve airflow but cannot guarantee safe temperatures. Do not leave it running unattended if the battery is swollen, damaged, unusually hot, or the phone smells or behaves abnormally.
