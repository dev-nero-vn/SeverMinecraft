from __future__ import annotations

import asyncio
import hashlib
import hmac
import json
import os
import re
import secrets
import shutil
import socket
import subprocess
import threading
import time
import urllib.parse
import urllib.request
import zipfile
from collections import deque
from pathlib import Path
from typing import Any

import psutil
import yaml
from fastapi import Depends, FastAPI, File, Header, HTTPException, UploadFile
from fastapi.responses import JSONResponse
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel, Field

APP_DIR = Path(__file__).resolve().parent
DATA_DIR = APP_DIR / "data"
SERVER_DIR = DATA_DIR / "server"
BACKUP_DIR = DATA_DIR / "backups"
STATIC_DIR = APP_DIR / "static"
CONFIG_PATH = DATA_DIR / "manager.json"
LOG_PATH = DATA_DIR / "manager.log"
USER_AGENT = "LangXekoServerManager/0.1 (https://github.com/dev-nero-vn/SeverMinecraft)"
MAX_UPLOAD = 128 * 1024 * 1024

for folder in (DATA_DIR, SERVER_DIR, BACKUP_DIR, STATIC_DIR):
    folder.mkdir(parents=True, exist_ok=True)

def password_digest(password: str, salt_hex: str) -> str:
    return hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), bytes.fromhex(salt_hex), 240_000).hex()

def load_settings() -> dict[str, Any]:
    if CONFIG_PATH.exists():
        try:
            data = json.loads(CONFIG_PATH.read_text(encoding="utf-8"))
            data.setdefault("server_type", "paper")
            data.setdefault("game_version", "latest")
            data.setdefault("ram_gb", 4)
            data.setdefault("server_port", 25565)
            data.setdefault("bedrock_port", 19132)
            data.setdefault("max_players", 2147483647)
            data.setdefault("motd", "Lang Xeko - Minecraft Server")
            data.setdefault("eula_accepted", False)
            data.setdefault("auto_start_server", False)
            data.setdefault("bridge_installed", False)
            return data
        except (OSError, ValueError):
            pass

    initial_password = secrets.token_urlsafe(12)
    salt = secrets.token_hex(16)
    data = {
        "password_salt": salt,
        "password_hash": password_digest(initial_password, salt),
        "server_type": "paper",
        "game_version": "latest",
        "ram_gb": 4,
        "server_port": 25565,
        "bedrock_port": 19132,
        "max_players": 2147483647,
        "motd": "Lang Xeko - Minecraft Server",
        "eula_accepted": False,
        "auto_start_server": False,
        "bridge_installed": False,
    }
    save_settings(data)
    print("\n" + "=" * 58)
    print("LANG XEKO SERVER MANAGER - MAT KHAU QUAN TRI LAN DAU")
    print(initial_password)
    print("Hay luu mat khau nay. Ban co the doi trong muc Cai dat.")
    print("=" * 58 + "\n")
    return data

def save_settings(data: dict[str, Any]) -> None:
    CONFIG_PATH.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")

SETTINGS = load_settings()
SESSIONS: dict[str, float] = {}
LOGS: deque[str] = deque(maxlen=600)
PROCESS: subprocess.Popen[str] | None = None
PROCESS_LOCK = threading.RLock()

app = FastAPI(title="Lang Xeko Server Manager", version="0.1.0")

class LoginBody(BaseModel):
    password: str = Field(min_length=1, max_length=200)

class StartBody(BaseModel):
    accept_eula: bool = False

class CommandBody(BaseModel):
    command: str = Field(min_length=1, max_length=300)

class InstallServerBody(BaseModel):
    server_type: str = Field(pattern="^(paper|fabric)$")
    version: str = Field(default="latest", max_length=30)

class SettingsBody(BaseModel):
    ram_gb: int | None = Field(default=None, ge=1, le=128)
    server_port: int | None = Field(default=None, ge=1, le=65535)
    bedrock_port: int | None = Field(default=None, ge=1, le=65535)
    max_players: int | None = Field(default=None, ge=1, le=2147483647)
    motd: str | None = Field(default=None, max_length=120)
    auto_start_server: bool | None = None

class ModrinthInstallBody(BaseModel):
    project_id: str = Field(min_length=1, max_length=100)
    kind: str = Field(pattern="^(plugin|mod)$")

class PasswordBody(BaseModel):
    current_password: str = Field(min_length=1, max_length=200)
    new_password: str = Field(min_length=10, max_length=200)

def require_auth(authorization: str | None = Header(default=None)) -> None:
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="Bạn cần đăng nhập.")
    token = authorization[7:].strip()
    expiry = SESSIONS.get(token)
    if not expiry or expiry < time.time():
        SESSIONS.pop(token, None)
        raise HTTPException(status_code=401, detail="Phiên đăng nhập hết hạn. Hãy đăng nhập lại.")
    SESSIONS[token] = time.time() + 12 * 60 * 60

def verify_password(password: str) -> bool:
    candidate = password_digest(password, SETTINGS["password_salt"])
    return hmac.compare_digest(candidate, SETTINGS["password_hash"])

def http_json(url: str) -> Any:
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT, "Accept": "application/json"})
    with urllib.request.urlopen(request, timeout=30) as response:
        return json.loads(response.read().decode("utf-8"))

def download_to(url: str, target: Path, allowed_suffixes: tuple[str, ...] = (".jar",)) -> None:
    parsed = urllib.parse.urlparse(url)
    host = (parsed.hostname or "").lower()
    allowed = (
        host == "fill.papermc.io"
        or host.endswith(".papermc.io")
        or host == "meta.fabricmc.net"
        or host == "download.geysermc.org"
        or host.endswith(".modrinth.com")
    )
    if parsed.scheme != "https" or not allowed:
        raise HTTPException(status_code=400, detail="Nguồn tải không nằm trong danh sách an toàn.")
    target.parent.mkdir(parents=True, exist_ok=True)
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    temp = target.with_suffix(target.suffix + ".part")
    total = 0
    try:
        with urllib.request.urlopen(request, timeout=180) as response, temp.open("wb") as out:
            while True:
                chunk = response.read(1024 * 1024)
                if not chunk:
                    break
                total += len(chunk)
                if total > 700 * 1024 * 1024:
                    raise HTTPException(status_code=413, detail="Tệp tải vượt quá giới hạn 700 MB.")
                out.write(chunk)
        if target.suffix.lower() not in allowed_suffixes or total == 0:
            raise HTTPException(status_code=400, detail="Tệp tải không hợp lệ.")
        temp.replace(target)
    except Exception:
        temp.unlink(missing_ok=True)
        raise

def install_paper(version: str) -> tuple[str, str]:
    project = http_json("https://fill.papermc.io/v3/projects/paper")
    if version == "latest":
        versions = []
        for group_versions in project.get("versions", {}).values():
            if isinstance(group_versions, list):
                versions.extend(group_versions)
        if not versions:
            raise RuntimeError("PaperMC không trả về phiên bản khả dụng.")
        version = versions[0]
    builds = http_json(f"https://fill.papermc.io/v3/projects/paper/versions/{urllib.parse.quote(version)}/builds")
    stable = next((item for item in builds if item.get("channel") == "STABLE"), None)
    if not stable:
        raise RuntimeError(f"Không tìm thấy bản Paper ổn định cho Minecraft {version}.")
    download = stable.get("downloads", {}).get("server:default", {}).get("url")
    if not download:
        raise RuntimeError("PaperMC không trả về liên kết server.jar.")
    download_to(download, SERVER_DIR / "server.jar")
    return version, "server.jar"

def install_fabric(version: str) -> tuple[str, str]:
    games = http_json("https://meta.fabricmc.net/v2/versions/game")
    if version == "latest":
        stable = next((item for item in games if item.get("stable") is True), None)
        if not stable:
            raise RuntimeError("Fabric không tìm thấy phiên bản Minecraft ổn định.")
        version = stable["version"]
    if not any(item.get("version") == version for item in games):
        raise RuntimeError(f"Fabric không có metadata cho Minecraft {version}.")
    loaders = http_json(f"https://meta.fabricmc.net/v2/versions/loader/{urllib.parse.quote(version)}")
    installers = http_json("https://meta.fabricmc.net/v2/versions/installer")
    if not loaders or not installers:
        raise RuntimeError("Không tải được metadata Fabric.")
    loader_version = loaders[0]["loader"]["version"]
    installer_version = next((item["version"] for item in installers if item.get("stable")), installers[0]["version"])
    url = (
        "https://meta.fabricmc.net/v2/versions/loader/"
        + urllib.parse.quote(version)
        + "/" + urllib.parse.quote(loader_version)
        + "/" + urllib.parse.quote(installer_version)
        + "/server/jar"
    )
    download_to(url, SERVER_DIR / "fabric-server-launch.jar")
    (SERVER_DIR / "mods").mkdir(exist_ok=True)
    return version, "fabric-server-launch.jar"

def read_properties() -> dict[str, str]:
    path = SERVER_DIR / "server.properties"
    values: dict[str, str] = {}
    if path.exists():
        for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
            line = line.strip()
            if not line or line.startswith("#") or "=" not in line:
                continue
            key, value = line.split("=", 1)
            values[key.strip()] = value.strip()
    return values

def write_properties() -> None:
    path = SERVER_DIR / "server.properties"
    values = read_properties()
    values.update({
        "server-ip": "",
        "server-port": str(SETTINGS["server_port"]),
        "max-players": str(SETTINGS["max_players"]),
        "motd": str(SETTINGS["motd"]).replace("\n", " ")[:120],
        "online-mode": "true",
        "enable-query": "false",
    })
    path.write_text("\n".join(f"{key}={value}" for key, value in values.items()) + "\n", encoding="utf-8")

def local_ipv4() -> list[str]:
    found: set[str] = set()
    try:
        for addresses in psutil.net_if_addrs().values():
            for item in addresses:
                if item.family == socket.AF_INET:
                    ip = item.address
                    if not ip.startswith(("127.", "169.254.")):
                        found.add(ip)
    except Exception:
        pass
    if not found:
        try:
            found.add(socket.gethostbyname(socket.gethostname()))
        except OSError:
            pass
    return sorted(found)

def server_jar() -> Path:
    name = "fabric-server-launch.jar" if SETTINGS["server_type"] == "fabric" else "server.jar"
    return SERVER_DIR / name

def append_log(line: str) -> None:
    LOGS.append(line)
    try:
        with LOG_PATH.open("a", encoding="utf-8") as file:
            file.write(line + "\n")
    except OSError:
        pass

def pump_output(proc: subprocess.Popen[str]) -> None:
    if proc.stdout is None:
        return
    for line in iter(proc.stdout.readline, ""):
        append_log(line.rstrip("\r\n"))
    proc.stdout.close()

def required_java_major() -> int:
    version = str(SETTINGS.get("game_version", "latest"))
    if version == "latest":
        return 25
    match = re.match(r"^(\\d+)\\.(\\d+)(?:\\.(\\d+))?", version)
    if not match:
        return 25
    major, minor, patch = (int(match.group(1)), int(match.group(2)), int(match.group(3) or 0))
    if major >= 26:
        return 25
    if major == 1 and (minor >= 21 or (minor == 20 and patch >= 5)):
        return 21
    if major == 1 and minor >= 17:
        return 17
    return 8


def java_runtime_major(java: str) -> int:
    completed = subprocess.run([java, "-version"], capture_output=True, text=True, timeout=10)
    output = (completed.stdout or "") + (completed.stderr or "")
    match = re.search(r'version "\s*(?:1\.)?(\d+)', output)
    if not match:
        raise RuntimeError("Không đọc được phiên bản Java. Hãy cài JDK 17/21/25 phù hợp.")
    return int(match.group(1))


def start_server() -> dict[str, Any]:
    global PROCESS
    with PROCESS_LOCK:
        if PROCESS is not None and PROCESS.poll() is None:
            return {"ok": True, "message": "Server đang chạy."}
        if not server_jar().is_file():
            raise RuntimeError("Chưa cài server. Hãy cài Paper hoặc Fabric trước.")
        java = shutil.which("java")
        if not java:
            raise RuntimeError("Không tìm thấy Java trong PATH. Hãy cài Java phù hợp với phiên bản Minecraft rồi mở lại ứng dụng.")
        required_java = required_java_major()
        installed_java = java_runtime_major(java)
        if installed_java < required_java:
            raise RuntimeError(
                f"Minecraft {SETTINGS['game_version']} cần Java {required_java} trở lên; "
                f"máy hiện có Java {installed_java}. Hãy cài đúng phiên bản Java rồi khởi động lại."
            )
        available_ram_gb = psutil.virtual_memory().total // (1024 ** 3)
        if int(SETTINGS["ram_gb"]) > max(1, available_ram_gb - 1):
            raise RuntimeError(
                f"Bạn đang cấp {SETTINGS['ram_gb']} GB cho server nhưng máy chỉ có khoảng "
                f"{available_ram_gb} GB RAM tổng. Hãy giảm RAM server để chừa bộ nhớ cho Windows."
            )
        if not SETTINGS.get("eula_accepted"):
            raise RuntimeError("Bạn cần đọc và đồng ý Minecraft EULA trong bảng điều khiển trước khi chạy.")
        (SERVER_DIR / "eula.txt").write_text("eula=true\n", encoding="utf-8")
        write_properties()
        args = [
            java, "-Xms1G", f"-Xmx{int(SETTINGS['ram_gb'])}G",
            "-jar", server_jar().name, "nogui"
        ]
        flags = getattr(subprocess, "CREATE_NEW_PROCESS_GROUP", 0) if os.name == "nt" else 0
        PROCESS = subprocess.Popen(
            args, cwd=SERVER_DIR, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
            stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace",
            bufsize=1, creationflags=flags
        )
        threading.Thread(target=pump_output, args=(PROCESS,), daemon=True).start()
        append_log("Lang Xeko Server Manager: đã gửi lệnh khởi động server.")
        return {"ok": True, "message": "Đã khởi động tiến trình server."}

def stop_server() -> dict[str, Any]:
    global PROCESS
    with PROCESS_LOCK:
        proc = PROCESS
    if proc is None or proc.poll() is not None:
        return {"ok": True, "message": "Server hiện không chạy."}
    try:
        if proc.stdin:
            proc.stdin.write("stop\n")
            proc.stdin.flush()
        try:
            proc.wait(timeout=35)
        except subprocess.TimeoutExpired:
            proc.terminate()
            try:
                proc.wait(timeout=8)
            except subprocess.TimeoutExpired:
                proc.kill()
        append_log("Lang Xeko Server Manager: server đã dừng.")
    except OSError as exc:
        raise RuntimeError(f"Không thể dừng server: {exc}") from exc
    return {"ok": True, "message": "Đã dừng server."}

def server_running() -> bool:
    return PROCESS is not None and PROCESS.poll() is None

def require_stopped() -> None:
    if server_running():
        raise HTTPException(status_code=409, detail="Hãy tắt server trước khi cài, xóa hoặc cập nhật tệp.")

@app.get("/api/health")
def health():
    return {"ok": True, "name": "Lang Xeko Server Manager", "version": "0.1.0"}

@app.post("/api/login")
def login(body: LoginBody):
    if not verify_password(body.password):
        raise HTTPException(status_code=401, detail="Sai mật khẩu quản trị.")
    token = secrets.token_urlsafe(32)
    SESSIONS[token] = time.time() + 12 * 60 * 60
    return {"token": token, "expires_in": 43200}

@app.post("/api/password")
def change_password(body: PasswordBody, _: None = Depends(require_auth)):
    if not verify_password(body.current_password):
        raise HTTPException(status_code=401, detail="Mật khẩu hiện tại không đúng.")
    salt = secrets.token_hex(16)
    SETTINGS["password_salt"] = salt
    SETTINGS["password_hash"] = password_digest(body.new_password, salt)
    save_settings(SETTINGS)
    SESSIONS.clear()
    return {"ok": True, "message": "Đã đổi mật khẩu. Hãy đăng nhập lại."}

@app.get("/api/status")
def status(_: None = Depends(require_auth)):
    java = shutil.which("java")
    ips = local_ipv4()
    jar = server_jar()
    return {
        "running": server_running(),
        "installed": jar.is_file(),
        "server_type": SETTINGS["server_type"],
        "game_version": SETTINGS["game_version"],
        "java_available": bool(java),
        "java_path": java or "",
        "ips": ips,
        "java_port": SETTINGS["server_port"],
        "bedrock_port": SETTINGS["bedrock_port"],
        "java_addresses": [f"{ip}:{SETTINGS['server_port']}" for ip in ips],
        "bedrock_addresses": [f"{ip}:{SETTINGS['bedrock_port']}" for ip in ips],
        "ram_gb": SETTINGS["ram_gb"],
        "max_players": SETTINGS["max_players"],
        "auto_start_server": SETTINGS["auto_start_server"],
        "bridge_installed": SETTINGS.get("bridge_installed", False),
        "eula_accepted": SETTINGS["eula_accepted"],
        "web_port": 8787,
        "online_players_limit_is_host_configured": True,
    }

@app.post("/api/server/install")
async def install_server(body: InstallServerBody, _: None = Depends(require_auth)):
    require_stopped()
    try:
        version, jar = await asyncio.to_thread(
            install_paper if body.server_type == "paper" else install_fabric, body.version
        )
        SETTINGS["server_type"] = body.server_type
        SETTINGS["game_version"] = version
        SETTINGS["bridge_installed"] = False
        save_settings(SETTINGS)
        (SERVER_DIR / "plugins").mkdir(exist_ok=True)
        (SERVER_DIR / "mods").mkdir(exist_ok=True)
        write_properties()
        return {"ok": True, "message": f"Đã tải {body.server_type} cho Minecraft {version}.", "jar": jar}
    except HTTPException:
        raise
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"Cài server thất bại: {exc}") from exc

@app.post("/api/server/start")
async def start(body: StartBody, _: None = Depends(require_auth)):
    if body.accept_eula:
        SETTINGS["eula_accepted"] = True
        save_settings(SETTINGS)
    try:
        return await asyncio.to_thread(start_server)
    except Exception as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc

@app.post("/api/server/stop")
async def stop(_: None = Depends(require_auth)):
    try:
        return await asyncio.to_thread(stop_server)
    except Exception as exc:
        raise HTTPException(status_code=500, detail=str(exc)) from exc

@app.post("/api/server/restart")
async def restart(_: None = Depends(require_auth)):
    try:
        await asyncio.to_thread(stop_server)
        await asyncio.sleep(2)
        return await asyncio.to_thread(start_server)
    except Exception as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc

@app.get("/api/settings")
def get_settings(_: None = Depends(require_auth)):
    safe = {key: value for key, value in SETTINGS.items() if key not in ("password_salt", "password_hash")}
    return safe

@app.put("/api/settings")
def update_settings(body: SettingsBody, _: None = Depends(require_auth)):
    data = body.model_dump(exclude_none=True)
    if "motd" in data:
        data["motd"] = data["motd"].replace("\r", " ").replace("\n", " ").strip()[:120]
    SETTINGS.update(data)
    save_settings(SETTINGS)
    if (SERVER_DIR / "server.properties").exists():
        write_properties()
    return {"ok": True, "message": "Đã lưu cấu hình. Một số thay đổi cần khởi động lại server."}

@app.get("/api/logs")
def logs(limit: int = 160, _: None = Depends(require_auth)):
    limit = max(1, min(limit, 500))
    current = list(LOGS)[-limit:]
    if not current and LOG_PATH.exists():
        current = LOG_PATH.read_text(encoding="utf-8", errors="replace").splitlines()[-limit:]
    return {"lines": current}

@app.post("/api/console")
def console(body: CommandBody, _: None = Depends(require_auth)):
    if "\n" in body.command or "\r" in body.command:
        raise HTTPException(status_code=400, detail="Mỗi lần chỉ gửi một lệnh.")
    if not server_running() or PROCESS is None or PROCESS.stdin is None:
        raise HTTPException(status_code=409, detail="Server chưa chạy.")
    try:
        PROCESS.stdin.write(body.command.strip() + "\n")
        PROCESS.stdin.flush()
        return {"ok": True}
    except OSError as exc:
        raise HTTPException(status_code=500, detail=str(exc)) from exc

@app.post("/api/bridge/install")
async def bridge_install(_: None = Depends(require_auth)):
    require_stopped()
    try:
        if SETTINGS["server_type"] == "paper":
            geyser_url = "https://download.geysermc.org/v2/projects/geyser/versions/latest/builds/latest/downloads/spigot"
            floodgate_url = "https://download.geysermc.org/v2/projects/floodgate/versions/latest/builds/latest/downloads/spigot"
            folder = SERVER_DIR / "plugins"
        else:
            geyser_url = "https://download.geysermc.org/v2/projects/geyser/versions/latest/builds/latest/downloads/fabric"
            floodgate_url = "https://download.geysermc.org/v2/projects/floodgate/versions/latest/builds/latest/downloads/fabric"
            folder = SERVER_DIR / "mods"
        folder.mkdir(exist_ok=True)
        await asyncio.to_thread(download_to, geyser_url, folder / "Geyser.jar")
        await asyncio.to_thread(download_to, floodgate_url, folder / "Floodgate.jar")
        SETTINGS["bridge_installed"] = True
        save_settings(SETTINGS)
        return {"ok": True, "message": "Đã cài Geyser và Floodgate. Hãy chạy server một lần để tạo cấu hình, sau đó bấm Áp dụng cấu hình Bedrock."}
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"Cài Geyser/Floodgate thất bại: {exc}") from exc

@app.post("/api/bridge/configure")
def bridge_configure(_: None = Depends(require_auth)):
    if SETTINGS["server_type"] == "paper":
        paths = [SERVER_DIR / "plugins" / "Geyser-Spigot" / "config.yml", SERVER_DIR / "plugins" / "Geyser" / "config.yml"]
    else:
        paths = [SERVER_DIR / "config" / "Geyser-Fabric" / "config.yml"]
    config_path = next((p for p in paths if p.exists()), None)
    if not config_path:
        raise HTTPException(status_code=409, detail="Chưa có cấu hình Geyser. Hãy khởi động server một lần, chờ Geyser tạo config.yml, rồi bấm lại.")
    try:
        data = yaml.safe_load(config_path.read_text(encoding="utf-8")) or {}
        data.setdefault("bedrock", {})["port"] = int(SETTINGS["bedrock_port"])
        data["bedrock"]["address"] = "0.0.0.0"
        data["bedrock"]["clone-remote-port"] = False
        data.setdefault("remote", {})["address"] = "auto"
        data["remote"]["port"] = int(SETTINGS["server_port"])
        data.setdefault("remote", {})["auth-type"] = "floodgate"
        config_path.write_text(yaml.safe_dump(data, sort_keys=False, allow_unicode=True), encoding="utf-8")
        return {"ok": True, "message": "Đã đặt Geyser nghe Bedrock và dùng Floodgate. Hãy khởi động lại server."}
    except Exception as exc:
        raise HTTPException(status_code=500, detail=f"Không thể ghi cấu hình Geyser: {exc}") from exc

def modrinth_facets(kind: str, server_type: str) -> list[list[str]]:
    if kind == "plugin" and server_type == "paper":
        return [["project_type:plugin"], ["categories:paper"]]
    if kind == "mod" and server_type == "fabric":
        return [["project_type:mod"], ["categories:fabric"], ["environment:server_only", "environment:server_only_client_optional", "environment:client_and_server"]]
    raise HTTPException(status_code=400, detail="Loại tệp này không phù hợp với server core đang cài.")

@app.get("/api/modrinth/search")
def modrinth_search(query: str, kind: str = "plugin", _: None = Depends(require_auth)):
    if not query.strip():
        raise HTTPException(status_code=400, detail="Nhập tên plugin hoặc mod cần tìm.")
    facets = json.dumps(modrinth_facets(kind, SETTINGS["server_type"]))
    params = urllib.parse.urlencode({"query": query[:100], "limit": 12, "facets": facets, "index": "relevance"})
    try:
        data = http_json("https://api.modrinth.com/v2/search?" + params)
        hits = [{
            "project_id": item.get("project_id"),
            "title": item.get("title"),
            "description": item.get("description"),
            "downloads": item.get("downloads"),
            "icon_url": item.get("icon_url"),
            "slug": item.get("slug"),
        } for item in data.get("hits", [])]
        return {"hits": hits}
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"Tìm kiếm Modrinth thất bại: {exc}") from exc

@app.post("/api/modrinth/install")
async def modrinth_install(body: ModrinthInstallBody, _: None = Depends(require_auth)):
    require_stopped()
    loaders = ["paper", "spigot"] if body.kind == "plugin" else ["fabric"]
    expected_dir = "plugins" if body.kind == "plugin" else "mods"
    if (body.kind == "plugin" and SETTINGS["server_type"] != "paper") or (body.kind == "mod" and SETTINGS["server_type"] != "fabric"):
        raise HTTPException(status_code=400, detail="Hãy chọn đúng loại server core trước.")
    try:
        params: dict[str, str] = {"loaders": json.dumps(loaders)}
        if SETTINGS["game_version"] != "latest":
            params["game_versions"] = json.dumps([SETTINGS["game_version"]])
        url = "https://api.modrinth.com/v2/project/" + urllib.parse.quote(body.project_id) + "/version?" + urllib.parse.urlencode(params)
        versions = await asyncio.to_thread(http_json, url)
        if not versions:
            raise RuntimeError("Không có phiên bản tương thích với server hiện tại.")
        version = versions[0]
        files = version.get("files", [])
        selected = next((item for item in files if item.get("primary")), files[0] if files else None)
        if not selected:
            raise RuntimeError("Phiên bản này không có tệp tải.")
        filename = Path(selected.get("filename", "plugin.jar")).name
        if not filename.lower().endswith(".jar"):
            raise RuntimeError("Tệp chính không phải .jar.")
        target = SERVER_DIR / expected_dir / filename
        await asyncio.to_thread(download_to, selected["url"], target)
        return {"ok": True, "message": f"Đã cài {filename}. Khởi động lại server để tải plugin/mod.", "filename": filename}
    except HTTPException:
        raise
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"Cài từ Modrinth thất bại: {exc}") from exc

@app.get("/api/files")
def list_files(_: None = Depends(require_auth)):
    folder_name = "plugins" if SETTINGS["server_type"] == "paper" else "mods"
    folder = SERVER_DIR / folder_name
    folder.mkdir(exist_ok=True)
    return {"folder": folder_name, "files": [
        {"name": item.name, "size": item.stat().st_size, "modified": item.stat().st_mtime}
        for item in sorted(folder.glob("*.jar")) if item.is_file()
    ]}

@app.post("/api/files/upload")
async def upload_file(file: UploadFile = File(...), _: None = Depends(require_auth)):
    require_stopped()
    filename = Path(file.filename or "").name
    if not filename.lower().endswith(".jar") or filename in ("", ".", ".."):
        raise HTTPException(status_code=400, detail="Chỉ nhận tệp .jar.")
    content = await file.read(MAX_UPLOAD + 1)
    if len(content) > MAX_UPLOAD:
        raise HTTPException(status_code=413, detail="Tệp vượt quá 128 MB.")
    folder_name = "plugins" if SETTINGS["server_type"] == "paper" else "mods"
    folder = SERVER_DIR / folder_name
    folder.mkdir(exist_ok=True)
    target = folder / re.sub(r"[^A-Za-z0-9._ -]", "_", filename)
    target.write_bytes(content)
    return {"ok": True, "message": f"Đã tải {target.name} lên {folder_name}."}

@app.delete("/api/files/{filename}")
def delete_file(filename: str, _: None = Depends(require_auth)):
    require_stopped()
    safe_name = Path(filename).name
    folder = "plugins" if SETTINGS["server_type"] == "paper" else "mods"
    target = SERVER_DIR / folder / safe_name
    if target.suffix.lower() != ".jar" or not target.is_file():
        raise HTTPException(status_code=404, detail="Không tìm thấy tệp .jar.")
    target.unlink()
    return {"ok": True, "message": f"Đã xóa {safe_name}."}

@app.post("/api/backups")
async def create_backup(_: None = Depends(require_auth)):
    require_stopped()
    if not any(SERVER_DIR.iterdir()):
        raise HTTPException(status_code=400, detail="Chưa có dữ liệu server để sao lưu.")
    name = time.strftime("backup-%Y%m%d-%H%M%S.zip")
    target = BACKUP_DIR / name
    def make_zip():
        with zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED, compresslevel=3) as archive:
            for item in SERVER_DIR.rglob("*"):
                if item.is_file() and not any(part in {"logs", "cache", ".fabric"} for part in item.parts):
                    archive.write(item, item.relative_to(SERVER_DIR))
    await asyncio.to_thread(make_zip)
    return {"ok": True, "name": name, "size": target.stat().st_size}

@app.get("/api/backups")
def list_backups(_: None = Depends(require_auth)):
    return {"backups": [
        {"name": item.name, "size": item.stat().st_size, "modified": item.stat().st_mtime}
        for item in sorted(BACKUP_DIR.glob("*.zip"), reverse=True)
    ]}

@app.get("/api/backups/{filename}")
def download_backup(filename: str, _: None = Depends(require_auth)):
    safe_name = Path(filename).name
    target = BACKUP_DIR / safe_name
    if not target.is_file() or target.suffix.lower() != ".zip":
        raise HTTPException(status_code=404, detail="Không tìm thấy bản sao lưu.")
    from fastapi.responses import FileResponse
    return FileResponse(target, filename=safe_name, media_type="application/zip")

@app.on_event("startup")
async def auto_start():
    if SETTINGS.get("auto_start_server") and SETTINGS.get("eula_accepted") and server_jar().is_file():
        try:
            await asyncio.to_thread(start_server)
        except Exception as exc:
            append_log(f"Không thể tự chạy server lúc mở ứng dụng: {exc}")

app.mount("/", StaticFiles(directory=str(STATIC_DIR), html=True), name="web")
