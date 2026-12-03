from __future__ import annotations

import hmac
import os
from pathlib import Path
from typing import Any

from fastapi import FastAPI, HTTPException
from fastapi.responses import FileResponse
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel, Field

from backend.manager import InstanceManager, ManagerError

BASE_DIR = Path(__file__).resolve().parent.parent
WEB_DIR = BASE_DIR / "web"
manager = InstanceManager()

app = FastAPI(
    title="TIDEUS LINUX Android Manager",
    docs_url=None,
    redoc_url=None,
    openapi_url=None,
)

app.mount("/assets", StaticFiles(directory=WEB_DIR), name="assets")

STATE_DIR = Path(os.environ.get("TIDEUS_STATE_DIR", Path.home() / ".local/share/tideus-linux")).expanduser()
PAIR_TOKEN_FILE = STATE_DIR / "api-token"


@app.middleware("http")
async def local_or_paired(request, call_next):
    client_host = request.client.host if request.client else ""
    local_client = client_host in {"127.0.0.1", "::1", "localhost", "testclient"}
    if not local_client and request.url.path.startswith("/api/"):
        try:
            expected = PAIR_TOKEN_FILE.read_text(encoding="utf-8").strip()
        except OSError:
            expected = ""
        supplied = request.headers.get("x-tideus-token", "")
        if not expected or not supplied or not hmac.compare_digest(expected, supplied):
            from starlette.responses import JSONResponse
            return JSONResponse({"detail": "Host TIDEUS chưa ghép đôi. Nhập đúng mã ghép nối do Linux host cấp."}, status_code=403)
    return await call_next(request)


@app.get("/")
def home() -> FileResponse:
    return FileResponse(WEB_DIR / "index.html")


@app.get("/api/health")
def health() -> dict[str, Any]:
    return {"ok": True, "product": "TIDEUS LINUX", "version": "0.1.0"}


@app.get("/api/host")
def host() -> dict[str, Any]:
    return manager.host_summary()


@app.get("/api/instances")
def instances() -> list[dict[str, Any]]:
    return manager.list_instances()


class CreateInstance(BaseModel):
    name: str = Field(min_length=2, max_length=28)
    android_version: str = "15"


@app.post("/api/instances", status_code=202)
def create_instance(payload: CreateInstance) -> dict[str, Any]:
    try:
        return manager.create_instance(payload.name, payload.android_version)
    except ManagerError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc


@app.post("/api/instances/{instance_id}/open")
def open_instance(instance_id: str) -> dict[str, Any]:
    try:
        return manager.open_instance(instance_id)
    except ManagerError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc


@app.post("/api/instances/{instance_id}/stop")
def stop_instance(instance_id: str) -> dict[str, Any]:
    try:
        return manager.stop_instance(instance_id)
    except ManagerError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc


@app.delete("/api/instances/{instance_id}", status_code=204)
def delete_instance(instance_id: str) -> None:
    try:
        manager.delete_instance(instance_id)
    except ManagerError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
