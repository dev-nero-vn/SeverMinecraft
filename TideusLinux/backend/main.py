from __future__ import annotations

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


@app.middleware("http")
async def local_only(request, call_next):
    # This first release is deliberately loopback-only. A later phone controller
    # must use authenticated pairing instead of exposing ADB or this API to a LAN.
    client_host = request.client.host if request.client else ""
    if client_host not in {"127.0.0.1", "::1", "localhost", "testclient"}:
        from starlette.responses import JSONResponse
        return JSONResponse({"detail": "TIDEUS LINUX host API chỉ nhận kết nối từ máy Linux cục bộ."}, status_code=403)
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
