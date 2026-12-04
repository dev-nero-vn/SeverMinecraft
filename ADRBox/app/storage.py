from __future__ import annotations

import os
from pathlib import Path, PurePosixPath
from typing import Iterable

DATA_ROOT = Path(os.getenv("ADRBOX_DATA_DIR", "/data")).resolve()
NAMESPACES = {"system-images", "instances", "users", "snapshots", "backups", "shared"}


class UnsafePath(ValueError):
    pass


def ensure_layout() -> None:
    DATA_ROOT.mkdir(parents=True, exist_ok=True)
    for name in sorted(NAMESPACES):
        (DATA_ROOT / name).mkdir(parents=True, exist_ok=True)
    (DATA_ROOT / "metadata").mkdir(parents=True, exist_ok=True)
    (DATA_ROOT / "tmp").mkdir(parents=True, exist_ok=True)


def safe_path(namespace: str, relative_path: str = "") -> Path:
    if namespace not in NAMESPACES:
        raise UnsafePath("Unknown storage namespace")
    if "\x00" in relative_path or "\\" in relative_path:
        raise UnsafePath("Invalid path")
    rel = PurePosixPath(relative_path)
    if rel.is_absolute() or any(part in {"", ".", ".."} for part in rel.parts):
        if relative_path != "":
            raise UnsafePath("Path traversal is not allowed")

    base = (DATA_ROOT / namespace).resolve()
    candidate = (base / Path(*rel.parts)).resolve()
    try:
        candidate.relative_to(base)
    except ValueError as exc:
        raise UnsafePath("Path escapes storage namespace") from exc
    return candidate


def directory_size(root: Path = DATA_ROOT) -> int:
    total = 0
    if not root.exists():
        return 0
    for item in root.rglob("*"):
        try:
            if item.is_file() and not item.is_symlink():
                total += item.stat().st_size
        except OSError:
            continue
    return total


def list_directory(directory: Path) -> list[dict]:
    if not directory.exists():
        return []
    if not directory.is_dir():
        raise NotADirectoryError(str(directory))
    rows = []
    for item in sorted(directory.iterdir(), key=lambda p: (not p.is_dir(), p.name.lower())):
        try:
            stat = item.stat()
        except OSError:
            continue
        rows.append({
            "name": item.name,
            "type": "directory" if item.is_dir() else "file",
            "size_bytes": 0 if item.is_dir() else stat.st_size,
            "modified_unix": int(stat.st_mtime),
        })
    return rows


def allowed_namespaces() -> Iterable[str]:
    return sorted(NAMESPACES)
