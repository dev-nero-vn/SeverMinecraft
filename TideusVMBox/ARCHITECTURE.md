# TIDEUS VM BOX — Cloud Phone Architecture

## Product model

The Android handset is only a thin client for viewing and controlling remote Android cloud phones. Each VM's Android image, virtual disk, installed apps and user files are stored remotely. A user can create and manage multiple independent cloud-phone instances.

## Components

1. **Android client** — authentication, device list, create requests, remote viewer, keyboard/touch input and cloud usage display.
2. **Control plane** — HTTPS API, user/session auth, scheduler, quota checks, lifecycle orchestration and audit events.
3. **VM workers** — isolated Android guest instances on compatible virtualized hosts.
4. **Remote data plane** — per-instance virtual disks, base images and snapshots.
5. **Streaming plane** — low-latency encrypted video and input transport. Short-lived per-session tokens only.

## Planned API

- `POST /v1/auth/session`
- `GET /v1/vms`
- `POST /v1/vms`
- `GET /v1/vms/{vmId}`
- `POST /v1/vms/{vmId}/start`
- `POST /v1/vms/{vmId}/stop`
- `DELETE /v1/vms/{vmId}`
- `POST /v1/vms/{vmId}/sessions`
- `GET /v1/storage/usage`

All requests require TLS and per-user authorization. Never embed a permanent administrator key in the APK or expose ADB on the public internet.

## Resource and cost controls

Each VM needs reserved CPU, RAM, disk and network capacity. Provisioning must check quotas and require clear user confirmation. Idle timeouts, maximum instance counts, storage limits and egress monitoring should be server-side. A real cloud host may incur compute, storage, GPU, relay and bandwidth costs.

## Data/bandwidth distinction

VM disks and guest data stay in remote storage, not on the Android phone. The phone still uses app storage/cache and consumes network data to stream the live screen and send input. This is not zero data usage.

## Current delivery status

Version 0.2.0 is a local UI foundation. It stores configuration drafts on-device and does not run remote Android VMs until a real API and worker fleet have been deployed.
