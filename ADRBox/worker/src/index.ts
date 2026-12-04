interface Env {
  ADRBOX_BUCKET: R2Bucket;
  ADRBOX_API_KEY: string;
  ADRBOX_MAX_BYTES?: string;
  ADRBOX_MAX_OBJECT_BYTES?: string;
}

const VERSION = "0.2.0";
const ALLOWED_NAMESPACES = new Set([
  "system-images", "instances", "users", "shared", "snapshots", "backups"
]);
const WORKERS_FREE_BODY_LIMIT = 90 * 1024 * 1024;
const DEFAULT_TOTAL_LIMIT = 8 * 1024 * 1024 * 1024;
const DEFAULT_OBJECT_LIMIT = 8 * 1024 * 1024 * 1024;
const MAX_LIST_PAGES = 40;

function responseJson(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
      "access-control-allow-origin": "*",
      "access-control-allow-methods": "GET,PUT,POST,DELETE,OPTIONS",
      "access-control-allow-headers": "Authorization,Content-Type,Content-Length,X-ADRBox-Key,X-Expected-Size",
      "access-control-expose-headers": "ETag,Content-Length,Content-Range"
    }
  });
}

function error(message: string, status = 400): Response {
  return responseJson({ error: message, service: "ADRBox" }, status);
}

function authorized(request: Request, env: Env): boolean {
  if (!env.ADRBOX_API_KEY) return false;
  const headerKey = request.headers.get("X-ADRBox-Key") || "";
  const auth = request.headers.get("Authorization") || "";
  const bearer = auth.toLowerCase().startsWith("bearer ") ? auth.slice(7).trim() : "";
  const supplied = headerKey || bearer;
  if (!supplied || supplied.length !== env.ADRBOX_API_KEY.length) return false;
  // Constant-time comparison for equal-length secrets.
  let diff = 0;
  for (let i = 0; i < supplied.length; i++) {
    diff |= supplied.charCodeAt(i) ^ env.ADRBOX_API_KEY.charCodeAt(i);
  }
  return diff === 0;
}

function parseKey(pathname: string, root: string): { namespace: string; key: string } | null {
  if (!pathname.startsWith(root)) return null;
  const encoded = pathname.slice(root.length);
  const rawParts = encoded.split("/");
  if (rawParts.length < 2 || rawParts.some(part => !part)) return null;

  let parts: string[];
  try {
    parts = rawParts.map(part => decodeURIComponent(part));
  } catch {
    return null;
  }
  if (parts.some(part =>
    part === "." || part === ".." || part.includes("/") || part.includes("\\") ||
    /[\u0000-\u001f\u007f]/.test(part)
  )) return null;

  const namespace = parts[0];
  if (!ALLOWED_NAMESPACES.has(namespace)) return null;
  return { namespace, key: parts.join("/") };
}

async function measureBucket(bucket: R2Bucket): Promise<{ bytes: number; objects: number; complete: boolean }> {
  let cursor: string | undefined;
  let bytes = 0;
  let objects = 0;

  for (let pageNumber = 0; pageNumber < MAX_LIST_PAGES; pageNumber++) {
    const page = await bucket.list({ cursor, limit: 1000 });
    for (const object of page.objects) {
      bytes += object.size;
      objects += 1;
    }
    if (!page.truncated || !page.cursor) {
      return { bytes, objects, complete: true };
    }
    cursor = page.cursor;
  }
  return { bytes, objects, complete: false };
}

function totalLimit(env: Env): number {
  const value = Number(env.ADRBOX_MAX_BYTES || DEFAULT_TOTAL_LIMIT);
  return Number.isSafeInteger(value) && value > 0 ? Math.min(value, DEFAULT_TOTAL_LIMIT) : DEFAULT_TOTAL_LIMIT;
}

function objectLimit(env: Env): number {
  const value = Number(env.ADRBOX_MAX_OBJECT_BYTES || DEFAULT_OBJECT_LIMIT);
  return Number.isSafeInteger(value) && value > 0 ? Math.min(value, DEFAULT_OBJECT_LIMIT) : DEFAULT_OBJECT_LIMIT;
}

function parseContentLength(request: Request): number | null {
  const raw = request.headers.get("content-length");
  if (!raw || !/^\d+$/.test(raw)) return null;
  const value = Number(raw);
  return Number.isSafeInteger(value) && value >= 0 ? value : null;
}

async function handleFiles(request: Request, env: Env, url: URL): Promise<Response> {
  const file = parseKey(url.pathname, "/api/v1/files/");
  if (!file) return error("Invalid namespace or file path");

  if (request.method === "PUT") {
    if (!request.body) return error("Request body is empty");
    const size = parseContentLength(request);
    if (size === null) return error("Content-Length is required for streamed R2 uploads");
    if (size > WORKERS_FREE_BODY_LIMIT) {
      return error("Single-request upload limit is 90 MiB on this Worker. Use multipart upload for larger files.", 413);
    }
    if (size > objectLimit(env)) return error("Object exceeds ADRBox per-file limit", 413);

    const oldObject = await env.ADRBOX_BUCKET.head(file.key);
    const usage = await measureBucket(env.ADRBOX_BUCKET);
    if (!usage.complete) return error("Storage contains too many objects for a safe quota check; archive or remove some objects first.", 503);
    const projected = usage.bytes - (oldObject?.size || 0) + size;
    if (projected > totalLimit(env)) {
      return error("ADRBox free-tier storage safety limit reached. Delete files before uploading more.", 413);
    }

    const stored = await env.ADRBOX_BUCKET.put(file.key, request.body, {
      httpMetadata: {
        contentType: request.headers.get("content-type") || "application/octet-stream"
      }
    });
    if (!stored) return error("Object was not stored", 500);
    return responseJson({
      status: "stored",
      namespace: file.namespace,
      path: file.key.slice(file.namespace.length + 1),
      size_bytes: stored.size,
      etag: stored.httpEtag,
      storage: "Cloudflare R2"
    });
  }

  if (request.method === "GET") {
    const object = await env.ADRBOX_BUCKET.get(file.key, { range: request.headers });
    if (!object) return error("File not found", 404);
    const headers = new Headers();
    object.writeHttpMetadata(headers);
    headers.set("etag", object.httpEtag);
    headers.set("cache-control", "private, no-store");
    headers.set("access-control-allow-origin", "*");
    return new Response(object.body, { status: 200, headers });
  }

  if (request.method === "DELETE") {
    const object = await env.ADRBOX_BUCKET.head(file.key);
    if (!object) return error("File not found", 404);
    await env.ADRBOX_BUCKET.delete(file.key);
    return responseJson({ status: "deleted", freed_bytes: object.size, path: file.key });
  }

  return error("Method not allowed", 405);
}

async function handleList(env: Env, url: URL): Promise<Response> {
  const namespace = url.searchParams.get("namespace") || "";
  if (!ALLOWED_NAMESPACES.has(namespace)) return error("Unknown namespace");
  const relativePrefix = (url.searchParams.get("prefix") || "").replace(/^\/+/, "");
  if (relativePrefix.includes("..") || relativePrefix.includes("\\") || /[\u0000-\u001f\u007f]/.test(relativePrefix)) {
    return error("Invalid prefix");
  }
  const prefix = namespace + "/" + relativePrefix;
  const cursor = url.searchParams.get("cursor") || undefined;
  const page = await env.ADRBOX_BUCKET.list({ prefix, cursor, limit: 1000, delimiter: "/" });
  return responseJson({
    namespace,
    prefix: relativePrefix,
    objects: page.objects.map(object => ({
      path: object.key.slice(namespace.length + 1),
      size_bytes: object.size,
      modified: object.uploaded.toISOString(),
      etag: object.httpEtag
    })),
    directories: page.delimitedPrefixes.map(value => value.slice(namespace.length + 1)),
    cursor: page.truncated ? page.cursor : null
  });
}

async function handleUsage(env: Env): Promise<Response> {
  const usage = await measureBucket(env.ADRBOX_BUCKET);
  return responseJson({
    provider: "Cloudflare R2",
    data_used_bytes: usage.bytes,
    object_count: usage.objects,
    application_limit_bytes: totalLimit(env),
    usage_scan_complete: usage.complete,
    note: "The app-level cap is a safety guard. Keep uploads sequential to avoid simultaneous quota races."
  });
}

async function handleMultipart(request: Request, env: Env, url: URL): Promise<Response> {
  const file = parseKey(url.pathname, "/api/v1/multipart/");
  if (!file) return error("Invalid namespace or file path");
  const action = url.searchParams.get("action") || "";

  if (request.method === "POST" && action === "create") {
    let body: { size_bytes?: number; content_type?: string };
    try { body = await request.json(); } catch { return error("Expected JSON body"); }
    const expected = Number(body.size_bytes);
    if (!Number.isSafeInteger(expected) || expected <= 0 || expected > objectLimit(env)) {
      return error("Invalid or excessive expected file size", 413);
    }
    const oldObject = await env.ADRBOX_BUCKET.head(file.key);
    const usage = await measureBucket(env.ADRBOX_BUCKET);
    if (!usage.complete) return error("Could not safely check storage quota", 503);
    if (usage.bytes - (oldObject?.size || 0) + expected > totalLimit(env)) {
      return error("ADRBox free-tier storage safety limit reached", 413);
    }
    const upload = await env.ADRBOX_BUCKET.createMultipartUpload(file.key, {
      httpMetadata: { contentType: body.content_type || "application/octet-stream" }
    });
    return responseJson({
      status: "multipart_created",
      upload_id: upload.uploadId,
      path: file.key,
      expected_size_bytes: expected,
      recommended_part_size_bytes: 8 * 1024 * 1024
    });
  }

  const uploadId = url.searchParams.get("upload_id") || "";
  if (!uploadId) return error("upload_id is required");

  if (request.method === "PUT" && action === "part") {
    const number = Number(url.searchParams.get("part_number"));
    const size = parseContentLength(request);
    if (!request.body || !Number.isInteger(number) || number < 1 || number > 10000 || size === null) {
      return error("A body, Content-Length and valid part_number are required");
    }
    if (size > WORKERS_FREE_BODY_LIMIT) return error("Part size exceeds the 90 MiB Worker upload limit", 413);
    const upload = env.ADRBOX_BUCKET.resumeMultipartUpload(file.key, uploadId);
    const part = await upload.uploadPart(number, request.body);
    return responseJson({ part_number: part.partNumber, etag: part.etag });
  }

  if (request.method === "POST" && action === "complete") {
    let body: { parts?: Array<{ partNumber: number; etag: string }>; expected_size_bytes?: number };
    try { body = await request.json(); } catch { return error("Expected JSON body"); }
    const expected = Number(body.expected_size_bytes);
    if (!Number.isSafeInteger(expected) || expected <= 0 || expected > objectLimit(env)) {
      return error("Multipart expected_size_bytes is missing or invalid");
    }
    if (!Array.isArray(body.parts) || body.parts.length < 1 || body.parts.length > 10000) {
      return error("Invalid multipart parts list");
    }
    const oldObject = await env.ADRBOX_BUCKET.head(file.key);
    const usage = await measureBucket(env.ADRBOX_BUCKET);
    if (!usage.complete || usage.bytes - (oldObject?.size || 0) + expected > totalLimit(env)) {
      await env.ADRBOX_BUCKET.resumeMultipartUpload(file.key, uploadId).abort();
      return error("ADRBox storage safety limit reached; multipart upload was aborted", 413);
    }
    const parts = body.parts.map(part => ({
      partNumber: Number(part.partNumber),
      etag: String(part.etag || "")
    }));
    if (parts.some(part => !Number.isInteger(part.partNumber) || part.partNumber < 1 || !part.etag)) {
      return error("Invalid part metadata");
    }
    const upload = env.ADRBOX_BUCKET.resumeMultipartUpload(file.key, uploadId);
    const result = await upload.complete(parts);
    if (result.size !== expected) {
      await env.ADRBOX_BUCKET.delete(file.key);
      return error("Uploaded size did not match expected size; object was removed", 400);
    }
    return responseJson({ status: "stored", path: file.key, size_bytes: result.size, etag: result.httpEtag });
  }

  if (request.method === "DELETE" && action === "abort") {
    const upload = env.ADRBOX_BUCKET.resumeMultipartUpload(file.key, uploadId);
    await upload.abort();
    return responseJson({ status: "aborted" });
  }

  return error("Unsupported multipart action or method", 405);
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    if (request.method === "OPTIONS") {
      return new Response(null, {
        status: 204,
        headers: {
          "access-control-allow-origin": "*",
          "access-control-allow-methods": "GET,PUT,POST,DELETE,OPTIONS",
          "access-control-allow-headers": "Authorization,Content-Type,Content-Length,X-ADRBox-Key,X-Expected-Size",
          "access-control-max-age": "86400"
        }
      });
    }

    if (url.pathname === "/health" && request.method === "GET") {
      return responseJson({ status: "ok", service: "ADRBox Object Storage", version: VERSION });
    }

    if (!authorized(request, env)) return error("Unauthorized", env.ADRBOX_API_KEY ? 401 : 503);

    try {
      if (url.pathname === "/api/v1/storage/usage" && request.method === "GET") {
        return await handleUsage(env);
      }
      if (url.pathname === "/api/v1/files" && request.method === "GET") {
        return await handleList(env, url);
      }
      if (url.pathname.startsWith("/api/v1/files/")) {
        return await handleFiles(request, env, url);
      }
      if (url.pathname.startsWith("/api/v1/multipart/")) {
        return await handleMultipart(request, env, url);
      }
      return error("Not found", 404);
    } catch (cause) {
      const message = cause instanceof Error ? cause.message : "Unexpected storage error";
      return error(message, 500);
    }
  }
};
