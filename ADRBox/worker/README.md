# ADRBox Object Storage — Cloudflare R2 + Workers Free

This is the zero-new-server alternative for ADRBox storage. It uses Cloudflare Workers as the API and Cloudflare R2 as persistent object storage. It does **not** create a Linux VM or run Android. The Android VM compute host is a separate future component.

## Free-tier guardrails

Cloudflare's current published free allowances include:
- R2 Standard: 10 GB-month storage, 1 million Class A operations/month, 10 million Class B operations/month, and free egress.
- Workers Free: 100,000 requests/day.

The Worker enforces an 8 GiB application-level bucket ceiling (below the R2 10 GB-month free storage allowance) and an 8 GiB per-object limit. It caps a single Worker request body at 90 MiB and supports multipart uploads for larger files. Workers Free requests stop at the published daily limit.

These are safeguards, not a promise that every use pattern is free: R2 operations beyond the included monthly allowances can be billed. Keep the bucket private, do not share the API key, upload sequentially, and monitor usage in the Cloudflare dashboard. The R2 setup flow asks you to activate the R2 subscription; an adult account owner should review the billing screen and usage rules before enabling it. Do not add a paid plan or payment method just to proceed with this project.

## Data layout

All keys are organized by namespace:
- `system-images/`: Android base images and boot assets.
- `instances/<box-id>/`: exported VM disks and instance data.
- `users/<user-id>/`: user uploads.
- `shared/`: files shared with boxes.
- `snapshots/<box-id>/`: VM snapshots/exports.
- `backups/<box-id>/`: backups and restore points.

R2 is object storage, not a POSIX block filesystem. Do not attach an R2 object directly as a live QCOW2 disk. Active QEMU/KVM disks must live on the VM host's local or persistent block storage; R2 can store exports, backups and assets.

## Deploy

Prerequisites: a Cloudflare account with R2 enabled, Node.js 20+, and Wrangler.

1. Create a private R2 bucket named `adrbox-data` (or update `bucket_name` in `wrangler.jsonc`).
2. From this directory run:

   ```bash
   npm install
   npx wrangler login
   npx wrangler secret put ADRBOX_API_KEY
   ```

   Enter a strong random key when Wrangler prompts. The secret is stored by Cloudflare, not in Git or the Android APK.

3. Deploy:

   ```bash
   npx wrangler deploy
   ```

4. The deployed endpoint is the `workers.dev` URL shown by Wrangler. Test `GET /health` first.
5. Add the endpoint and obtain an authenticated session through the Zayvrix app integration later. Never commit `.dev.vars` or put the secret in source.

## API

All storage endpoints need `Authorization: Bearer <ADRBOX_API_KEY>` or `X-ADRBox-Key`.

- `GET /health` — public liveness.
- `GET /api/v1/storage/usage` — usage and app quota.
- `GET /api/v1/files?namespace=users&prefix=<optional>&cursor=<optional>` — list objects.
- `PUT /api/v1/files/{namespace}/{path}` — stream one file (up to 90 MiB per request).
- `GET /api/v1/files/{namespace}/{path}` — stream object download.
- `DELETE /api/v1/files/{namespace}/{path}` — remove an object.
- `POST /api/v1/multipart/{namespace}/{path}?action=create` — JSON body `{"size_bytes":123456,"content_type":"application/octet-stream"}`.
- `PUT /api/v1/multipart/{namespace}/{path}?action=part&upload_id=<id>&part_number=1` — upload a chunk. Use uniform 8 MiB parts (except the final part), which is above R2's 5 MiB minimum.
- `POST /api/v1/multipart/{namespace}/{path}?action=complete&upload_id=<id>` — JSON body `{"parts":[{"partNumber":1,"etag":"..."}]}`.
- `DELETE /api/v1/multipart/{namespace}/{path}?action=abort&upload_id=<id>` — abort incomplete upload.

Multipart uploads that are never completed are automatically aborted by R2 after its documented lifecycle period.

## Local checks

```bash
npm install
npm run check
```

The project build check bundles the Worker without deploying it or creating a bucket. This repository contains source code only; actual deployment requires signing into the Cloudflare account and explicitly creating/enabling the R2 bucket.
