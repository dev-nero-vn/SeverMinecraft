# Zayvrix Cloud API contract v1

The Android app is only a controller. This contract is for a separate remote Linux service; no Windows host is used.

Base URL must be HTTPS. Every endpoint except health requires:
`Authorization: Bearer <access-token>`

## Health
`GET /api/v1/health`

Response:
```json
{"status":"ok","region":"region-label"}
```

## List VMs
`GET /api/v1/vms`

Response:
```json
{"vms":[
  {"id":"vm_123","name":"Android-01","state":"running",
   "cpu_cores":2,"ram_mb":4096,"disk_gb":32}
]}
```

Allowed state values: `running`, `starting`, `stopped`, `error`.

## Create VM
`POST /api/v1/vms`

Request:
```json
{"name":"Android-01","cpu_cores":2,"ram_mb":4096,
 "disk_gb":32,"android_version":"Android-x86_64","disk_format":"qcow2"}
```

Response:
```json
{"vm":{"id":"vm_123","name":"Android-01","state":"stopped",
       "cpu_cores":2,"ram_mb":4096,"disk_gb":32}}
```

The Cloud service must check user quota and available server resources before creating any VM. Each VM's persistent system/data disk is a separate QCOW2 image. It may use the `.zvm` extension if the service always configures QEMU with `format=qcow2`; the file must remain on Cloud storage.

## Start / stop / delete
- `POST /api/v1/vms/{id}/start`
- `POST /api/v1/vms/{id}/stop`
- `DELETE /api/v1/vms/{id}`

The delete endpoint permanently erases the VM disk and must only run after explicit user confirmation.

## Metrics
`GET /api/v1/vms/{id}/metrics`

Response:
```json
{"ping_ms":35,"cpu_percent":14.2,"ram_used_mb":2110}
```

Metrics should be measured on the Cloud host/guest; unavailable values should be null, never fabricated.

## Console
`GET /api/v1/vms/{id}/console`

Response:
```json
{"console_url":"https://cloud.example.com/console/session-ticket"}
```

The URL must be a short-lived, single-purpose console ticket, scoped to that VM and user. It must be on the same HTTPS origin as the API. The console should use an authenticated VNC/WebSocket gateway (for example, noVNC + websockify) and must not expose raw QEMU VNC ports publicly.

## Security and operations
- Use TLS for all public traffic.
- Store password hashes and tokens securely; never log access tokens.
- Apply per-account VM quotas and CPU/RAM/storage limits.
- Keep QEMU and VNC ports private; use one-time console tickets.
- Use KVM only when the Linux host exposes a working virtualization device.
- Run VMs as unprivileged per-VM processes with isolated storage and networking.
- Persist VM metadata and disk images independently of the API process so API restarts do not stop guests.
- Never promise 24/7 availability unless the Cloud host, storage, and network are provisioned and monitored continuously.
