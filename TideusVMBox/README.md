# TIDEUS VM BOX

An Android cloud-phone manager UI inspired by the multi-device management pattern used by cloud-phone apps such as UGPhone. This is an original interface and implementation, not a copy of UGPhone assets or branding.

## Included in UI Foundation 0.2.0

- Device dashboard with multiple cloud-phone cards and preview placeholders.
- Add one or batch-create up to 20 separate VM configuration drafts.
- Per-device rename, duplicate, and delete actions.
- Search and filter entry points, multi-select and group-control entry point.
- Remote screen / controller placeholder.
- Cloud storage and server setup screens.
- Persistent local draft list using Android SharedPreferences.

## Honest current status

This build is a **client UI foundation**, not a deployed cloud-phone service. VM cards represent local configuration drafts and are clearly marked **CHỜ CLOUD HOST**. It does not claim that an Android VM is running, nor does it silently provision billable resources.

A real cloud phone needs a separate backend/control plane, Android VM worker hosts with compatible virtualization, remote block/object storage, user isolation, authentication, quotas, and a low-latency remote display/input channel (for example WebRTC). Full VM images and guest disks must remain on remote storage. The phone still consumes bandwidth for the live stream, and cloud compute/storage/egress may cost money.

## Build APK

GitHub Actions workflow: `.github/workflows/build-tideus-vm-box.yml`

The workflow runs `gradle assembleDebug` and uploads:
`app/build/outputs/apk/debug/app-debug.apk`

## Project layout

- `app/` Android native Java application
- `ARCHITECTURE.md` planned cloud architecture and API contract
- `.github/workflows/build-tideus-vm-box.yml` automated debug APK build
