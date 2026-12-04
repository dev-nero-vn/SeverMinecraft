from __future__ import annotations
import ctypes, json, os, queue, shutil, subprocess, threading, webbrowser
from pathlib import Path
import tkinter as tk
from tkinter import ttk, messagebox

APP = "TideusCraft PC"
ANDROIDBOX_RELEASES = "https://github.com/Wolklaw/AndroidBox/releases/latest"
MC_PACKAGE = "com.mojang.minecraftpe"
PLAY_URL = "https://play.google.com/store/apps/details?id=com.mojang.minecraftpe"
BG, PANEL, CARD = "#0a1019", "#111b29", "#172536"
TEXT, MUTED, GREEN, RED = "#eff5fc", "#9eb0c4", "#62e3b6", "#ff8d8d"

def locate():
    roots = [os.environ.get("LOCALAPPDATA"), os.environ.get("PROGRAMFILES"), os.environ.get("PROGRAMFILES(X86)")]
    gui = cli = None
    for root in filter(None, roots):
        for folder in ("Androidbox", "AndroidBox"):
            base = Path(root) / folder
            for name in ("Androidbox.exe", "AndroidBox.exe"):
                p = base / name
                if p.is_file() and not gui: gui = str(p)
            for name in ("androidbox-cli.exe", "androidbox.exe"):
                p = base / name
                if p.is_file() and not cli: cli = str(p)
    return (gui or shutil.which("Androidbox.exe") or shutil.which("androidbox.exe"),
            cli or shutil.which("androidbox") or shutil.which("androidbox-cli.exe"))

def run_cli(*args, timeout=420):
    _, cli = locate()
    if not cli:
        raise RuntimeError("Chưa tìm thấy AndroidBox CLI. Hãy cài AndroidBox từ nút Tải AndroidBox rồi mở lại TideusCraft PC.")
    p = subprocess.run([cli, *args], capture_output=True, text=True, encoding="utf-8", errors="replace",
                       timeout=timeout, creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
    if p.returncode:
        raise RuntimeError((p.stderr or p.stdout or "Lệnh AndroidBox thất bại.").strip())
    return p.stdout

class App:
    def __init__(self, root):
        self.root = root
        root.title(APP); root.geometry("850x590"); root.minsize(790, 540); root.configure(bg=BG)
        self.q = queue.Queue(); self.busy = False; self.instance = tk.StringVar()
        self.status = tk.StringVar(value="Đang kiểm tra AndroidBox…")
        self.detail = tk.StringVar()
        self.ui(); self.refresh(); root.after(150, self.poll)

    def label(self, parent, text, size=10, color=TEXT, bold=False):
        return tk.Label(parent, text=text, bg=parent.cget("bg"), fg=color,
                        font=("Segoe UI", size, "bold" if bold else "normal"), anchor="w", justify="left")

    def button(self, parent, text, command, primary=False):
        return tk.Button(parent, text=text, command=command, bg="#174237" if primary else "#213147",
                         fg="#62e3b6" if primary else TEXT, activebackground="#2a554a",
                         activeforeground=TEXT, relief="flat", bd=0, padx=14, pady=11,
                         font=("Segoe UI", 10, "bold"), cursor="hand2")

    def card(self, parent):
        return tk.Frame(parent, bg=PANEL, highlightbackground="#26394f", highlightthickness=1)

    def ui(self):
        head = tk.Frame(self.root, bg=BG); head.pack(fill="x", padx=26, pady=(22, 14))
        self.label(head, "TIDEUS", 11, GREEN, True).pack(anchor="w")
        self.label(head, "CRAFT PC", 26, TEXT, True).pack(anchor="w", pady=(2, 0))
        self.label(head, "Minecraft Bedrock Android trên Windows", 10, MUTED).pack(anchor="w", pady=(3, 0))
        self.button(head, "Tải AndroidBox ↗", lambda: webbrowser.open(ANDROIDBOX_RELEASES)).pack(side="right", pady=8)

        stat = self.card(self.root); stat.pack(fill="x", padx=26, pady=(0, 13))
        self.label(stat, "TRẠNG THÁI", 9, MUTED, True).pack(anchor="w", padx=17, pady=(12, 3))
        self.status_label = tk.Label(stat, textvariable=self.status, bg=PANEL, fg=GREEN,
                                     font=("Segoe UI", 12, "bold"), anchor="w")
        self.status_label.pack(fill="x", padx=17)
        tk.Label(stat, textvariable=self.detail, bg=PANEL, fg=MUTED, font=("Segoe UI", 9),
                 anchor="w", justify="left", wraplength=780).pack(fill="x", padx=17, pady=(3, 12))

        body = tk.Frame(self.root, bg=BG); body.pack(fill="both", expand=True, padx=26)
        left, right = self.card(body), self.card(body)
        left.pack(side="left", fill="both", expand=True, padx=(0, 7))
        right.pack(side="left", fill="both", expand=True, padx=(7, 0))
        self.label(left, "01  •  MÁY ANDROID", 9, GREEN, True).pack(anchor="w", padx=17, pady=(16, 7))
        self.label(left, "Chọn máy ảo", 16, TEXT, True).pack(anchor="w", padx=17)
        self.label(left, "Trong AndroidBox, tạo máy Android có Google Play. Tên gợi ý: Minecraft.",
                   9, MUTED).pack(anchor="w", padx=17, pady=(5, 13))
        style = ttk.Style(); style.theme_use("clam")
        style.configure("Tideus.TCombobox", fieldbackground=CARD, background=CARD, foreground=TEXT, arrowcolor=GREEN, padding=8)
        self.combo = ttk.Combobox(left, textvariable=self.instance, state="readonly", style="Tideus.TCombobox")
        self.combo.pack(fill="x", padx=17, pady=(0, 10))
        row = tk.Frame(left, bg=PANEL); row.pack(fill="x", padx=17, pady=(0, 17))
        self.button(row, "Làm mới", self.refresh).pack(side="left")
        self.button(row, "Mở AndroidBox", self.open_manager, True).pack(side="right")

        self.label(right, "02  •  MINECRAFT", 9, GREEN, True).pack(anchor="w", padx=17, pady=(16, 7))
        self.label(right, "Chơi Minecraft", 16, TEXT, True).pack(anchor="w", padx=17)
        self.label(right, "Cài game từ Google Play bằng tài khoản đã mua Minecraft Android.",
                   9, MUTED).pack(anchor="w", padx=17, pady=(5, 13))
        self.button(right, "▶  CHẠY MINECRAFT", self.play, True).pack(fill="x", padx=17, pady=(0, 9))
        self.button(right, "Mở trang Minecraft trên Google Play", self.open_store).pack(fill="x", padx=17, pady=(0, 9))
        self.button(right, "Dừng máy Android", self.stop).pack(fill="x", padx=17, pady=(0, 17))

        foot = self.card(self.root); foot.pack(fill="x", padx=26, pady=(13, 18))
        self.label(foot, "YÊU CẦU", 9, GREEN, True).pack(anchor="w", padx=17, pady=(10, 3))
        self.label(foot, "Windows 10/11 64-bit, bật ảo hóa CPU; AndroidBox khuyến nghị khoảng 8 GB RAM trở lên. "
                   "TideusCraft không chứa Minecraft và chưa xác minh game trên mọi cấu hình PC.",
                   9, MUTED).pack(anchor="w", padx=17, pady=(0, 11))

    def set_status(self, title, detail="", color=GREEN):
        self.status.set(title); self.detail.set(detail); self.status_label.configure(fg=color)

    def background(self, task):
        if self.busy: return
        self.busy = True; self.set_status("Đang xử lý…", "Vui lòng đợi lệnh hoàn tất.", "#f6ca76")
        def worker():
            try: self.q.put(("done", task()))
            except Exception as e: self.q.put(("error", str(e)))
        threading.Thread(target=worker, daemon=True).start()

    def refresh(self):
        if self.busy: return
        if not locate()[1]:
            self.combo["values"] = []
            self.set_status("Chưa cài AndroidBox", "TideusCraft là launcher; cần AndroidBox làm máy Android bên dưới.", "#f6ca76")
            return
        self.busy = True; self.set_status("Đang đọc danh sách máy Android…", "", "#f6ca76")
        def worker():
            try:
                data = json.loads(run_cli("list", "--json", timeout=45) or "[]")
                self.q.put(("instances", data if isinstance(data, list) else []))
            except Exception as e: self.q.put(("error", str(e)))
        threading.Thread(target=worker, daemon=True).start()

    def poll(self):
        try:
            while True:
                kind, value = self.q.get_nowait(); self.busy = False
                if kind == "instances":
                    names = [str(x.get("name", "")) for x in value]
                    self.combo["values"] = names
                    if self.instance.get() not in names: self.instance.set(names[0] if names else "")
                    self.set_status(f"Đã tìm thấy {len(names)} máy Android" if names else "Chưa có máy Android",
                                    "Chọn máy rồi nhấn Chạy Minecraft." if names else
                                    "Mở AndroidBox → tạo máy Android có Google Play → cài Minecraft → quay lại Làm mới.",
                                    GREEN if names else "#f6ca76")
                elif kind == "done":
                    self.set_status(str(value)); self.refresh()
                else:
                    self.set_status("Chưa thể hoàn tất", str(value), RED)
                    messagebox.showerror(APP, str(value), parent=self.root)
        except queue.Empty: pass
        self.root.after(150, self.poll)

    def open_manager(self):
        gui, _ = locate()
        if gui:
            try:
                subprocess.Popen([gui])
                self.set_status("Đã mở AndroidBox", "Tạo Android 16 có Google Play, đăng nhập Play Store và cài Minecraft.")
                return
            except OSError as e: messagebox.showerror(APP, str(e), parent=self.root); return
        webbrowser.open(ANDROIDBOX_RELEASES)
        self.set_status("Đã mở trang AndroidBox", "Cài AndroidBox rồi mở lại TideusCraft PC.", "#f6ca76")

    def selected(self):
        name = self.instance.get().strip()
        if not name: raise RuntimeError("Chưa có máy Android. Mở AndroidBox, tạo máy có Google Play rồi bấm Làm mới.")
        return name

    def play(self):
        name = self.instance.get().strip()
        if not name:
            self.open_manager()
            messagebox.showinfo(APP, "Tạo máy Android có Google Play và cài Minecraft trước nhé.", parent=self.root)
            return
        def task():
            run_cli("start", name, timeout=420)
            apps = {x.strip() for x in run_cli("apps", name, timeout=60).splitlines()}
            if MC_PACKAGE not in apps:
                raise RuntimeError("Minecraft chưa được cài trên máy ảo. Mở Google Play trong AndroidBox, đăng nhập tài khoản đã mua Minecraft Android, cài game rồi thử lại.")
            run_cli("launch", name, MC_PACKAGE, timeout=60)
            return f"Đã gửi lệnh mở Minecraft trên máy {name}."
        self.background(task)

    def open_store(self):
        try: name = self.selected()
        except Exception as e:
            messagebox.showinfo(APP, str(e), parent=self.root); self.open_manager(); return
        def task():
            run_cli("start", name, timeout=420)
            run_cli("shell", name, "am", "start", "-a", "android.intent.action.VIEW", "-d", PLAY_URL, timeout=60)
            return "Đã mở trang Minecraft trên Google Play."
        self.background(task)

    def stop(self):
        try: name = self.selected()
        except Exception as e: messagebox.showinfo(APP, str(e), parent=self.root); return
        self.background(lambda: (run_cli("stop", name, timeout=180), f"Đã dừng máy {name}.")[1])

def main():
    if os.name != "nt": raise SystemExit("TideusCraft PC hiện dành cho Windows 10/11 64-bit.")
    root = tk.Tk(); App(root); root.mainloop()

if __name__ == "__main__": main()
