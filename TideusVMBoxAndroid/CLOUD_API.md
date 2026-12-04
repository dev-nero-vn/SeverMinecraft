# Zayvrix Cloud API contract v1.2

The Android app is a thin controller. Android guest disks and uploaded files are stored on the Cloud host/storage volume, never inside the installed app package. All public API traffic must use HTTPS.

Every endpoint except health requires:
`Authorization: Bearer <access-token>`

## Health
`GET /api/v1/health`

Response:
```json
{"status":"ok","region":"region-label"}
```

## List and create Android VMs
`GET /api/v1/vms`

Response:
```json
{"vms":[
  {"id":"vm_123","name":"Android-01","state":"running",
   "cpu_cores":2,"ram_mb":4096,"disk_gb":32,
   "disk_format":"qcow2","storage":"cloud"}
]}
```

`POST /api/v1/vms`

Request:
```json
{"name":"Android-01","cpu_cores":2,"ram_mb":4096,
 "disk_gb":32,"android_version":"Android-x86_64","disk_format":"qcow2"}
```

Response:
```json
{"vm":{"id":"vm_123","name":"Android-01","state":"stopped",
       "cpu_cores":2,"ram_mb":4096,"disk_gb":32,
       "disk_format":"qcow2","storage":"cloud"}}
```

The Cloud service must check account quota and actual host capacity before provisioning. Each VM gets a separate persistent QCOW2 virtual disk stored under a server-controlled per-user/per-VM directory or volume. The client receives an opaque VM ID, never a host filesystem path. QEMU attaches the volume as a virtual block device. The disk image must persist across stop/start and API process restarts.

The configured `disk_gb` is the guest-visible virtual capacity. Cloud quota accounting must reserve the configured capacity or enforce a documented physical-usage quota; it must not silently overcommit user storage.

## VM lifecycle and console
- `POST /api/v1/vms/{id}/start`
- `POST /api/v1/vms/{id}/stop`
- `DELETE /api/v1/vms/{id}`
- `GET /api/v1/vms/{id}/metrics`
- `GET /api/v1/vms/{id}/console`

Delete permanently erases the selected VM disk and must require explicit confirmation in the client.

Metrics response:
```json
{"ping_ms":35,"cpu_percent":14.2,"ram_used_mb":2110}
```

Console response:
```json
{"console_url":"https://cloud.example.com/console/session-ticket"}
```

The console URL must open the real live display of the selected Android guest inside the phone app's embedded WebView. It must be a short-lived, single-purpose ticket scoped to the authenticated user and VM. Serve an interactive noVNC page (or equivalent) connected through an authenticated TLS WebSocket gateway (for example, noVNC + websockify). The gateway must forward pointer/touch, keyboard and supported clipboard input to the selected VM and stream actual display updates back to the viewer; a static screenshot, placeholder page or mock preview does not satisfy this contract. Never expose raw QEMU VNC or ADB ports publicly.

The client controller phone only decodes/renders the remote stream and sends input. QEMU/KVM acceleration and Android guest CPU execution must happen on the Cloud Linux host. The Cloud service must inspect the host's KVM availability and capabilities; it must not query, reserve or require KVM/root on the controller phone. This is different from local Android virtualization projects such as DroidVM, whose root/KVM/Gunyah/GenieZone requirements apply to the device running the guest locally.

## Cloud storage quota
`GET /api/v1/storage/usage`

Response:
```json
{"used_bytes":1073741824,"total_bytes":10737418240,
 "available_bytes":9663676416}
```

Values are account-scoped. The server is authoritative for quotas and usage.

## Cloud file vault
`GET /api/v1/storage/files`

Response:
```json
{"files":[
  {"id":"file_123","name":"backup.zip","size_bytes":5242880,
   "content_type":"application/zip","created_at":"2026-12-04T10:00:00Z"}
]}
```

Upload a file as a raw streaming request:
- `POST /api/v1/storage/files?filename={url-encoded-name}`
- `Content-Type: application/octet-stream`
- `X-File-Name: {url-encoded-name}`
- `Content-Length` when known, otherwise HTTP chunked transfer encoding
- Body: raw file bytes, streamed in bounded chunks (the client uses a 64 KiB buffer)

Response:
```json
{"file":{"id":"file_123","name":"backup.zip","size_bytes":5242880}}
```

The server must stream the request body to the user's storage volume/object store without buffering the complete file in RAM. Enforce upload-size limits, available quota, safe filename normalization, content scanning where appropriate, per-user isolation, and cleanup of incomplete uploads. Never trust a client-supplied storage path.

Delete a user file:
`DELETE /api/v1/storage/files/{fileId}`

Optional streaming download endpoint:
`GET /api/v1/storage/files/{fileId}/content`
The response body is the raw file stream; authorize ownership before streaming.

VM system disks and user-uploaded files are distinct storage objects. Do not list or allow deletion of a VM's active QCOW2 disk through the ordinary file-vault endpoint.

## Security and operations
- Use TLS for all public traffic; reject non-HTTPS URLs in the client.
- Store password hashes and access tokens securely; never log access tokens.
- Apply per-account VM quotas, storage quotas, and upload-size limits.
- Keep QEMU, VNC, and ADB ports private; issue short-lived scoped console tickets.
- Use KVM only when the Linux host exposes working virtualization support.
- Run each VM as an unprivileged isolated process with its own storage and network namespace.
- Persist VM metadata and disk images independently of the API process so API restarts do not stop guests.
- The handset app still occupies its own installation/cache space and streaming consumes network data; only the Android guest disk and cloud vault contents are moved off-device.
- Never promise 24/7 availability unless the Cloud host, storage, and network are provisioned and monitored continuously.

## Implementation boundary
This document defines the API contract. A compatible Cloud Linux service, VM worker, persistent storage backend, and authenticated streaming gateway must still be deployed before the app's Cloud actions work.