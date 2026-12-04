# Zayvrix Android Cloud Client 0.8.0

This APK is an Android-only remote client. It does not run an emulator locally and has no Windows Host or AndroidBox dependency.

## What is in this build
- Native Android interface for a Cloud Phone account.
- HTTPS-only Cloud API configuration and bearer access token storage in app-private preferences.
- List, create, start, stop, delete Android VM requests.
- Per-VM status and metrics requests.
- Remote console opens in an embedded WebView, on the same HTTPS Cloud origin.

## What is not included
- No bundled Android operating system image.
- No local QEMU/TCG runtime on the phone.
- No hosted Cloud server, user account service, or running Android VM.
- The APK cannot create VMs until a compatible Zayvrix Cloud API is deployed and provides an access token.

## Cloud API
See [CLOUD_API.md](CLOUD_API.md) for the required API contract. The future service must run on a Linux virtualization host with working KVM and QEMU. It must expose HTTPS and issue access tokens. A normal serverless web host cannot run persistent KVM virtual machines.

## Connect
Open **Cloud ⚙** in the app and enter:
1. The HTTPS base URL of the Zayvrix Cloud API.
2. An access token issued by that Cloud service.

Do not paste passwords or share access tokens. The app uses HTTPS and rejects non-HTTPS server addresses.
