from __future__ import annotations

import asyncio
import hashlib
import json
import os
import re
import secrets
import shutil
import uuid
from pathlib import Path

import aiofiles
from fastapi import Depends, FastAPI, Header, HTTPException, Request, Response
from fastapi.responses import FileResponse
from pydantic import BaseModel, Field

from storage import (
    DATA_ROOT,
    NAMESPACES,
    UnsafePath,
    directory_size,
    ensure_layout,
    list_directory,
    safe_path,
)

APP_VERSION = "0.1.0"
API_KEY = os.getenv("ADRBOX_API_KEY", "")
MAX_FILE_BYTES = int(os.getenv("ADRBOX_MAX_FILE_BYTES", str(20 * 1024**3)))
MAX_STORAGE_BYTES = int(os.getenv("ADRBOX_MAX_STORAGE_BYTES", str(50 * 1024**3)))
MAX_VOLUME_GIB = int(os.getenv("ADRBOX_MAX_VOLUME_GIB", "128"))
INSTANCE_ID_RE = re.compile(r"^[a-zA-Z0-9][a-zA-Z0-9_-]{2,63}$")
UPLOAD_LOCK = asyncio.Lock()

app = FastAPI(
    title="ADRBox Storage",
    version=APP_VERSION,
    description="Cloud-host storage layer for Android Box disks, app data, user files, snapshots and backups.",
)


class VolumeRequest(BaseModel):
    size_gib: int = Field(default=8, ge=2, le=128)


def require_api_key(
    x_adrbox_key: str | None = Header(default=None, alias="X-ADRBox-Key"),
    authorization: str | None = Header(default=None),
) -> None:
    supplied = x_adrbox_key or ""
    if not supplied and authorization and authorization.lower().startswith("bearer "):
        supplied = authorization[7:].strip()
    if not API_KEY:
        raise HTTPException(status_code=503, detail="ADRBox server key is not configured")
    if not secrets.compare_digest(supplied, API_KEY):
        raise HTTPException(status_code=401, detail="Unauthorized")


def storage_path(namespace: str, relative_path: str) -> Path:
    try:
        return safe_path(namespace, relative_path)
    except UnsafePath as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc


def check_instance_id(instance_id: str) -> None:
    if not INSTANCE_ID_RE.fullmatch(instance_id):
        raise HTTPException(status_code=400, detail="Invalid instance ID")


@app.on_event("startup")
async def startup() -> None:
    ensure_layout()


@app.get("/health")
async def health() -> dict:
    return {"status": "ok", "service": "ADRBox Storage", "version": APP_VERSION}


@app.get("/v1/storage/usage", dependencies=[Depends(require_api_key)])
async def usage() -> dict:
    usage = shutil.disk_usage(DATA_ROOT)
    used = directory_size(DATA_ROOT)
    return {
        "data_root": str(DATA_ROOT),
        "data_used_bytes": used,
        "data_quota_bytes": MAX_STORAGE_BYTES,
        "data_quota_percent": round((used / MAX_STORAGE_BYTES) * 100, 2) if MAX_STORAGE_BYTES else None,
        "filesystem_total_bytes": usage.total,
        "filesystem_free_bytes": usage.free,
        "max_file_bytes": MAX_FILE_BYTES,
        "namespaces": sorted(NAMESPACES),
    }


@app.get("/v1/files/{namespace}", dependencies=[Depends(require_api_key)])
async def browse(namespace: str, path: str = "") -> dict:
    directory = storage_path(namespace, path)
    if not directory.exists():
        return {"namespace": namespace, "path": path, "entries": []}
    if not directory.is_dir():
        raise HTTPException(status_code=400, detail="Path is not a directory")
    return {"namespace": namespace, "path": path, "entries": list_directory(directory)}


@app.put("/v1/files/{namespace}/{relative_path:path}", dependencies=[Depends(require_api_key)])
async def upload(namespace: str, relative_path: str, request: Request) -> dict:
    destination = storage_path(namespace, relative_path)
    if destination.exists() and destination.is_dir():
        raise HTTPException(status_code=400, detail="Destination is a directory")
    content_length = request.headers.get("content-length")
    if content_length:
        try:
            if int(content_length) > MAX_FILE_BYTES:
                raise HTTPException(status_code=413, detail="File exceeds ADRBox per-file limit")
        except ValueError:
            raise HTTPException(status_code=400, detail="Invalid Content-Length")

    async with UPLOAD_LOCK:
        destination.parent.mkdir(parents=True, exist_ok=True)
        old_size = destination.stat().st_size if destination.exists() else 0
        baseline = max(0, directory_size(DATA_ROOT) - old_size)
        temp_path = DATA_ROOT / "tmp" / f"{uuid.uuid4().hex}.upload"
        written = 0
        digest = hashlib.sha256()
        try:
            async with aiofiles.open(temp_path, "wb") as output:
                async for chunk in request.stream():
                    if not chunk:
                        continue
                    written += len(chunk)
                    if written > MAX_FILE_BYTES:
                        raise HTTPException(status_code=413, detail="File exceeds ADRBox per-file limit")
                    if baseline + written > MAX_STORAGE_BYTES:
                        raise HTTPException(status_code=413, detail="ADRBox storage quota exceeded")
                    digest.update(chunk)
                    await output.write(chunk)
                await output.flush()
            os.replace(temp_path, destination)
        except Exception:
            try:
                temp_path.unlink(missing_ok=True)
            except OSError:
                pass
            raise

    return {
        "status": "stored",
        "namespace": namespace,
        "path": relative_path,
        "size_bytes": written,
        "sha256": digest.hexdigest(),
    }


@app.get("/v1/files/{namespace}/{relative_path:path}", dependencies=[Depends(require_api_key)])
async def download(namespace: str, relative_path: str) -> Response:
    source = storage_path(namespace, relative_path)
    if not source.exists() or not source.is_file():
        raise HTTPException(status_code=404, detail="File not found")
    return FileResponse(source, filename=source.name)


@app.delete("/v1/files/{namespace}/{relative_path:path}", dependencies=[Depends(require_api_key)])
async def delete_file(namespace: str, relative_path: str) -> dict:
    target = storage_path(namespace, relative_path)
    if not target.exists() or not target.is_file():
        raise HTTPException(status_code=404, detail="File not found")
    size = target.stat().st_size
    target.unlink()
    return {"status": "deleted", "namespace": namespace, "path": relative_path, "freed_bytes": size}


@app.post("/v1/volumes/{instance_id}", dependencies=[Depends(require_api_key)])
async def create_volume(instance_id: str, body: VolumeRequest) -> dict:
    check_instance_id(instance_id)
    qemu_img = shutil.which("qemu-img")
    if not qemu_img:
        raise HTTPException(status_code=503, detail="qemu-img is unavailable on this host")
    if body.size_gib > MAX_VOLUME_GIB:
        raise HTTPException(status_code=413, detail=f"Volume limit is {MAX_VOLUME_GIB} GiB")

    disk = storage_path("instances", f"{instance_id}/disks/system.qcow2")
    disk.parent.mkdir(parents=True, exist_ok=True)
    if disk.exists():
        raise HTTPException(status_code=409, detail="Volume already exists")
    if directory_size(DATA_ROOT) >= MAX_STORAGE_BYTES:
        raise HTTPException(status_code=413, detail="ADRBox storage quota exceeded")

    result = await asyncio.create_subprocess_exec(
        qemu_img, "create", "-f", "qcow2", "-o", "cluster_size=2M",
        str(disk), f"{body.size_gib}G",
        stdout=asyncio.subprocess.PIPE,
        stderr=asyncio.subprocess.PIPE,
    )
    stdout, stderr = await result.communicate()
    if result.returncode != 0:
        disk.unlink(missing_ok=True)
        raise HTTPException(status_code=500, detail=(stderr.decode("utf-8", "replace") or "qemu-img failed")[:500])

    info = await asyncio.create_subprocess_exec(
        qemu_img, "info", "--output=json", str(disk),
        stdout=asyncio.subprocess.PIPE,
        stderr=asyncio.subprocess.PIPE,
    )
    info_out, info_err = await info.communicate()
    if info.returncode != 0:
        raise HTTPException(status_code=500, detail=info_err.decode("utf-8", "replace")[:500])
    return {
        "status": "volume_created",
        "instance_id": instance_id,
        "disk_path": str(disk),
        "format": "qcow2",
        "virtual_size_gib": body.size_gib,
        "qemu_img": json.loads(info_out.decode("utf-8")),
        "note": "Storage volume created. This endpoint does not boot an Android VM.",
    }


@app.get("/v1/volumes/{instance_id}", dependencies=[Depends(require_api_key)])
async def volume_info(instance_id: str) -> dict:
    check_instance_id(instance_id)
    qemu_img = shutil.which("qemu-img")
    if not qemu_img:
        raise HTTPException(status_code=503, detail="qemu-img is unavailable on this host")
    disk = storage_path("instances", f"{instance_id}/disks/system.qcow2")
    if not disk.is_file():
        raise HTTPException(status_code=404, detail="Volume not found")
    process = await asyncio.create_subprocess_exec(
        qemu_img, "info", "--output=json", str(disk),
        stdout=asyncio.subprocess.PIPE,
        stderr=asyncio.subprocess.PIPE,
    )
    stdout, stderr = await process.communicate()
    if process.returncode != 0:
        raise HTTPException(status_code=500, detail=stderr.decode("utf-8", "replace")[:500])
    return {"instance_id": instance_id, "disk_path": str(disk), "qemu_img": json.loads(stdout.decode("utf-8"))}
