from __future__ import annotations

import os
import re
import shutil
import sqlite3
import subprocess
import threading
import time
import uuid
from pathlib import Path
from typing import Any

SUPPORTED_IMAGES = {
    "16": "redroid/redroid:16.0.0_64only-latest",
    "15": "redroid/redroid:15.0.0_64only-latest",
    "14": "redroid/redroid:14.0.0_64only-latest",
}
MAX_BINDER_SLOTS = 6
ADB_BASE_PORT = 5555


class ManagerError(RuntimeError):
    pass


def validate_name(value: str) -> str:
    name = " ".join((value or "").strip().split())
    if not re.fullmatch(r"[A-Za-z][A-Za-z0-9 _.-]{1,27}", name):
        raise ManagerError("Tên máy phải có 2–28 ký tự, bắt đầu bằng chữ và không chứa ký tự đặc biệt.")
    return name


def image_for_version(version: str) -> str:
    try:
        return SUPPORTED_IMAGES[str(version)]
    except KeyError as exc:
        raise ManagerError("Phiên bản Android chưa được hỗ trợ.") from exc


def binder_triplet(slot: int) -> tuple[str, str, str]:
    if slot < 0 or slot >= MAX_BINDER_SLOTS:
        raise ManagerError("Đã vượt số khe binder được cấu hình.")
    first = slot * 3 + 1
    return (f"/dev/binder{first}", f"/dev/binder{first + 1}", f"/dev/binder{first + 2}")


def _run(args: list[str], timeout: int = 12) -> subprocess.CompletedProcess[str]:
    return subprocess.run(
        args,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
        timeout=timeout,
        check=False,
    )


class InstanceManager:
    def __init__(self, state_dir: str | Path | None = None) -> None:
        default_dir = Path.home() / ".local" / "share" / "tideus-linux"
        self.state_dir = Path(state_dir or os.environ.get("TIDEUS_STATE_DIR", default_dir)).expanduser()
        self.instances_dir = self.state_dir / "instances"
        self.state_dir.mkdir(parents=True, exist_ok=True)
        self.instances_dir.mkdir(parents=True, exist_ok=True)
        self.db_path = self.state_dir / "manager.sqlite3"
        self._lock = threading.RLock()
        self._initialise_db()

    def _connect(self) -> sqlite3.Connection:
        connection = sqlite3.connect(self.db_path, timeout=20)
        connection.row_factory = sqlite3.Row
        return connection

    def _initialise_db(self) -> None:
        with self._connect() as db:
            db.execute(
                """
                CREATE TABLE IF NOT EXISTS instances (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL COLLATE NOCASE UNIQUE,
                    android_version TEXT NOT NULL,
                    image TEXT NOT NULL,
                    container_name TEXT NOT NULL UNIQUE,
                    adb_port INTEGER NOT NULL UNIQUE,
                    binder_slot INTEGER NOT NULL UNIQUE,
                    status TEXT NOT NULL,
                    progress TEXT NOT NULL DEFAULT '',
                    last_error TEXT NOT NULL DEFAULT '',
                    created_at INTEGER NOT NULL,
                    updated_at INTEGER NOT NULL
                )
                """
            )

    @staticmethod
    def _row(row: sqlite3.Row) -> dict[str, Any]:
        item = dict(row)
        item["adb_address"] = f"127.0.0.1:{item['adb_port']}"
        return item

    def _get(self, instance_id: str) -> dict[str, Any] | None:
        with self._connect() as db:
            row = db.execute("SELECT * FROM instances WHERE id = ?", (instance_id,)).fetchone()
        return self._row(row) if row else None

    def _update(self, instance_id: str, **values: Any) -> None:
        if not values:
            return
        values["updated_at"] = int(time.time())
        assignments = ", ".join(f"{key} = ?" for key in values)
        with self._connect() as db:
            db.execute(
                f"UPDATE instances SET {assignments} WHERE id = ?",
                (*values.values(), instance_id),
            )

    def list_instances(self) -> list[dict[str, Any]]:
        with self._connect() as db:
            rows = db.execute("SELECT * FROM instances ORDER BY created_at DESC").fetchall()
        result = [self._row(row) for row in rows]
        for item in result:
            if item["status"] in {"running", "stopped", "starting", "stopping"}:
                actual = self._container_status(item["container_name"])
                if actual == "running" and item["status"] != "running":
                    self._update(item["id"], status="running", progress="Android container đang chạy.")
                    item["status"] = "running"
                elif actual in {"exited", "created"} and item["status"] == "running":
                    self._update(item["id"], status="stopped", progress="Máy Android đã tắt.")
                    item["status"] = "stopped"
                elif actual == "missing":
                    self._update(item["id"], status="error", last_error="Không tìm thấy container trên Docker host.")
                    item["status"] = "error"
                    item["last_error"] = "Không tìm thấy container trên Docker host."
        return result

    def host_summary(self) -> dict[str, Any]:
        docker = shutil.which("docker") is not None
        docker_ok = False
        docker_message = "Chưa cài Docker CLI."
        if docker:
            check = _run(["docker", "info", "--format", "{{.ServerVersion}}"])
            docker_ok = check.returncode == 0
            docker_message = check.stdout.strip() if docker_ok else "Docker chưa chạy hoặc tài khoản hiện tại chưa có quyền truy cập."
        binder_available = self.available_binder_slots()
        adb_ok = shutil.which("adb") is not None
        scrcpy_ok = shutil.which("scrcpy") is not None
        display_ok = bool(os.environ.get("WAYLAND_DISPLAY") or os.environ.get("DISPLAY"))
        memory_total, memory_available = self._memory_bytes()
        return {
            "os": " ".join(filter(None, [self._read_os_name(), os.uname().machine if hasattr(os, "uname") else ""])),
            "cpu_count": os.cpu_count() or 1,
            "memory_total": memory_total,
            "memory_available": memory_available,
            "docker_ok": docker_ok,
            "docker_message": docker_message,
            "binder_slots": binder_available,
            "adb_ok": adb_ok,
            "scrcpy_ok": scrcpy_ok,
            "display_ok": display_ok,
            "max_instances": min(MAX_BINDER_SLOTS, binder_available),
            "ready": docker_ok and binder_available > 0,
        }

    @staticmethod
    def _memory_bytes() -> tuple[int, int]:
        total = 0
        available = 0
        try:
            for line in Path("/proc/meminfo").read_text(encoding="utf-8").splitlines():
                key, _, raw = line.partition(":")
                value = int(raw.strip().split()[0]) * 1024
                if key == "MemTotal":
                    total = value
                elif key == "MemAvailable":
                    available = value
        except (OSError, ValueError, IndexError):
            pass
        return total, available

    @staticmethod
    def _read_os_name() -> str:
        try:
            for line in Path("/etc/os-release").read_text(encoding="utf-8").splitlines():
                if line.startswith("PRETTY_NAME="):
                    return line.split("=", 1)[1].strip().strip('"')
        except OSError:
            pass
        return "Linux"

    @staticmethod
    def available_binder_slots() -> int:
        available = 0
        for slot in range(MAX_BINDER_SLOTS):
            if all(Path(device).exists() for device in binder_triplet(slot)):
                available += 1
            else:
                break
        return available

    @staticmethod
    def _container_status(container_name: str) -> str:
        if shutil.which("docker") is None:
            return "missing"
        try:
            result = _run(["docker", "inspect", "--format", "{{.State.Status}}", container_name])
        except (OSError, subprocess.TimeoutExpired):
            return "unknown"
        if result.returncode != 0:
            message = result.stdout.lower()
            if "no such object" in message or "no such container" in message:
                return "missing"
            return "unknown"
        status = result.stdout.strip().lower()
        return status if status in {"created", "running", "paused", "restarting", "removing", "exited", "dead"} else "unknown"

    def create_instance(self, name: str, android_version: str) -> dict[str, Any]:
        clean_name = validate_name(name)
        image = image_for_version(android_version)
        host = self.host_summary()
        if not host["docker_ok"]:
            raise ManagerError(host["docker_message"] + " Hãy chạy bước thiết lập Linux host một lần.")
        if host["binder_slots"] < 1:
            raise ManagerError(
                "Linux host chưa có bộ binder riêng cho Android. Chạy scripts/setup-host.sh; "
                "nếu binder đã nạp trước khi cấu hình, hãy khởi động lại Linux."
            )

        with self._lock, self._connect() as db:
            duplicate = db.execute("SELECT 1 FROM instances WHERE name = ?", (clean_name,)).fetchone()
            if duplicate:
                raise ManagerError("Tên máy này đã được sử dụng.")
            used_slots = {
                int(row["binder_slot"])
                for row in db.execute("SELECT binder_slot FROM instances").fetchall()
            }
            slot = next((i for i in range(min(MAX_BINDER_SLOTS, host["binder_slots"])) if i not in used_slots), None)
            if slot is None:
                raise ManagerError("Đã dùng hết số khe Android độc lập mà Linux host hiện có.")
            used_ports = {
                int(row["adb_port"])
                for row in db.execute("SELECT adb_port FROM instances").fetchall()
            }
            port = next((ADB_BASE_PORT + i for i in range(100) if ADB_BASE_PORT + i not in used_ports), None)
            if port is None:
                raise ManagerError("Không còn cổng ADB nội bộ trống.")
            instance_id = uuid.uuid4().hex[:12]
            container_name = f"tideus-android-{instance_id}"
            now = int(time.time())
            db.execute(
                """
                INSERT INTO instances
                (id, name, android_version, image, container_name, adb_port, binder_slot,
                 status, progress, last_error, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'preparing', 'Đang chuẩn bị tải Android image…', '', ?, ?)
                """,
                (instance_id, clean_name, str(android_version), image, container_name, port, slot, now, now),
            )

        worker = threading.Thread(target=self._provision, args=(instance_id,), name=f"Tideus-create-{instance_id}", daemon=True)
        worker.start()
        return self._get(instance_id) or {}

    def _provision(self, instance_id: str) -> None:
        item = self._get(instance_id)
        if not item:
            return
        try:
            self._update(instance_id, progress=f"Đang tải {item['image']} từ Docker Hub…")
            pull = subprocess.Popen(
                ["docker", "pull", item["image"]],
                stdout=subprocess.PIPE,
                stderr=subprocess.STDOUT,
                text=True,
                bufsize=1,
            )
            tail = ""
            assert pull.stdout is not None
            for line in pull.stdout:
                clean = line.strip()
                if clean:
                    tail = clean[-240:]
                    self._update(instance_id, progress=tail)
            result = pull.wait(timeout=1800)
            if result != 0:
                raise ManagerError(tail or "Không tải được Android image từ Docker Hub.")

            data_dir = self.instances_dir / instance_id / "data"
            data_dir.mkdir(parents=True, exist_ok=True)
            binder, hwbinder, vndbinder = binder_triplet(int(item["binder_slot"]))
            port = int(item["adb_port"])
            args = [
                "docker", "run", "--detach", "--privileged",
                "--name", item["container_name"],
                "--hostname", item["container_name"],
                "--restart", "unless-stopped",
                "--label", "app.tideus.manager=tideus-linux",
                "--label", f"app.tideus.instance={instance_id}",
                "--log-opt", "max-size=10m",
                "--log-opt", "max-file=3",
                "--shm-size", "512m",
                "--device", f"{binder}:/dev/binder",
                "--device", f"{hwbinder}:/dev/hwbinder",
                "--device", f"{vndbinder}:/dev/vndbinder",
                "--volume", f"{data_dir}:/data",
                "--publish", f"127.0.0.1:{port}:5555",
                item["image"],
                "androidboot.redroid_width=720",
                "androidboot.redroid_height=1280",
                "androidboot.redroid_dpi=320",
                "androidboot.redroid_fps=30",
                "androidboot.use_memfd=1",
                "androidboot.redroid_gpu_mode=guest",
            ]
            run = _run(args, timeout=120)
            if run.returncode != 0:
                raise ManagerError(run.stdout.strip() or "Docker không tạo được Android container.")
            self._update(
                instance_id,
                status="running",
                progress="Android container đã được tạo. Chạm vào thẻ máy để mở màn hình.",
                last_error="",
            )
        except Exception as exc:
            self._update(instance_id, status="error", progress="Tạo máy thất bại.", last_error=str(exc)[:800])

    def start_instance(self, instance_id: str) -> dict[str, Any]:
        item = self._get(instance_id)
        if not item:
            raise ManagerError("Không tìm thấy máy Android.")
        status = self._container_status(item["container_name"])
        if status == "missing":
            raise ManagerError("Container Android không còn tồn tại. Hãy xóa thẻ lỗi và tạo máy mới.")
        if status != "running":
            result = _run(["docker", "start", item["container_name"]], timeout=60)
            if result.returncode != 0:
                raise ManagerError(result.stdout.strip() or "Không khởi động được Android container.")
        self._update(instance_id, status="running", progress="Android container đang chạy.", last_error="")
        return self._get(instance_id) or {}

    def stop_instance(self, instance_id: str) -> dict[str, Any]:
        item = self._get(instance_id)
        if not item:
            raise ManagerError("Không tìm thấy máy Android.")
        status = self._container_status(item["container_name"])
        if status == "running":
            result = _run(["docker", "stop", "--time", "12", item["container_name"]], timeout=30)
            if result.returncode != 0:
                raise ManagerError(result.stdout.strip() or "Không dừng được Android container.")
        self._update(instance_id, status="stopped", progress="Máy Android đã tắt.")
        return self._get(instance_id) or {}

    def delete_instance(self, instance_id: str) -> None:
        item = self._get(instance_id)
        if not item:
            raise ManagerError("Không tìm thấy máy Android.")
        if item["status"] == "preparing":
            raise ManagerError("Máy đang tải Android image. Đợi tạo xong rồi hãy xóa để tránh mất dữ liệu.")
        result = _run(["docker", "rm", "--force", item["container_name"]], timeout=60)
        if result.returncode != 0 and "No such container" not in result.stdout:
            raise ManagerError(result.stdout.strip() or "Không xóa được Android container.")
        target = (self.instances_dir / instance_id).resolve()
        if target.parent != self.instances_dir.resolve():
            raise ManagerError("Đường dẫn dữ liệu máy không hợp lệ.")
        shutil.rmtree(target, ignore_errors=True)
        with self._connect() as db:
            db.execute("DELETE FROM instances WHERE id = ?", (instance_id,))

    def open_instance(self, instance_id: str) -> dict[str, Any]:
        item = self._get(instance_id)
        if not item:
            raise ManagerError("Không tìm thấy máy Android.")
        if item["status"] == "preparing":
            raise ManagerError("Máy đang tải Android image và chuẩn bị dữ liệu. Chờ trạng thái chuyển sang Đang chạy rồi mở máy.")
        if item["status"] == "error":
            raise ManagerError(item["last_error"] or "Máy Android đang có lỗi. Xem thông báo trên thẻ máy.")
        host = self.host_summary()
        if not host["adb_ok"]:
            raise ManagerError("Chưa cài Android Platform Tools (adb) trên Linux host.")
        if not host["scrcpy_ok"]:
            raise ManagerError("Chưa cài scrcpy trên Linux host.")
        if not host["display_ok"]:
            raise ManagerError("Không tìm thấy phiên đồ họa Wayland/X11. Hãy chạy manager từ terminal trong màn hình Linux.")
        item = self.start_instance(instance_id)
        self._update(instance_id, progress="Đang kết nối ADB và mở màn hình Android…", last_error="")
        worker = threading.Thread(
            target=self._open_screen,
            args=(instance_id, int(item["adb_port"]), item["name"]),
            name=f"Tideus-open-{instance_id}",
            daemon=True,
        )
        worker.start()
        return self._get(instance_id) or {}

    def _open_screen(self, instance_id: str, port: int, name: str) -> None:
        serial = f"127.0.0.1:{port}"
        try:
            connect = _run(["adb", "connect", serial], timeout=15)
            if connect.returncode != 0:
                raise ManagerError(connect.stdout.strip() or "ADB không kết nối được.")
            ready = False
            deadline = time.monotonic() + 240
            while time.monotonic() < deadline:
                check = _run(["adb", "-s", serial, "shell", "getprop", "sys.boot_completed"], timeout=8)
                if check.returncode == 0 and check.stdout.strip() == "1":
                    ready = True
                    break
                time.sleep(3)
            if not ready:
                raise ManagerError("Android chưa hoàn tất khởi động. Thử chạm Mở máy lại sau ít phút.")
            process = subprocess.Popen(
                [
                    "scrcpy", "--serial", serial,
                    "--window-title", f"TIDEUS LINUX · {name}",
                    "--max-size", "1280",
                    "--video-bit-rate", "8M",
                ],
                stdin=subprocess.DEVNULL,
                stdout=subprocess.DEVNULL,
                stderr=subprocess.PIPE,
                text=True,
                start_new_session=True,
            )
            time.sleep(0.35)
            if process.poll() is not None:
                detail = process.stderr.read().strip() if process.stderr else ""
                raise ManagerError(detail or "scrcpy không mở được cửa sổ Android.")
            self._update(instance_id, progress="Đã mở màn hình Android trong cửa sổ scrcpy.", last_error="")
        except Exception as exc:
            self._update(instance_id, progress="Không mở được màn hình Android.", last_error=str(exc)[:800])
