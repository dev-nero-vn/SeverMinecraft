# -*- coding: utf-8 -*-
"""GTA SAN CONTROL - offline guide and launcher for classic GTA San Andreas PC.
Python standard-library GUI; build with PyInstaller on Windows (see build.bat).
"""
from __future__ import annotations

import json
import os
import subprocess
import sys
import webbrowser
from pathlib import Path
import tkinter as tk
from tkinter import ttk, filedialog, messagebox

APP_NAME = "GTA SAN CONTROL"
APP_VERSION = "1.0.0"
BG = "#101216"
PANEL = "#191d24"
PANEL2 = "#202630"
FG = "#f3f5f7"
MUTED = "#a5afba"
ACCENT = "#f2c14e"
GREEN = "#77d69b"
RED = "#e47777"

APP_DIR = Path(os.getenv("APPDATA", str(Path.home()))) / "GTASanControl"
CONFIG_FILE = APP_DIR / "settings.json"

CHEATS = [
    {"category":"Nhân vật & trạng thái", "name":"Đầy máu, giáp và tiền", "code":"HESOYAM", "effect":"Hồi đầy thanh máu và giáp, cộng 250.000$ trong game. Nếu CJ đang ngồi trên xe, xe hiện tại cũng được sửa.", "usage":"Khi đang điều khiển CJ trong thế giới mở, gõ liền HESOYAM trên bàn phím. Không cần mở menu hoặc nhấn Enter.", "note":"Có thể nhập lại để nhận thêm tiền và sửa xe. Nên lưu ở một ô save riêng trước khi thử cheat."},
    {"category":"Nhân vật & trạng thái", "name":"Không cần oxy khi lặn", "code":"CVWKXAM", "effect":"Cho CJ khả năng ở dưới nước mà không bị giới hạn oxy theo cách chơi thông thường.", "usage":"Gõ CVWKXAM khi đang chơi. Không cần mở console.", "note":"Hiệu quả trong tình huống lặn; không thay thế việc hoàn thành mục tiêu nhiệm vụ."},
    {"category":"Nhân vật & trạng thái", "name":"Không bị đói", "code":"AEDUWNV", "effect":"Tắt nhu cầu đói của CJ trong gameplay.", "usage":"Gõ AEDUWNV khi đang điều khiển nhân vật.", "note":"Chỉ thay đổi nhu cầu ăn trong trò chơi."},
    {"category":"Mức truy nã", "name":"Giảm mức truy nã", "code":"TURNDOWNTHEHEAT", "effect":"Xóa các sao truy nã hiện tại.", "usage":"Gõ TURNDOWNTHEHEAT trong lúc chơi.", "note":"Có thể hữu ích khi muốn tiếp tục khám phá bản đồ mà không bị truy đuổi."},
    {"category":"Mức truy nã", "name":"Khóa mức truy nã hiện tại", "code":"AEZAKMI", "effect":"Giữ mức truy nã ở trạng thái hiện tại, ngăn mức truy nã tăng theo cách thông thường.", "usage":"Gõ AEZAKMI khi đang chơi.", "note":"Nếu đang có sao truy nã, cheat khóa trạng thái đó chứ không tự xóa sao. Dùng TURNDOWNTHEHEAT trước nếu muốn về 0 sao."},
    {"category":"Thời tiết & thời gian", "name":"Trời nắng", "code":"AFZLLQLL", "effect":"Chuyển thời tiết sang trạng thái nắng.", "usage":"Gõ AFZLLQLL trong gameplay.", "note":"Ảnh hưởng bầu trời và điều kiện thời tiết trong game."},
    {"category":"Thời tiết & thời gian", "name":"Trời mưa", "code":"AUIFRVQS", "effect":"Chuyển thời tiết sang mưa.", "usage":"Gõ AUIFRVQS trong gameplay.", "note":"Một số hiệu ứng hình ảnh có thể khác nhau tùy phiên bản game."},
    {"category":"Thời tiết & thời gian", "name":"Sương mù", "code":"CFVFGMJ", "effect":"Chuyển thời tiết sang sương mù.", "usage":"Gõ CFVFGMJ trong gameplay.", "note":"Tầm nhìn trong thế giới game sẽ giảm do hiệu ứng sương mù."},
    {"category":"Thời tiết & thời gian", "name":"Mưa giông", "code":"MGHXYRM", "effect":"Chuyển thời tiết sang trạng thái giông bão.", "usage":"Gõ MGHXYRM trong gameplay.", "note":"Thời tiết là thay đổi môi trường trong game; không phải hiệu ứng đồ họa của Windows."},
    {"category":"Thời tiết & thời gian", "name":"Bão cát", "code":"CWJXUOC", "effect":"Kích hoạt thời tiết bão cát.", "usage":"Gõ CWJXUOC trong gameplay.", "note":"Hiệu ứng có thể dễ nhận thấy hơn ở khu vực sa mạc."},
    {"category":"Thời tiết & thời gian", "name":"Luôn là nửa đêm", "code":"NIGHTPROWLER", "effect":"Giữ thế giới ở thời gian nửa đêm.", "usage":"Gõ NIGHTPROWLER trong gameplay.", "note":"Dùng lại hoặc tải save sạch nếu muốn trở về nhịp thời gian bình thường."},
    {"category":"Xe & giao thông", "name":"Điều khiển xe chính xác", "code":"STICKLIKEGLUE", "effect":"Tăng độ bám và khả năng điều khiển xe, giúp xe phản hồi ổn định hơn.", "usage":"Gõ STICKLIKEGLUE khi đang chơi.", "note":"Đây là thay đổi vật lý xe trong game; cảm giác lái sẽ khác mặc định."},
    {"category":"Xe & giao thông", "name":"Xe màu hồng", "code":"LLQPFBN", "effect":"Thay đổi màu sắc phần lớn xe cộ giao thông thành tông hồng.", "usage":"Gõ LLQPFBN trong gameplay.", "note":"Thay đổi ngoại hình giao thông, không đổi mẫu xe."},
    {"category":"Xe & giao thông", "name":"Xe màu đen", "code":"IOWDLAC", "effect":"Thay đổi màu sắc phần lớn xe cộ giao thông thành màu đen.", "usage":"Gõ IOWDLAC trong gameplay.", "note":"Thay đổi ngoại hình giao thông, không đổi mẫu xe."},
    {"category":"Xe & giao thông", "name":"Tạo xe limousine Stretch", "code":"KRIJEBR", "effect":"Tạo một xe limousine Stretch gần vị trí người chơi nếu có đủ chỗ.", "usage":"Đứng ở khu vực thoáng rồi gõ KRIJEBR.", "note":"Xe có thể không xuất hiện nếu không gian xung quanh quá chật."},
    {"category":"Xe & giao thông", "name":"Tạo xe golf Caddy", "code":"RZHSUEW", "effect":"Tạo một xe golf Caddy gần vị trí người chơi nếu có đủ chỗ.", "usage":"Đứng ở khu vực thoáng rồi gõ RZHSUEW.", "note":"Không nên đứng sát tường hoặc trong nhà khi tạo xe."},
    {"category":"Xe & giao thông", "name":"Tạo xe tang Romero", "code":"AQTBCODX", "effect":"Tạo xe tang Romero gần vị trí người chơi nếu có đủ chỗ.", "usage":"Đứng ở khu vực thoáng rồi gõ AQTBCODX.", "note":"Nếu xe không xuất hiện, hãy di chuyển ra đường rộng và thử lại."},
    {"category":"Xe & giao thông", "name":"Tạo xe ủi Dozer", "code":"EEGCYXT", "effect":"Tạo xe ủi Dozer gần vị trí người chơi nếu có đủ chỗ.", "usage":"Đứng ở khu vực thoáng rồi gõ EEGCYXT.", "note":"Xe lớn cần khoảng trống; tránh tạo trong hẻm hoặc bên trong công trình."},
    {"category":"Xe & giao thông", "name":"Tạo xe rác Trashmaster", "code":"UBHYZHQ", "effect":"Tạo xe thu gom rác Trashmaster gần vị trí người chơi nếu có đủ chỗ.", "usage":"Đứng ở khu vực thoáng rồi gõ UBHYZHQ.", "note":"Xe lớn cần khoảng trống để xuất hiện."},
    {"category":"Xe & giao thông", "name":"Kỹ năng điều khiển phương tiện tối đa", "code":"VQIMAHA", "effect":"Đưa kỹ năng điều khiển các loại phương tiện của CJ lên mức cao.", "usage":"Gõ VQIMAHA trong gameplay.", "note":"Tác dụng liên quan kỹ năng lái/điều khiển phương tiện, không thay đổi cài đặt đồ họa."},
]

MODS = [
    {"name":"SilentPatch for GTA San Andreas", "type":"Bản vá lỗi / ổn định", "level":"Nên cài trước", "what":"Sửa nhiều lỗi tồn tại trong bản PC cổ điển: một số lỗi chuột, thời gian khung hình, tương thích Windows mới, lỗi hình ảnh và các vấn đề có thể ảnh hưởng quá trình chơi. Không chủ đích thay đổi lối chơi cốt lõi.", "needs":"Bản GTA San Andreas PC classic. Cách nạp plugin khác nhau giữa bản 1.0/Steam và Rockstar Games Launcher; xem đúng hướng dẫn ở trang tác giả.", "install":"1) Thoát game. 2) Tạo bản sao lưu thư mục game. 3) Mở trang tác giả và chọn mục GTA San Andreas. 4) Làm theo mục Setup Instructions cho đúng phiên bản game. 5) Chạy game và kiểm tra trước khi cài thêm mod.", "url":"https://silentsblog.com/mods/gta-sa/", "warning":"Trang tác giả ghi rõ đây là mod cho bản PC classic, không dành cho Definitive Edition. Rockstar Games Launcher có yêu cầu ASI Loader khác với một số bản khác."},
    {"name":"Fusion Fix / Widescreen Fix (classic SA)", "type":"Màn hình rộng & HUD", "level":"Hữu ích cho màn hình 16:9", "what":"Sửa tỷ lệ hình ảnh khi chơi trên màn hình rộng: hỗ trợ độ phân giải hiện đại, căn lại HUD/radar, góc nhìn và khung hình cutscene để hình ảnh không bị kéo dãn.", "needs":"Hướng dẫn classic hiện yêu cầu executable GTA SA 1.0 US; bản Steam/Rockstar có thể cần xử lý tương thích trước. Không dùng hướng dẫn classic cho Definitive Edition.", "install":"1) Sao lưu thư mục game. 2) Đọc phần Installation của tài liệu. 3) Tải gói phát hành từ trang dự án. 4) Giải nén đúng cấu trúc vào thư mục game theo hướng dẫn. 5) Mở game, kiểm tra Options > Display Setup.", "url":"https://github.com/ThirteenAG/WidescreenFixesPack/blob/master/.github/docs/gtasa.md", "warning":"Đừng chép nhầm gói classic vào Definitive Edition. Nếu game không khởi động, gỡ đúng các file vừa thêm rồi thử lại."},
    {"name":"Mod Loader", "type":"Quản lý mod", "level":"Dành cho người muốn cài nhiều mod", "what":"Tạo cách cài/gỡ mod gọn hơn bằng thư mục modloader. Thay vì ghi đè trực tiếp nhiều file gốc, người dùng đặt mod vào thư mục riêng; muốn tắt một mod có thể chuyển hoặc xóa thư mục mod đó.", "needs":"Cần ASI Loader. Mod Loader có thể không tương thích với một số mod cũ hoặc mod thay đổi cùng một tệp; kiểm tra hướng dẫn của từng mod.", "install":"1) Sao lưu thư mục game. 2) Cài ASI Loader tương thích. 3) Tải Mod Loader từ trang dự án. 4) Chép modloader.asi và thư mục modloader vào thư mục game. 5) Tạo thư mục con riêng cho từng mod rồi chép các tệp mod vào đó theo cấu trúc tác giả cung cấp.", "url":"https://github.com/thelink2012/modloader", "warning":"Không trộn file từ nhiều bản mod một cách tùy tiện. Nếu lỗi, tắt mod mới thêm gần nhất để tìm nguyên nhân."},
    {"name":"CLEO 5", "type":"Nền tảng script mở rộng", "level":"Nâng cao", "what":"Thêm môi trường để game chạy các script CLEO do cộng đồng tạo, mở rộng tính năng mà không phải chỉnh trực tiếp các script gốc của game. CLEO là nền tảng; bản thân nó không phải một gói tính năng đơn lẻ.", "needs":"Tài liệu CLEO nêu yêu cầu GTA San Andreas PC v1.0 US và ASI Loader hoặc bản CLEO đi kèm loader tương thích. Các plugin âm thanh có thể cần thư viện BASS phù hợp.", "install":"1) Kiểm tra đúng phiên bản game. 2) Đọc yêu cầu ở trang tài liệu. 3) Chọn gói CLEO phù hợp với ASI Loader đang có. 4) Giải nén vào thư mục game theo cấu trúc hướng dẫn. 5) Chỉ thêm từng script từ nguồn đáng tin cậy và kiểm tra riêng.", "url":"https://cleo.li/docs.html", "warning":"CLEO chỉ là bộ chạy script. Script bên thứ ba có thể không tương thích hoặc gây lỗi; luôn sao lưu save và thư mục game."},
]

RESOURCES = [
    ("Hướng dẫn SilentPatch của tác giả", "https://silentsblog.com/mods/gta-sa/"),
    ("Tài liệu Widescreen Fix classic", "https://github.com/ThirteenAG/WidescreenFixesPack/blob/master/.github/docs/gtasa.md"),
    ("Mod Loader - mã nguồn và hướng dẫn", "https://github.com/thelink2012/modloader"),
    ("CLEO - tài liệu chính thức", "https://cleo.li/docs.html"),
]

class App(tk.Tk):
    def __init__(self):
        super().__init__()
        self.title(f"{APP_NAME}  |  v{APP_VERSION}")
        self.geometry("1180x760")
        self.minsize(980, 650)
        self.configure(bg=BG)
        APP_DIR.mkdir(parents=True, exist_ok=True)
        self.settings = self.load_settings()
        self.game_dir = self.settings.get("game_dir", "")
        self.current_page = "Tổng quan"
        self.selected_cheat = None
        self.selected_mod = None
        self._setup_style()
        self._build_shell()
        self.show_page("Tổng quan")

    def load_settings(self):
        try:
            return json.loads(CONFIG_FILE.read_text(encoding="utf-8"))
        except Exception:
            return {}

    def save_settings(self):
        self.settings["game_dir"] = self.game_dir
        try:
            CONFIG_FILE.write_text(json.dumps(self.settings, ensure_ascii=False, indent=2), encoding="utf-8")
        except OSError as exc:
            messagebox.showerror("Không lưu được", f"Không thể lưu cài đặt: {exc}")

    def _setup_style(self):
        style = ttk.Style(self)
        try:
            style.theme_use("clam")
        except tk.TclError:
            pass
        style.configure("Treeview", background=PANEL, foreground=FG, fieldbackground=PANEL, rowheight=30, borderwidth=0)
        style.configure("Treeview.Heading", background=PANEL2, foreground=ACCENT, font=("Segoe UI", 9, "bold"), relief="flat")
        style.map("Treeview", background=[("selected", "#394658")], foreground=[("selected", FG)])
        style.configure("TCombobox", fieldbackground=PANEL2, background=PANEL2, foreground=FG, arrowcolor=FG)
        style.configure("Vertical.TScrollbar", background=PANEL2, troughcolor=BG, arrowcolor=FG)

    def _build_shell(self):
        header = tk.Frame(self, bg="#0b0d10", height=72)
        header.pack(fill="x")
        header.pack_propagate(False)
        brand = tk.Frame(header, bg="#0b0d10")
        brand.pack(side="left", padx=22, pady=12)
        tk.Label(brand, text="GTA", bg="#0b0d10", fg=ACCENT, font=("Segoe UI", 20, "bold")).pack(side="left")
        tk.Label(brand, text=" SAN CONTROL", bg="#0b0d10", fg=FG, font=("Segoe UI", 20, "bold")).pack(side="left")
        tk.Label(header, text="OFFLINE • MOD GUIDE • CHEAT LIBRARY", bg="#0b0d10", fg=MUTED, font=("Segoe UI", 9, "bold")).pack(side="right", padx=22)

        body = tk.Frame(self, bg=BG)
        body.pack(fill="both", expand=True)
        self.sidebar = tk.Frame(body, bg="#151920", width=205)
        self.sidebar.pack(side="left", fill="y")
        self.sidebar.pack_propagate(False)
        tk.Label(self.sidebar, text="ĐIỀU HƯỚNG", bg="#151920", fg=MUTED, font=("Segoe UI", 8, "bold")).pack(anchor="w", padx=18, pady=(22, 10))
        self.nav_buttons = {}
        for label in ["Tổng quan", "Thư viện lệnh", "Thư viện Mods", "Hướng dẫn", "Cài đặt"]:
            btn = tk.Button(self.sidebar, text=label, anchor="w", command=lambda x=label: self.show_page(x),
                            bg="#151920", fg=FG, activebackground="#29313c", activeforeground=ACCENT,
                            relief="flat", bd=0, padx=18, pady=12, font=("Segoe UI", 10, "bold"), cursor="hand2")
            btn.pack(fill="x", padx=8, pady=2)
            self.nav_buttons[label] = btn
        tk.Frame(self.sidebar, bg="#2a3039", height=1).pack(fill="x", padx=16, pady=18)
        tk.Label(self.sidebar, text="THƯ MỤC GAME", bg="#151920", fg=MUTED, font=("Segoe UI", 8, "bold")).pack(anchor="w", padx=18)
        self.sidebar_path = tk.Label(self.sidebar, text="Chưa chọn thư mục", bg="#151920", fg="#c2cbd5", justify="left", wraplength=165, font=("Segoe UI", 8))
        self.sidebar_path.pack(anchor="w", padx=18, pady=(6, 10))
        tk.Button(self.sidebar, text="Chọn thư mục GTA", command=self.choose_game_dir, bg=ACCENT, fg="#161616", activebackground="#ffda75", relief="flat", bd=0, padx=10, pady=9, font=("Segoe UI", 9, "bold"), cursor="hand2").pack(fill="x", padx=14)
        self.content = tk.Frame(body, bg=BG)
        self.content.pack(side="left", fill="both", expand=True, padx=24, pady=22)
        self.status = tk.Label(self, text="Sẵn sàng • Dữ liệu lệnh và hướng dẫn được lưu offline", anchor="w", bg="#0b0d10", fg=MUTED, padx=16, pady=7, font=("Segoe UI", 8))
        self.status.pack(fill="x", side="bottom")

    def set_status(self, message):
        self.status.config(text=message)

    def game_exe(self):
        if not self.game_dir:
            return None
        root = Path(self.game_dir)
        for name in ("gta_sa.exe", "gta-sa.exe", "GTA-SA.exe"):
            candidate = root / name
            if candidate.is_file():
                return candidate
        return None

    def choose_game_dir(self):
        path = filedialog.askdirectory(title="Chọn thư mục chứa GTA San Andreas")
        if not path:
            return
        root = Path(path)
        exes = [root / n for n in ("gta_sa.exe", "gta-sa.exe", "GTA-SA.exe")]
        if not any(p.is_file() for p in exes):
            messagebox.showwarning("Chưa thấy file game", "Thư mục này không có gta_sa.exe hoặc gta-sa.exe. Hãy chọn đúng thư mục gốc GTA San Andreas (nơi chứa file chạy game).")
            return
        self.game_dir = str(root)
        self.save_settings()
        self.update_game_path()
        self.set_status("Đã nhận diện file chạy GTA San Andreas.")
        if hasattr(self, "path_var"):
            self.path_var.set(self.game_dir)
        if self.current_page == "Tổng quan":
            self.show_page("Tổng quan")

    def update_game_path(self):
        if self.game_dir:
            self.sidebar_path.config(text=self.game_dir)
        else:
            self.sidebar_path.config(text="Chưa chọn thư mục")

    def clear_content(self):
        for child in self.content.winfo_children():
            child.destroy()

    def show_page(self, page):
        self.current_page = page
        for label, btn in self.nav_buttons.items():
            btn.config(bg="#29313c" if label == page else "#151920", fg=ACCENT if label == page else FG)
        self.update_game_path()
        self.clear_content()
        {"Tổng quan": self.page_home, "Thư viện lệnh": self.page_cheats, "Thư viện Mods": self.page_mods,
         "Hướng dẫn": self.page_guide, "Cài đặt": self.page_settings}[page]()

    def title_block(self, title, subtitle):
        tk.Label(self.content, text=title, bg=BG, fg=FG, font=("Segoe UI", 22, "bold")).pack(anchor="w")
        tk.Label(self.content, text=subtitle, bg=BG, fg=MUTED, font=("Segoe UI", 9)).pack(anchor="w", pady=(4, 18))

    def card(self, parent, title, value, note, color=ACCENT):
        f = tk.Frame(parent, bg=PANEL, padx=16, pady=14, highlightthickness=1, highlightbackground="#272e38")
        tk.Label(f, text=title.upper(), bg=PANEL, fg=MUTED, font=("Segoe UI", 8, "bold")).pack(anchor="w")
        tk.Label(f, text=value, bg=PANEL, fg=color, font=("Segoe UI", 18, "bold")).pack(anchor="w", pady=(7, 2))
        tk.Label(f, text=note, bg=PANEL, fg=MUTED, font=("Segoe UI", 8), wraplength=230, justify="left").pack(anchor="w")
        return f

    def page_home(self):
        self.title_block("Trung tâm điều khiển", "Quản lý đường dẫn game, mở game và tra cứu nội dung cheat/mod offline.")
        cards = tk.Frame(self.content, bg=BG)
        cards.pack(fill="x", pady=(0, 18))
        for col in range(3):
            cards.columnconfigure(col, weight=1, uniform="cards")
        exe = self.game_exe()
        self.card(cards, "Trạng thái game", "ĐÃ KẾT NỐI" if exe else "CHƯA CHỌN", "Đã tìm thấy file chạy game." if exe else "Chọn thư mục chứa gta_sa.exe để bật khởi chạy.", GREEN if exe else ACCENT).grid(row=0,column=0,sticky="nsew",padx=(0,8))
        self.card(cards, "Thư viện lệnh", str(len(CHEATS)), "Mã cheat PC classic có giải thích tiếng Việt.").grid(row=0,column=1,sticky="nsew",padx=8)
        self.card(cards, "Thư viện Mods", str(len(MODS)), "Thông tin công dụng, yêu cầu và cách cài.").grid(row=0,column=2,sticky="nsew",padx=(8,0))

        launch = tk.Frame(self.content, bg=PANEL, padx=20, pady=18)
        launch.pack(fill="x", pady=(0,14))
        tk.Label(launch, text="KHỞI CHẠY GTA SAN ANDREAS", bg=PANEL, fg=ACCENT, font=("Segoe UI", 10, "bold")).pack(anchor="w")
        tk.Label(launch, text=self.game_dir or "Chưa đặt đường dẫn game. Hãy chọn thư mục game ở thanh bên.", bg=PANEL, fg=MUTED, font=("Segoe UI", 9), wraplength=760, justify="left").pack(anchor="w", pady=8)
        row = tk.Frame(launch, bg=PANEL)
        row.pack(anchor="w")
        tk.Button(row, text="▶  MỞ GAME", command=self.launch_game, bg=ACCENT, fg="#171717", activebackground="#ffda75", relief="flat", padx=18, pady=10, font=("Segoe UI", 9, "bold"), cursor="hand2").pack(side="left", padx=(0,9))
        tk.Button(row, text="MỞ THƯ MỤC GAME", command=self.open_game_folder, bg=PANEL2, fg=FG, activebackground="#34404d", relief="flat", padx=14, pady=10, font=("Segoe UI", 9, "bold"), cursor="hand2").pack(side="left")

        note = tk.Frame(self.content, bg="#29251b", padx=18, pady=14, highlightthickness=1, highlightbackground="#64522b")
        note.pack(fill="x", pady=(0,14))
        tk.Label(note, text="LƯU Ý TƯƠNG THÍCH", bg="#29251b", fg=ACCENT, font=("Segoe UI", 9, "bold")).pack(anchor="w")
        tk.Label(note, text="Bộ hướng dẫn này dành cho GTA San Andreas PC bản classic. Definitive Edition có cấu trúc và cheat/mod khác. App không tự chèn cheat vào game và không tự cài file mod; bạn xem mô tả, mở nguồn tác giả rồi cài theo đúng phiên bản.", bg="#29251b", fg="#e7ddc7", font=("Segoe UI", 9), wraplength=800, justify="left").pack(anchor="w", pady=(6,0))

        quick = tk.Frame(self.content, bg=BG)
        quick.pack(fill="x")
        tk.Label(quick, text="TRUY CẬP NHANH", bg=BG, fg=FG, font=("Segoe UI", 10, "bold")).pack(anchor="w", pady=(4,8))
        qrow = tk.Frame(quick, bg=BG)
        qrow.pack(fill="x")
        tk.Button(qrow, text="⌨  Tra cứu lệnh", command=lambda:self.show_page("Thư viện lệnh"), bg=PANEL2, fg=FG, relief="flat", padx=16, pady=12, cursor="hand2").pack(side="left", padx=(0,10))
        tk.Button(qrow, text="▣  Xem Mods", command=lambda:self.show_page("Thư viện Mods"), bg=PANEL2, fg=FG, relief="flat", padx=16, pady=12, cursor="hand2").pack(side="left", padx=10)
        tk.Button(qrow, text="☰  Cách sử dụng", command=lambda:self.show_page("Hướng dẫn"), bg=PANEL2, fg=FG, relief="flat", padx=16, pady=12, cursor="hand2").pack(side="left", padx=10)

    def launch_game(self):
        exe = self.game_exe()
        if not exe:
            messagebox.showinfo("Chưa chọn game", "Hãy chọn thư mục game có chứa gta_sa.exe trước.")
            return
        try:
            subprocess.Popen([str(exe)], cwd=str(exe.parent))
            self.set_status("Đã gửi lệnh khởi chạy GTA San Andreas.")
        except OSError as exc:
            messagebox.showerror("Không mở được game", str(exc))

    def open_game_folder(self):
        if not self.game_dir or not Path(self.game_dir).is_dir():
            messagebox.showinfo("Chưa có thư mục", "Hãy chọn thư mục game trước.")
            return
        try:
            if os.name == "nt":
                os.startfile(self.game_dir)
            else:
                webbrowser.open(Path(self.game_dir).as_uri())
        except Exception as exc:
            messagebox.showerror("Không mở được thư mục", str(exc))

    def page_cheats(self):
        self.title_block("Thư viện lệnh", "Chọn một mã để xem tác dụng, cách nhập và lưu ý. Có thể sao chép mã để tham khảo.")
        top = tk.Frame(self.content, bg=BG)
        top.pack(fill="x", pady=(0,10))
        self.cheat_search = tk.StringVar()
        search = tk.Entry(top, textvariable=self.cheat_search, bg=PANEL2, fg=FG, insertbackground=FG, relief="flat", font=("Segoe UI", 10))
        search.pack(side="left", fill="x", expand=True, ipady=9, padx=(0,10))
        placeholder = "Tìm tên lệnh, mã hoặc tác dụng..."
        search.insert(0, placeholder)
        search.bind("<FocusIn>", lambda e: (search.delete(0, tk.END), refresh()) if search.get() == placeholder else None)
        search.bind("<FocusOut>", lambda e: (search.insert(0, placeholder), refresh()) if not search.get().strip() else None)
        self.cheat_cat = tk.StringVar(value="Tất cả")
        cats = ["Tất cả"] + list(dict.fromkeys(c["category"] for c in CHEATS))
        combo = ttk.Combobox(top, textvariable=self.cheat_cat, values=cats, state="readonly", width=25)
        combo.pack(side="right", ipady=5)
        container = tk.Frame(self.content, bg=BG)
        container.pack(fill="both", expand=True)
        left = tk.Frame(container, bg=PANEL, width=380)
        left.pack(side="left", fill="both", padx=(0,12))
        left.pack_propagate(False)
        self.cheat_list = tk.Listbox(left, bg=PANEL, fg=FG, selectbackground="#394658", selectforeground=FG, activestyle="none", relief="flat", font=("Segoe UI", 9), borderwidth=0, highlightthickness=0)
        self.cheat_list.pack(fill="both", expand=True, padx=8, pady=8)
        self.cheat_detail = tk.Frame(container, bg=PANEL, padx=20, pady=18)
        self.cheat_detail.pack(side="left", fill="both", expand=True)
        self.cheat_detail_content = tk.Frame(self.cheat_detail, bg=PANEL)
        self.cheat_detail_content.pack(fill="both", expand=True, anchor="nw")
        self.filtered_cheats = []
        def refresh(*_):
            query = self.cheat_search.get().strip().lower()
            if query == "tìm tên lệnh, mã hoặc tác dụng...": query = ""
            category = self.cheat_cat.get()
            self.filtered_cheats = [c for c in CHEATS if (category == "Tất cả" or c["category"] == category) and (not query or query in (c["name"]+c["code"]+c["effect"]+c["category"]).lower())]
            self.cheat_list.delete(0, tk.END)
            for c in self.filtered_cheats:
                self.cheat_list.insert(tk.END, f"{c['name']}   •   {c['code']}")
            if self.filtered_cheats:
                self.cheat_list.selection_set(0)
                show(0)
            else:
                self.render_empty(self.cheat_detail_content, "Không tìm thấy lệnh phù hợp.")
        def show(index=None):
            selection = self.cheat_list.curselection()
            if index is None:
                if not selection: return
                index = selection[0]
            if index >= len(self.filtered_cheats): return
            c = self.filtered_cheats[index]
            self.render_cheat(c)
        self.cheat_list.bind("<<ListboxSelect>>", lambda e:show())
        search.bind("<KeyRelease>", refresh)
        combo.bind("<<ComboboxSelected>>", refresh)
        refresh()

    def render_empty(self, parent, text):
        for w in parent.winfo_children(): w.destroy()
        tk.Label(parent, text=text, bg=PANEL, fg=MUTED, font=("Segoe UI", 11)).pack(anchor="w", pady=20)

    def render_cheat(self, c):
        p = self.cheat_detail_content
        for w in p.winfo_children(): w.destroy()
        tk.Label(p, text=c["category"].upper(), bg=PANEL, fg=ACCENT, font=("Segoe UI", 8, "bold")).pack(anchor="w")
        tk.Label(p, text=c["name"], bg=PANEL, fg=FG, font=("Segoe UI", 18, "bold"), wraplength=600, justify="left").pack(anchor="w", pady=(7,12))
        codebox = tk.Frame(p, bg="#10151c", padx=16, pady=12)
        codebox.pack(fill="x", pady=(0,14))
        tk.Label(codebox, text="MÃ CHEAT", bg="#10151c", fg=MUTED, font=("Segoe UI", 8, "bold")).pack(anchor="w")
        row = tk.Frame(codebox, bg="#10151c")
        row.pack(fill="x", pady=(3,0))
        tk.Label(row, text=c["code"], bg="#10151c", fg=GREEN, font=("Consolas", 22, "bold")).pack(side="left")
        tk.Button(row, text="Sao chép mã", command=lambda:self.copy_text(c["code"]), bg=ACCENT, fg="#171717", relief="flat", padx=12, pady=7, font=("Segoe UI", 8, "bold")).pack(side="right")
        self.info_section(p, "TÁC DỤNG", c["effect"])
        self.info_section(p, "CÁCH SỬ DỤNG", c["usage"])
        self.info_section(p, "LƯU Ý", c["note"], color="#e7c878")
        tk.Label(p, text="Mẹo: GTA San Andreas PC classic thường nhận mã khi gõ trực tiếp trong lúc đang chơi; không cần mở khung nhập lệnh.", bg=PANEL, fg=MUTED, font=("Segoe UI", 8), wraplength=620, justify="left").pack(anchor="w", pady=(10,0))

    def copy_text(self, value):
        self.clipboard_clear()
        self.clipboard_append(value)
        self.set_status(f"Đã sao chép: {value} • Hãy tự gõ mã trong game; clipboard không tự kích hoạt cheat.")

    def info_section(self, parent, title, body, color=FG):
        box = tk.Frame(parent, bg=PANEL)
        box.pack(fill="x", pady=(0,11))
        tk.Label(box, text=title, bg=PANEL, fg=ACCENT, font=("Segoe UI", 8, "bold")).pack(anchor="w")
        tk.Label(box, text=body, bg=PANEL, fg=color, font=("Segoe UI", 9), wraplength=640, justify="left").pack(anchor="w", pady=(4,0))

    def page_mods(self):
        self.title_block("Thư viện Mods", "Các mod tiện ích cho bản PC classic, kèm tác dụng, yêu cầu, cách cài và trang tác giả.")
        wrap = tk.Frame(self.content, bg=BG)
        wrap.pack(fill="both", expand=True)
        left = tk.Frame(wrap, bg=PANEL, width=300)
        left.pack(side="left", fill="y", padx=(0,12))
        left.pack_propagate(False)
        self.mod_list = tk.Listbox(left, bg=PANEL, fg=FG, selectbackground="#394658", selectforeground=FG, activestyle="none", relief="flat", font=("Segoe UI", 9), borderwidth=0, highlightthickness=0)
        self.mod_list.pack(fill="both", expand=True, padx=8, pady=8)
        for mod in MODS:
            self.mod_list.insert(tk.END, f"{mod['name']}\n  {mod['type']}")
        right = tk.Frame(wrap, bg=PANEL, padx=18, pady=16)
        right.pack(side="left", fill="both", expand=True)
        self.mod_text = tk.Text(right, bg=PANEL, fg=FG, insertbackground=FG, relief="flat", wrap="word", font=("Segoe UI", 9), padx=2, pady=2, borderwidth=0, spacing1=2, spacing3=5)
        self.mod_text.pack(fill="both", expand=True)
        self.mod_text.tag_configure("title", foreground=FG, font=("Segoe UI", 16, "bold"), spacing3=8)
        self.mod_text.tag_configure("label", foreground=ACCENT, font=("Segoe UI", 8, "bold"), spacing1=8)
        self.mod_text.tag_configure("body", foreground="#dce2e8", font=("Segoe UI", 9))
        self.mod_text.tag_configure("warning", foreground="#e7c878", font=("Segoe UI", 9))
        self.mod_text.configure(state="disabled")
        btnrow = tk.Frame(right, bg=PANEL)
        btnrow.pack(fill="x", pady=(10,0))
        self.mod_open_btn = tk.Button(btnrow, text="MỞ TRANG TÁC GIẢ ↗", command=lambda: self.open_mod_source(), bg=ACCENT, fg="#171717", relief="flat", padx=14, pady=9, font=("Segoe UI", 8, "bold"), cursor="hand2")
        self.mod_open_btn.pack(side="left")
        tk.Label(btnrow, text="App không tự tải hoặc chép mod vào game.", bg=PANEL, fg=MUTED, font=("Segoe UI", 8)).pack(side="left", padx=12)
        def show_mod(event=None):
            sel=self.mod_list.curselection()
            if not sel: return
            self.selected_mod=MODS[sel[0]]
            m=self.selected_mod
            self.mod_text.configure(state="normal"); self.mod_text.delete("1.0",tk.END)
            self.mod_text.insert(tk.END,m["name"]+"\n","title")
            self.mod_text.insert(tk.END,m["type"]+"  •  "+m["level"]+"\n\n","body")
            for label,key,tag in [("MOD NÀY LÀM GÌ?","what","body"),("YÊU CẦU / TƯƠNG THÍCH","needs","body"),("CÁCH CÀI CƠ BẢN","install","body"),("CẢNH BÁO","warning","warning")]:
                self.mod_text.insert(tk.END,label+"\n","label")
                self.mod_text.insert(tk.END,m[key]+"\n\n",tag)
            self.mod_text.configure(state="disabled")
        self.mod_list.bind("<<ListboxSelect>>", show_mod)
        self.mod_list.selection_set(0); show_mod()

    def open_mod_source(self):
        if self.selected_mod:
            webbrowser.open(self.selected_mod["url"])
            self.set_status("Đã mở trang tài liệu/tác giả trong trình duyệt.")

    def page_guide(self):
        self.title_block("Hướng dẫn sử dụng", "Các bước cơ bản để dùng thư viện lệnh và quản lý mod an toàn.")
        sections = [
            ("1. Chọn thư mục game", "Bấm Chọn thư mục GTA ở thanh bên, sau đó chọn đúng thư mục gốc có file gta_sa.exe hoặc gta-sa.exe. Nút Mở game chỉ hoạt động khi tìm thấy file này."),
            ("2. Dùng mã cheat", "Mở game và vào gameplay bình thường. Tra mã trong Thư viện lệnh, đọc tác dụng rồi tự gõ mã trên bàn phím trong lúc chơi. Thông thường không cần mở menu hay nhấn Enter. Nút Sao chép chỉ chép mã vào clipboard, không tự gửi phím vào game."),
            ("3. Cài mod", "Đóng game trước khi cài. Sao lưu thư mục game và file save. Đọc phần yêu cầu/tương thích của mod, kiểm tra đúng phiên bản GTA, chỉ cài từng mod một rồi mở game kiểm tra."),
            ("4. Nếu game lỗi sau khi cài", "Gỡ hoặc chuyển ra ngoài những file/thư mục vừa thêm gần nhất. Nếu dùng Mod Loader, tắt thư mục mod tương ứng trước. Khôi phục bản sao lưu nếu cần. Đừng xóa hoặc ghi đè file gốc khi chưa biết rõ tác dụng."),
            ("5. Lưu ý phiên bản", "Thư viện tập trung vào GTA San Andreas PC classic. Definitive Edition là bản khác và không dùng chung tất cả plugin. Một số mod classic yêu cầu game 1.0 US; trang tác giả là nguồn quyết định cuối cùng."),
        ]
        for title, body in sections:
            box=tk.Frame(self.content,bg=PANEL,padx=16,pady=13,highlightthickness=1,highlightbackground="#272e38")
            box.pack(fill="x",pady=(0,10))
            tk.Label(box,text=title,bg=PANEL,fg=ACCENT,font=("Segoe UI",10,"bold")).pack(anchor="w")
            tk.Label(box,text=body,bg=PANEL,fg=FG,font=("Segoe UI",9),wraplength=820,justify="left").pack(anchor="w",pady=(6,0))

    def page_settings(self):
        self.title_block("Cài đặt", "Thiết lập đường dẫn game được lưu trên máy tính này.")
        panel=tk.Frame(self.content,bg=PANEL,padx=18,pady=18)
        panel.pack(fill="x")
        tk.Label(panel,text="THƯ MỤC GTA SAN ANDREAS",bg=PANEL,fg=ACCENT,font=("Segoe UI",9,"bold")).pack(anchor="w")
        self.path_var=tk.StringVar(value=self.game_dir)
        entry=tk.Entry(panel,textvariable=self.path_var,bg=PANEL2,fg=FG,insertbackground=FG,relief="flat",font=("Segoe UI",9))
        entry.pack(fill="x",ipady=9,pady=(7,10))
        row=tk.Frame(panel,bg=PANEL); row.pack(anchor="w")
        tk.Button(row,text="Chọn thư mục...",command=self.choose_game_dir,bg=ACCENT,fg="#171717",relief="flat",padx=14,pady=8,font=("Segoe UI",8,"bold")).pack(side="left",padx=(0,8))
        tk.Button(row,text="Lưu đường dẫn",command=self.save_path_entry,bg=PANEL2,fg=FG,relief="flat",padx=14,pady=8,font=("Segoe UI",8,"bold")).pack(side="left")
        info=tk.Frame(self.content,bg="#29251b",padx=16,pady=13); info.pack(fill="x",pady=14)
        tk.Label(info,text="DỮ LIỆU ỨNG DỤNG",bg="#29251b",fg=ACCENT,font=("Segoe UI",8,"bold")).pack(anchor="w")
        tk.Label(info,text=f"Cấu hình được lưu tại: {CONFIG_FILE}\nLệnh và hướng dẫn được tích hợp offline trong app.",bg="#29251b",fg="#e7ddc7",font=("Segoe UI",9),justify="left").pack(anchor="w",pady=(5,0))

    def save_path_entry(self):
        value=self.path_var.get().strip().strip('"')
        if not Path(value).is_dir():
            messagebox.showwarning("Đường dẫn chưa đúng","Thư mục không tồn tại."); return
        root=Path(value)
        if not any((root/n).is_file() for n in ("gta_sa.exe","gta-sa.exe","GTA-SA.exe")):
            messagebox.showwarning("Không tìm thấy game","Thư mục phải chứa gta_sa.exe hoặc gta-sa.exe."); return
        self.game_dir=str(root); self.save_settings(); self.update_game_path(); self.set_status("Đã lưu đường dẫn game."); self.show_page("Cài đặt")

if __name__ == "__main__":
    app = App()
    app.mainloop()