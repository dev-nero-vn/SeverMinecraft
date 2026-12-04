# Zayvrix Android Cloud Client 0.9.0

Android-only thin client for managing Android Box instances hosted on Cloud Linux.

## What this build provides
- Native Android UI for Cloud Phone accounts and VM list/create/start/stop/delete.
- Per-VM CPU, RAM, virtual disk size and metrics display.
- Cloud disk indicator: one persistent QCOW2 volume per VM, stored on the Cloud host.
- Cloud File Vault screen with account quota usage and file listing.
- Upload from Android's document picker using a bounded 64 KiB streaming buffer. The app does not create a complete temporary copy of the selected file.
- Delete uploaded files from the Cloud vault.
- HTTPS-only API configuration and bearer access token storage in app-private preferences.
- Remote console opened in an embedded WebView using a short-lived HTTPS console ticket.

## Storage model
- The Android guest OS, apps and guest data live on a separate Cloud QCOW2 disk for each VM. They do not become part of the Zayvrix APK or the handset app's private storage.
- Uploaded files are streamed from the document provider to the Cloud API and then stored in the user's Cloud volume/object store.
- Cloud disk capacity and uploaded files count against the Cloud account's storage quota, not the app's installed size.
- The Zayvrix app still has its own install/cache footprint and video streaming still uses network data. This is not zero storage or zero data usage on the handset.

## Required Cloud API
See [CLOUD_API.md](CLOUD_API.md) for the v1.1 contract, including:
- `GET /api/v1/storage/usage`
- `GET /api/v1/storage/files`
- Streaming `POST /api/v1/storage/files?filename=...`
- `DELETE /api/v1/storage/files/{fileId}`
- Separate QCOW2 disk persistence for each VM

## What is not included
- No Android operating system image is bundled in the APK.
- No local QEMU/TCG runtime runs on the phone.
- No Cloud Linux service, VM worker, object store, account service or live Android guest is bundled or automatically provisioned by this client.
- The API contract and UI are ready for integration, but a compatible backend must be deployed before file uploads or VM provisioning work.

## Build
GitHub Actions workflow: `.github/workflows/tideus-vm-box-android.yml`
Artifact: `Zayvrix-Android-Cloud-APK`

Build command:
```bash
cd TideusVMBoxAndroid
gradle --no-daemon assembleDebug
```
