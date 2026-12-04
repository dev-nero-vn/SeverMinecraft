# TIDEUS VM BOX

An original Android cloud-phone manager interface inspired by common cloud-phone workflows. It does not use UGPhone or Redfinger branding or assets.

## UI 0.4.0

- Cloud-phone dashboard with multiple independent VM configuration cards.
- Tap a device preview or its open button to enter a dedicated remote-control room.
- Create up to 20 VM configuration drafts in one batch.
- Per-VM CPU, RAM (2–32 GB), remote disk (16–512 GB), Android version, virtual network profile and 24/7 preference.
- Per-device actions: rename, duplicate, delete configuration, view details and change VM network profile.
- Remote-control toolbar layout: Home, Back, Recent, Rotate, Keyboard, Screenshot, Clipboard, Upload, Fullscreen, Reconnect, VM Settings and More.
- Stream quality preference: Auto, 240p, 360p, 480p, 720p and 1080p.
- Simple / Professional control layout preference.
- Client network type and approximate downstream link capacity display.
- Cloud storage and backend configuration screens.

## Important implementation status

This is the **Android client UI foundation**, not a deployed cloud-phone service. VM cards are local configuration drafts labelled as waiting for Cloud Host. The remote screen is a preview placeholder; remote control commands, live video, actual resource provisioning and 24/7 execution are not active until the Cloud Host, control API, VM workers and streaming channel are deployed.

The VM's own virtual NIC/internet bandwidth and the phone's network path used for remote video/control are separate:
- VM NIC bandwidth affects downloads and network activity inside that Android VM.
- Phone-to-cloud route, latency, jitter, server uplink and video encoding affect remote-control responsiveness and stream quality.

Selecting Auto/240p–1080p currently saves a client preference. It will control real stream bitrate/resolution only after a streaming backend is connected.

Cloud CPU, RAM, disk, outbound bandwidth, relay and persistent 24/7 runtime can incur charges. Provisioning must require clear confirmation and quotas. The app still uses a small amount of local storage/cache and uses internet data while streaming.

## Build APK

GitHub Actions workflow: `.github/workflows/build-tideus-vm-box.yml`

The workflow runs `gradle assembleDebug` and uploads:
`app/build/outputs/apk/debug/app-debug.apk`

## Project layout

- `app/` Android native Java application
- `ARCHITECTURE.md` cloud architecture and planned API contract
- `.github/workflows/build-tideus-vm-box.yml` automated debug APK build
