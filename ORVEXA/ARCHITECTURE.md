# ORVEXA architecture decision

## Product goal

Deliver matching Windows EXE and Android APK clients with a rich common product experience: dashboard, instance cards, previews, create wizard, per-instance settings, storage manager, logs, snapshots, app installer, backup/restore, and lifecycle controls.

## Compute isolation

The user asked that the virtual machines' CPU/RAM not be charged to the phone or PC. A local VM cannot satisfy that: even if a VM runs on another thread/process, its CPU instructions and memory pages still use the host device. Therefore the product target is a **remote VM host**:

- Windows EXE and Android APK are clients. They render the UI and stream display/input.
- A separate VM host allocates vCPU, guest RAM and disk to each instance.
- Instances continue running when a client closes because their lifecycle belongs to the host service.
- Clients reconnect to the same instance after sign-in/pairing.

A later optional local mode may be added, clearly labeled as using the phone/PC's own CPU, RAM and storage.

## Per-instance virtual-chip module

The virtual-chip feature is an auxiliary module attached to each VM instance, not the VM engine.

Each instance receives:
- stable instance UUID;
- virtual hardware profile (model, manufacturer, device name, serial, virtual MAC where supported);
- a separate data-encryption key wrapped by the host key manager/KMS;
- per-instance key rotation and backup/restore metadata.

Do not claim that a virtual chip is a physical CPU, accelerator, or extra RAM. It is an identity and cryptographic isolation layer.

## VM lifecycle state machine

`CREATED -> PROVISIONING -> BOOTING -> RUNNING -> STOPPING -> STOPPED`

Failures transition to `ERROR` with a diagnostic log and retry action. Progress percentages must reflect real provisioning/boot milestones, not a fabricated timer.

## Storage model

The client package contains only the UI and client code. VM images/runtime are stored on the host. Each guest has its own persistent virtual disk and encryption key. Client-side storage is limited to app cache, credentials/tokens and optional downloaded exports.

## Required API (target contract)

- `POST /v1/instances` create an instance and return an ID.
- `GET /v1/instances` list instances and real states.
- `GET /v1/instances/{id}` inspect one instance.
- `POST /v1/instances/{id}/start` start it.
- `POST /v1/instances/{id}/stop` gracefully stop it.
- `DELETE /v1/instances/{id}` delete instance and its key/disk after confirmation.
- `POST /v1/instances/{id}/snapshots` create snapshot.
- `POST /v1/instances/{id}/restore` restore snapshot.
- `POST /v1/instances/{id}/apps` install an APK.
- `GET /v1/instances/{id}/stream` authenticated display stream and input channel.

## Security requirements

TLS for all remote API and display traffic; short-lived access tokens; device pairing; server-side authorization per instance; encrypted disks with independently wrapped per-instance keys; audit log for destructive actions. Never expose ADB or QEMU monitor ports directly to the public internet.

## Current status

The current CI workflow builds the upstream Windows and Android engine bases only. It does not yet implement the remote host, API, unified ORVEXA clients or virtual-chip module. Those are required before calling the product complete.
