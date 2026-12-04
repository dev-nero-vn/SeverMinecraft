from __future__ import annotations

import asyncio
import contextlib
import importlib
import io
import json
import os
import secrets
import socket
import sys
import time
from pathlib import Path
from urllib.parse import quote
from typing import Any

from fastapi import FastAPI, File, Header, HTTPException, Request, UploadFile, WebSocket, WebSocketDisconnect
from fastapi.responses import FileResponse, Response
from pydantic import BaseModel, Field
from starlette.concurrency import run_in_threadpool
from PIL import Image
import qrcode
from qrcode.image.svg import SvgPathImage

APP_DIR = Path(__file__).resolve().parent
STATIC_DIR = APP_DIR / "static"
DATA_DIR = Path(os.environ.get("LOCALAPPDATA") or (Path.home() / ".local" / "share")) / "Zayvrix"
DATA_DIR.mkdir(parents=True, exist_ok=True)
TOKEN_PATH = DATA_DIR / "host-token.json"
try:
    AUTH_TOKEN = json.loads(TOKEN_PATH.read_text("utf-8"))["token"]
except Exception:
    AUTH_TOKEN = secrets.token_urlsafe(40)
    TOKEN_PATH.write_text(json.dumps({"token": AUTH_TOKEN}), encoding="utf-8")
PAIR_PIN = f"{secrets.randbelow(1_000_000):06d}"

BOX_SOURCE = os.environ.get("TIDEUS_ANDROIDBOX_SOURCE", "").strip()
if not BOX_SOURCE:
    candidates = [
        DATA_DIR / "Androidbox-src",
        Path.home() / ".local" / "share" / "Zayvrix" / "Androidbox-src",
    ]
    BOX_SOURCE = next((str(p) for p in candidates if (p / "androidbox" / "__init__.py").is_file()), "")

_BOX: dict[str, Any] | None = None
_SESSIONS: dict[str, "LiveSession"] = {}
_METRICS: dict[str, tuple[float, int, int]] = {}
_PAIR_TRIES: dict[str, int] = {}
app = FastAPI(title="Zayvrix Host", version="0.5.0")


def box_modules() -> dict[str, Any]:
    global _BOX
    if _BOX is not None:
        return _BOX
    if not BOX_SOURCE or not (Path(BOX_SOURCE) / "androidbox" / "__init__.py").is_file():
        raise RuntimeError("Không tìm thấy mã nguồn AndroidBox. Hãy chạy install-host.ps1.")
    source = str(Path(BOX_SOURCE).resolve())
    if source not in sys.path:
        sys.path.insert(0, source)
    names = ("bridge", "cli", "emulator", "instances", "installer", "paths")
    _BOX = {name: importlib.import_module(f"androidbox.{name}") for name in names}
    return _BOX


def require_token(authorization: str | None) -> None:
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(401, "Cần ghép nối với mã trên cửa sổ Zayvrix Host.")
    if not secrets.compare_digest(authorization[7:].strip(), AUTH_TOKEN):
        raise HTTPException(401, "Mã truy cập không hợp lệ. Hãy ghép nối lại.")


def current_instances():
    return box_modules()["instances"].load()


def find_instance(vm_id: str):
    found = next((item for item in current_instances() if item.id == vm_id), None)
    if found is None:
        raise HTTPException(404, "Không tìm thấy máy ảo.")
    return found


def vm_state(instance) -> str:
    machine = box_modules()["emulator"].Emulator(instance)
    if not machine.running():
        return "off"
    try:
        return "online" if machine.booted() else "booting"
    except Exception:
        return "booting"


def vm_payload(instance) -> dict[str, Any]:
    return {
        "id": instance.id, "name": instance.name, "state": vm_state(instance),
        "android": getattr(instance, "android", instance.api), "api": instance.api,
        "cores": instance.cores, "ram_mb": instance.ram, "disk_gb": instance.disk,
        "width": instance.width, "height": instance.height, "density": instance.density,
        "autostart": bool(instance.autostart), "group": instance.group,
        "network_profile": instance.network or "Theo mạng Host",
    }


def start_vm_sync(vm_id: str) -> dict[str, Any]:
    box = box_modules()
    instance = find_instance(vm_id)
    if instance.real:
        raise RuntimeError("Đây không phải Android VM.")
    if not box["installer"].runnable(instance.api):
        raise RuntimeError("Android image chưa có. Mở AndroidBox trên PC và chọn Download and install một lần.")
    machine = box["emulator"].Emulator(instance)
    if not machine.running():
        machine = box["cli"].start_here(instance)
    box["cli"].wait_until([instance], box["cli"].booted, 300, "đã khởi động")
    machine = box["emulator"].Emulator(instance)
    box["cli"].after_boot(machine)
    return vm_payload(instance)


def stop_vm_sync(vm_id: str) -> dict[str, Any]:
    instance = find_instance(vm_id)
    session = _SESSIONS.pop(vm_id, None)
    if session:
        session.close()
    machine = box_modules()["emulator"].Emulator(instance)
    if machine.running():
        machine.stop()
    return vm_payload(instance)


def adb_run(instance, *args: str, timeout: int = 12) -> tuple[int, str]:
    box = box_modules()
    command = [str(box["paths"].ADB), "-s", instance.serial, *args]
    return box["emulator"].run(command, timeout=timeout)


def guest_net_bytes(instance) -> tuple[int, int]:
    code, output = adb_run(instance, "shell", "cat", "/proc/net/dev", timeout=8)
    if code != 0:
        raise RuntimeError("Không đọc được bộ đếm mạng trong Android.")
    rx = tx = 0
    for line in output.splitlines():
        if ":" not in line:
            continue
        interface, values = line.split(":", 1)
        if interface.strip() == "lo":
            continue
        columns = values.split()
        if len(columns) >= 9:
            try:
                rx += int(columns[0])
                tx += int(columns[8])
            except ValueError:
                pass
    return rx, tx


def metrics_sync(vm_id: str) -> dict[str, Any]:
    instance = find_instance(vm_id)
    if vm_state(instance) != "online":
        return {"ping_ms": None, "download_mbps": 0, "upload_mbps": 0, "sampled": False}
    now = time.monotonic()
    rx, tx = guest_net_bytes(instance)
    old = _METRICS.get(vm_id)
    down = up = 0.0
    if old:
        old_time, old_rx, old_tx = old
        elapsed = max(0.1, now - old_time)
        down = max(0, rx - old_rx) * 8 / elapsed / 1_000_000
        up = max(0, tx - old_tx) * 8 / elapsed / 1_000_000
    code, output = adb_run(instance, "shell", "ping", "-c", "1", "-W", "1", "1.1.1.1", timeout=5)
    import re
    match = re.search(r"time[=<]([\d.]+)\s*ms", output) if code == 0 else None
    ping = float(match.group(1)) if match else None
    _METRICS[vm_id] = (now, rx, tx)
    return {
        "ping_ms": round(ping, 1) if ping is not None else None,
        "download_mbps": round(down, 2), "upload_mbps": round(up, 2),
        "sampled": old is not None,
    }


def host_info() -> dict[str, Any]:
    import shutil
    try:
        box = box_modules()
        ready = True
        error = ""
        home = str(box["paths"].HOME)
        sdk_ready = box["paths"].EMULATOR.exists()
    except Exception as exc:
        ready, sdk_ready, home, error = False, False, "", str(exc)
    try:
        probe = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        probe.connect(("1.1.1.1", 80))
        host_ip = probe.getsockname()[0]
        probe.close()
    except OSError:
        host_ip = "127.0.0.1"
    try:
        usage = shutil.disk_usage(Path(home).anchor if home else str(DATA_DIR))
        free, total = usage.free, usage.total
    except OSError:
        free = total = 0
    return {
        "name": socket.gethostname(), "ip": host_ip, "androidbox_ready": ready,
        "sdk_ready": sdk_ready, "error": error, "data_home": home,
        "free_gb": round(free / 1024**3, 1), "total_gb": round(total / 1024**3, 1),
        "max_instances": 16,
    }


class CreateVM(BaseModel):
    name: str = Field(min_length=1, max_length=28)
    cores: int = Field(default=2, ge=1, le=8)
    ram_mb: int = Field(default=3072, ge=2048, le=8192)
    disk_gb: int = Field(default=32, ge=16, le=128)
    width: int = Field(default=720, ge=320, le=1920)
    height: int = Field(default=1280, ge=320, le=2400)
    density: int = Field(default=320, ge=120, le=640)


class PairRequest(BaseModel):
    pin: str = Field(min_length=6, max_length=6)


class AutoStartRequest(BaseModel):
    enabled: bool


def make_vm_sync(spec: CreateVM) -> dict[str, Any]:
    box = box_modules()
    items = box["instances"].load()
    if len(items) >= len(box["instances"].CONSOLE_PORTS):
        raise RuntimeError("AndroidBox hỗ trợ tối đa 16 cấu hình máy ảo.")
    api = box["installer"].DEFAULT_API
    if not box["installer"].runnable(api):
        raise RuntimeError("Chưa có Android image. Mở AndroidBox và chọn Download and install trước.")
    item = box["instances"].create(
        items, spec.name.strip(), api=api, cores=spec.cores, ram=spec.ram_mb,
        disk=spec.disk_gb, width=spec.width, height=spec.height, density=spec.density,
    )
    return vm_payload(item)


class LiveSession:
    def __init__(self, instance, quality: int):
        box = box_modules()
        machine = box["emulator"].Emulator(instance)
        if not machine.running() or not machine.booted():
            raise RuntimeError("Máy chưa khởi động xong.")
        token = machine.grpc_token()
        if not token:
            raise RuntimeError("Không lấy được mã stream gRPC.")
        self.instance = instance
        self.bridge = box["bridge"].Bridge(instance.grpc_port, token)
        self.loop = asyncio.get_running_loop()
        self.clients: set[asyncio.Queue[bytes]] = set()
        self.latest_size = (instance.width, instance.height)
        self.closed = False
        max_width = max(360, min(1080, quality))
        scale = min(1.0, max_width / max(instance.width, 1))
        self.bridge.watch(max(1, int(instance.width * scale)),
                          max(1, int(instance.height * scale)), self.on_frame)

    def on_frame(self, data: bytes, width: int, height: int, rotation: int, depth: int):
        try:
            pixels = Image.frombytes("RGBX" if depth == 4 else "RGB", (width, height), data).convert("RGB")
            self.latest_size = (width, height)
            stream = io.BytesIO()
            pixels.save(stream, format="JPEG", quality=68)
            self.loop.call_soon_threadsafe(self.publish, stream.getvalue())
        except Exception:
            return

    def publish(self, payload: bytes):
        for target in tuple(self.clients):
            if target.full():
                with contextlib.suppress(asyncio.QueueEmpty):
                    target.get_nowait()
            with contextlib.suppress(asyncio.QueueFull):
                target.put_nowait(payload)

    def close(self):
        if not self.closed:
            self.closed = True
            self.bridge.close()


@app.get("/")
async def home():
    return FileResponse(STATIC_DIR / "index.html")


@app.get("/zayvrix.svg")
async def favicon():
    return FileResponse(STATIC_DIR / "zayvrix.svg", media_type="image/svg+xml")


@app.get("/manifest.webmanifest")
async def manifest():
    return FileResponse(STATIC_DIR / "manifest.webmanifest", media_type="application/manifest+json")


def pairing_details() -> dict[str, str]:
    host = host_info()["ip"]
    host_url = f"http://{host}:8765"
    deep_link = f"zayvrix://connect?host={quote(host_url, safe='')}&pin={PAIR_PIN}"
    return {"host_url": host_url, "pin": PAIR_PIN, "deep_link": deep_link}


@app.get("/api/pairing")
async def get_pairing_details():
    return pairing_details()


@app.get("/pairing.svg")
async def pairing_qr():
    details = pairing_details()
    qr = qrcode.QRCode(
        version=None,
        error_correction=qrcode.constants.ERROR_CORRECT_M,
        box_size=8,
        border=3,
    )
    qr.add_data(details["deep_link"])
    qr.make(fit=True)
    image = qr.make_image(image_factory=SvgPathImage)
    stream = io.BytesIO()
    image.save(stream)
    return Response(
        content=stream.getvalue(),
        media_type="image/svg+xml",
        headers={"Cache-Control": "no-store"},
    )


@app.get("/api/host")
async def get_host():
    return await run_in_threadpool(host_info)


@app.post("/api/pair")
async def pair(data: PairRequest, request: Request):
    peer = request.client.host if request.client else "unknown"
    tries = _PAIR_TRIES.get(peer, 0)
    if tries >= 5:
        raise HTTPException(429, "Đã thử ghép nối quá nhiều lần. Khởi động lại Host để tạo mã mới.")
    if not secrets.compare_digest(data.pin, PAIR_PIN):
        _PAIR_TRIES[peer] = tries + 1
        raise HTTPException(401, "Mã ghép nối không đúng. Kiểm tra mã mới trên máy chủ.")
    _PAIR_TRIES.pop(peer, None)
    return {"token": AUTH_TOKEN}


@app.get("/api/vms")
async def list_vms(authorization: str | None = Header(default=None)):
    require_token(authorization)
    try:
        return {"vms": [vm_payload(item) for item in current_instances()], "max_instances": 16}
    except Exception as exc:
        raise HTTPException(503, str(exc))


@app.post("/api/vms")
async def create_vm(spec: CreateVM, authorization: str | None = Header(default=None)):
    require_token(authorization)
    try:
        return {"vm": await run_in_threadpool(make_vm_sync, spec)}
    except Exception as exc:
        raise HTTPException(400, str(exc))


@app.post("/api/vms/{vm_id}/start")
async def start_vm(vm_id: str, authorization: str | None = Header(default=None)):
    require_token(authorization)
    try:
        return {"vm": await run_in_threadpool(start_vm_sync, vm_id)}
    except Exception as exc:
        raise HTTPException(400, str(exc))


@app.post("/api/vms/{vm_id}/stop")
async def stop_vm(vm_id: str, authorization: str | None = Header(default=None)):
    require_token(authorization)
    try:
        return {"vm": await run_in_threadpool(stop_vm_sync, vm_id)}
    except Exception as exc:
        raise HTTPException(400, str(exc))


@app.delete("/api/vms/{vm_id}")
async def delete_vm(vm_id: str, authorization: str | None = Header(default=None)):
    require_token(authorization)
    try:
        box = box_modules()
        item = find_instance(vm_id)
        session = _SESSIONS.pop(vm_id, None)
        if session:
            session.close()
        machine = box["emulator"].Emulator(item)
        if machine.running():
            await run_in_threadpool(machine.stop)
        items = box["instances"].load()
        box["instances"].forget(items, item)
        await run_in_threadpool(box["instances"].erase, item)
        _METRICS.pop(vm_id, None)
        return {"ok": True}
    except Exception as exc:
        raise HTTPException(400, str(exc))


@app.post("/api/vms/{vm_id}/autostart")
async def set_autostart(vm_id: str, spec: AutoStartRequest,
                        authorization: str | None = Header(default=None)):
    require_token(authorization)
    box = box_modules()
    item = find_instance(vm_id)
    items = box["instances"].load()
    item.autostart = spec.enabled
    for index, current in enumerate(items):
        if current.id == vm_id:
            items[index] = item
            break
    box["instances"].save(items)
    return {"vm": vm_payload(item)}


@app.get("/api/vms/{vm_id}/preview")
async def preview(vm_id: str, authorization: str | None = Header(default=None)):
    require_token(authorization)
    box = box_modules()
    item = find_instance(vm_id)
    machine = box["emulator"].Emulator(item)
    if not machine.running() or not machine.booted():
        raise HTTPException(409, "Máy chưa chạy.")
    token = machine.grpc_token()
    if not token:
        raise HTTPException(503, "Không tìm thấy luồng màn hình.")
    bridge = box["bridge"].Bridge(item.grpc_port, token)
    try:
        payload = await run_in_threadpool(bridge.thumbnail, 360, 640)
        return Response(payload, media_type="image/png", headers={"Cache-Control": "no-store"})
    finally:
        bridge.close()


@app.get("/api/vms/{vm_id}/metrics")
async def metrics(vm_id: str, authorization: str | None = Header(default=None)):
    require_token(authorization)
    try:
        return await run_in_threadpool(metrics_sync, vm_id)
    except Exception as exc:
        raise HTTPException(503, str(exc))


@app.post("/api/vms/{vm_id}/action/{action}")
async def vm_action(vm_id: str, action: str, authorization: str | None = Header(default=None)):
    require_token(authorization)
    item = find_instance(vm_id)
    if vm_state(item) != "online":
        raise HTTPException(409, "Máy chưa sẵn sàng.")
    keys = {"home": "3", "back": "4", "recents": "187", "power": "26",
            "volume-up": "24", "volume-down": "25", "mute": "164", "enter": "66"}
    if action == "rotate":
        box = box_modules()
        machine = box["emulator"].Emulator(item)
        token = machine.grpc_token()
        if not token:
            raise HTTPException(503, "Không có phiên điều khiển.")
        bridge = box["bridge"].Bridge(item.grpc_port, token)
        try:
            await run_in_threadpool(bridge.rotate, (bridge.rotation() + 90) % 360)
        finally:
            bridge.close()
        return {"ok": True}
    if action == "reboot":
        code, output = await run_in_threadpool(adb_run, item, "shell", "reboot", timeout=8)
        if code != 0:
            raise HTTPException(503, output or "Không thể khởi động lại.")
        return {"ok": True}
    if action not in keys:
        raise HTTPException(404, "Lệnh không hỗ trợ.")
    code, output = await run_in_threadpool(adb_run, item, "shell", "input", "keyevent", keys[action])
    if code != 0:
        raise HTTPException(503, output or "Gửi lệnh thất bại.")
    return {"ok": True}


@app.post("/api/vms/{vm_id}/install")
async def install_apk(vm_id: str, file: UploadFile = File(...),
                      authorization: str | None = Header(default=None)):
    require_token(authorization)
    item = find_instance(vm_id)
    if vm_state(item) != "online":
        raise HTTPException(409, "Khởi động máy trước khi cài APK.")
    filename = Path(file.filename or "app.apk").name
    if Path(filename).suffix.lower() != ".apk":
        raise HTTPException(400, "Chỉ nhận tệp .apk.")
    content = await file.read(200 * 1024 * 1024 + 1)
    if len(content) > 200 * 1024 * 1024:
        raise HTTPException(413, "APK vượt quá 200 MB.")
    temp = DATA_DIR / f"upload-{secrets.token_hex(5)}.apk"
    temp.write_bytes(content)
    try:
        code, output = await run_in_threadpool(adb_run, item, "install", "-r", str(temp), timeout=180)
        if code != 0:
            raise HTTPException(400, output or "Cài APK thất bại.")
        return {"ok": True, "message": "Đã cài APK vào máy ảo."}
    finally:
        temp.unlink(missing_ok=True)


@app.websocket("/ws/vms/{vm_id}")
async def vm_stream(websocket: WebSocket, vm_id: str):
    await websocket.accept()
    session = None
    queue = None
    try:
        auth = await asyncio.wait_for(websocket.receive_json(), timeout=15)
        if not secrets.compare_digest(str(auth.get("token", "")), AUTH_TOKEN):
            await websocket.close(code=4401, reason="Unauthorized")
            return
        item = find_instance(vm_id)
        quality = max(360, min(1080, int(auth.get("quality", 720))))
        session = _SESSIONS.get(vm_id)
        if session is None or session.closed:
            session = LiveSession(item, quality)
            _SESSIONS[vm_id] = session
        queue = asyncio.Queue(maxsize=2)
        session.clients.add(queue)

        async def send_frames():
            while True:
                await websocket.send_bytes(await queue.get())

        async def receive_controls():
            while True:
                message = await websocket.receive_json()
                if message.get("type") == "touch":
                    x = min(1.0, max(0.0, float(message.get("x", 0))))
                    y = min(1.0, max(0.0, float(message.get("y", 0))))
                    width, height = session.latest_size
                    down = message.get("phase") != "up"
                    session.bridge.touch((int(message.get("id", 0)), x * width, y * height, down))
                elif message.get("type") == "key":
                    keymap = {"BACK": "4", "HOME": "3", "RECENTS": "187", "ENTER": "66"}
                    key = message.get("key")
                    if key in keymap:
                        await run_in_threadpool(adb_run, item, "shell", "input", "keyevent", keymap[key])

        sender = asyncio.create_task(send_frames())
        receiver = asyncio.create_task(receive_controls())
        done, pending = await asyncio.wait((sender, receiver), return_when=asyncio.FIRST_COMPLETED)
        for task in pending:
            task.cancel()
        for task in done:
            task.result()
    except (WebSocketDisconnect, asyncio.TimeoutError):
        pass
    except HTTPException as exc:
        with contextlib.suppress(Exception):
            await websocket.close(code=4404 if exc.status_code == 404 else 4409, reason=exc.detail)
    except Exception:
        with contextlib.suppress(Exception):
            await websocket.close(code=1011, reason="VM stream error")
    finally:
        if session and queue:
            session.clients.discard(queue)
            if not session.clients:
                session.close()
                _SESSIONS.pop(vm_id, None)


@app.on_event("startup")
async def on_startup():
    print("\\n[Zayvrix] Host đang chạy.")
    print(f"[Zayvrix] Mã ghép nối 6 số: {PAIR_PIN}")
    info = host_info()
    print("[Zayvrix] Dashboard trên PC: http://127.0.0.1:8765")
    print(f"[Zayvrix] Điện thoại cùng Wi-Fi: http://{info['ip']}:8765")
    try:
        items = await run_in_threadpool(current_instances)
        for item in items:
            if item.autostart:
                asyncio.create_task(asyncio.to_thread(start_vm_sync, item.id))
    except Exception as exc:
        print(f"[Zayvrix] AndroidBox chưa sẵn sàng: {exc}")


@app.on_event("shutdown")
async def on_shutdown():
    for session in list(_SESSIONS.values()):
        session.close()
    _SESSIONS.clear()
