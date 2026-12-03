# TIDEUS LINUX Android companion

The APK is the Android-side controller for a TIDEUS LINUX host running Redroid containers.

## Build
The GitHub Actions workflow `.github/workflows/tideus-linux-android.yml` builds:
`app/build/outputs/apk/debug/app-debug.apk`

## Connect
1. Prepare the Linux host in `../TideusLinux` using `bash scripts/setup-host.sh`.
2. Start the backend with `TIDEUS_BIND=0.0.0.0 bash run.sh`.
3. Copy the Linux host's LAN IP address and the pairing token printed by the host setup.
4. Install the APK, enter `http://LINUX-HOST-IP:8787` and the pairing token.
5. The Android app loads the live management dashboard from the Linux host.

The API requires the host-generated pairing token for all non-loopback clients. ADB ports stay bound to loopback on the Linux host. Do not expose port 8787 or Docker to the public Internet.

This APK currently displays the real host dashboard and can manage instances. The actual Android display opens in a scrcpy window on the Linux host; in-app video streaming and touch forwarding are a separate feature and are not claimed by this build.
