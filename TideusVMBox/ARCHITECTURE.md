# TIDEUS VM BOX — Cloud Phone Architecture

## Product model

The Android handset is a thin client. Android guests, installed apps, user data and persistent virtual disks live on remote infrastructure. Each VM has a separate identity, resource allocation, virtual NIC, disk and lifecycle.

## Components

1. **Android client** — authentication, cloud-phone list, create forms, remote viewer, control toolbar, network-quality preference and usage view.
2. **Control plane** — HTTPS API, per-user/session auth, scheduler, quotas, lifecycle orchestration and audit events.
3. **VM workers** — isolated Android guest instances on compatible virtualized hosts.
4. **Remote data plane** — per-instance virtual disks, base images, snapshots and file-transfer storage.
5. **Streaming plane** — low-latency encrypted video and touch/keyboard input transport with short-lived per-session tokens.

## Two separate network paths

- **VM network (virtual NIC):** Internet access originating inside each Android guest. Each VM can have its own QoS/rate policy and outbound network identity, subject to the host's real uplink and provider rules.
- **Controller/stream network:** The route between the user's phone and the cloud streaming endpoint. Responsiveness depends on RTT, jitter, packet loss, available throughput, relay/region choice, host uplink and video encoding capacity. Increasing the VM guest's download cap alone does not guarantee a smoother remote screen.

The client may estimate its active network type and advertised downstream bandwidth. Actual stream adaptation should use measured session throughput, RTT, jitter and loss from the streaming service rather than relying only on Android's link estimate.

## Planned API

- `POST /v1/auth/session`
- `GET /v1/vms`
- `POST /v1/vms`
- `GET /v1/vms/{vmId}`
- `POST /v1/vms/{vmId}/start`
- `POST /v1/vms/{vmId}/stop`
- `POST /v1/vms/{vmId}/restart`
- `DELETE /v1/vms/{vmId}`
- `PATCH /v1/vms/{vmId}/resources`
- `PATCH /v1/vms/{vmId}/network`
- `POST /v1/vms/{vmId}/sessions`
- `POST /v1/vms/{vmId}/sessions/{sessionId}/input`
- `GET /v1/storage/usage`

All requests require TLS and per-user authorization. Never embed a permanent administrator key in the APK or expose ADB on the public internet.

## Resource and cost controls

Each VM needs reserved CPU, RAM, disk and network capacity. Provisioning must check host capacity, user quotas and estimated charges. The 24/7 option is a per-VM keep-alive policy, but cannot prevent host/provider maintenance or outages. Idle policies, maximum instance counts, storage limits and egress monitoring should be server-side.

## Data, stream and local usage

VM disks and guest files stay in remote storage, not on the Android handset. The phone still uses app storage/cache and consumes network data to stream video and send input. It is not zero local or mobile-data usage.

## Current delivery status

UI 0.4.0 is an Android client UI foundation. It saves VM configuration drafts locally and exposes the intended control/quality settings. No real Android VM is provisioned or streamed until a Cloud Host, authenticated API, VM worker fleet, remote storage and streaming transport are deployed.
