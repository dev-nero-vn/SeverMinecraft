# ADRBox — Cloud Storage Stream

ADRBox is the persistent storage layer for Zayvrix Android Boxes. It is deployed on the **Cloud Linux host**, not inside the Vivo phone and not inside the Android app.

GitHub stores this source code and deployment configuration. Actual Android disks and user data are written to the Cloud host's mounted data directory (default: `/srv/adrbox/data`).

## What ADRBox stores

The service creates and manages one data tree with independent namespaces:

| Namespace | Contents |
|---|---|
| `system-images/` | Android base images and boot assets |
| `instances/<id>/disks/` | Per-Android-Box QCOW2 system/data disks |
| `instances/<id>/` | Per-instance configuration and instance-owned files |
| `users/<id>/` | User uploads and personal files |
| `shared/` | Files explicitly shared with an Android Box |
| `snapshots/<id>/` | Snapshot exports and metadata |
| `backups/<id>/` | Backup archives and restore points |
| `metadata/` | Host-side storage metadata |
| `tmp/` | Temporary upload fragments; renamed atomically after upload |

The Android app does not need to contain the virtual disk. VM disk files live on the Cloud host and can grow independently of the APK size. Actual storage remains limited by the Cloud host's disk and configured quota.

## Streaming behavior

Uploads use a raw HTTP request body and are written incrementally to a temporary file. ADRBox does not load the whole upload into application memory. Once the upload completes, it atomically renames the temporary file into its final location. Interrupted uploads leave no partially named final file.

Downloads use FastAPI's file response, which streams the file from disk. The API applies a per-file limit and a total data quota.

## API

All endpoints except `GET /health` require `X-ADRBox-Key` or an `Authorization: Bearer ...` header. The key is held by the Cloud service and should be delivered to trusted services server-to-server; it must not be hard-coded into the APK or requested from the user on every launch.

- `GET /health` — liveness check.
- `GET /v1/storage/usage` — disk and quota information.
- `GET /v1/files/{namespace}?path=...` — list one directory.
- `PUT /v1/files/{namespace}/{relative_path}` — stream a file to ADRBox.
- `GET /v1/files/{namespace}/{relative_path}` — stream a file from ADRBox.
- `DELETE /v1/files/{namespace}/{relative_path}` — delete a file.
- `POST /v1/volumes/{instance_id}` — create a QCOW2 volume. JSON body: `{"size_gib": 8}`.
- `GET /v1/volumes/{instance_id}` — inspect an existing QCOW2 volume.

Example upload:

```bash
curl --fail --request PUT \
  --header "X-ADRBox-Key: $ADRBOX_API_KEY" \
  --header "Content-Type: application/octet-stream" \
  --data-binary @./example.zip \
  "https://$ADRBOX_DOMAIN/v1/files/users/demo/example.zip"
```

Example create a VM disk:

```bash
curl --fail --request POST \
  --header "X-ADRBox-Key: $ADRBOX_API_KEY" \
  --header "Content-Type: application/json" \
  --data '{"size_gib":8}' \
  "https://$ADRBOX_DOMAIN/v1/volumes/demo-box-01"
```

A created QCOW2 disk is storage only. **This service does not boot Android or create a VM process.** A separate VM Manager/Worker must later attach the disk to QEMU/KVM and manage boot, display, input and lifecycle.

## Deploy on Cloud Linux

Requirements: Ubuntu/Debian-like Linux host, Docker Engine + Docker Compose plugin, a persistent disk mounted on the host, a domain name pointing to the host, and inbound TCP ports 80/443 for Caddy TLS.

1. Clone the GitHub repository and enter `ADRBox/`.
2. Create the data directory on the persistent Cloud disk:

   ```bash
   sudo mkdir -p /srv/adrbox/data
   sudo chown -R 10001:10001 /srv/adrbox/data
   ```

3. Create the private environment file and generate a long random API key:

   ```bash
   cp .env.example .env
   openssl rand -hex 32
   chmod 600 .env
   ```

   Put the generated value in `ADRBOX_API_KEY` and set `ADRBOX_DOMAIN` to your real DNS name. Never commit `.env`.

4. Start ADRBox:

   ```bash
   docker compose up -d --build
   docker compose ps
   docker compose logs -f adrbox
   ```

5. Check `https://YOUR_DOMAIN/health`. The authenticated storage endpoints are available under `/v1`.

For local-only testing on the Cloud host, the service is also bound to `127.0.0.1:8787`. Do not expose that HTTP port directly to the public Internet. Use Caddy HTTPS or a private VPN/reverse proxy.

## Configuration

- `ADRBOX_DATA_HOST_PATH`: persistent host directory, default `/srv/adrbox/data`.
- `ADRBOX_API_KEY`: private service key; required for all data endpoints.
- `ADRBOX_MAX_FILE_BYTES`: max streamed file size; default 20 GiB.
- `ADRBOX_MAX_STORAGE_BYTES`: total ADRBox data quota; default 50 GiB.
- `ADRBOX_MAX_VOLUME_GIB`: max virtual QCOW2 size for one volume; default 128 GiB.

Quotas are guardrails, not extra disk capacity. QCOW2 disks are sparse: their virtual capacity can be larger than their current physical footprint. Monitor host free space and keep backups on a separate persistent disk when possible.

## Current boundary

ADRBox is the storage service only. It does not include the Android OS image, VM scheduler, QEMU/KVM boot controller, WebRTC/noVNC display, or Android input bridge yet. Do not label a box as running until the VM Worker reports a real running process and guest health. The Vivo 1718's supplied diagnostic output showed no `/dev/kvm`, so VM execution belongs on the Cloud Linux host, not on that phone.
