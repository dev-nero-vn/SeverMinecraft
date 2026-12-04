# TideusCraft PC

TideusCraft PC is an original Vietnamese Windows launcher for starting the Android edition of Minecraft on a Windows PC through AndroidBox.

## Scope and licensing
- This is **not BlueStacks** and does not reuse BlueStacks proprietary code or branding.
- It uses the separately installed [AndroidBox](https://github.com/Wolklaw/AndroidBox) as the Android runtime. AndroidBox is MIT-licensed; see its upstream license and retain its notices when redistributing AndroidBox itself.
- Minecraft is not bundled. Install it from Google Play inside AndroidBox with the Google account that owns Minecraft for Android.
- This launcher does not unlock Java Edition, include Minecraft APKs, bypass Google Play purchase checks, or hide the emulator from games.
- Minecraft compatibility/performance must be tested on the target PC; this project does not claim that every GPU/Android image supports it.

## Requirements
- Windows 10/11 64-bit.
- AndroidBox installed separately: https://github.com/Wolklaw/AndroidBox/releases/latest
- CPU virtualization and Windows Hypervisor Platform enabled.
- AndroidBox recommends around 8 GB RAM or more, plus storage for the Android image and game data.
- Google Play account that owns Minecraft for Android.

## First run
1. Install and open AndroidBox.
2. Create an Android 16 instance with Google Play (name it `Minecraft`).
3. Start that Android instance, sign in to Google Play, and install Minecraft from the Play Store.
4. Open TideusCraft PC, press **Làm mới**, select the instance, and press **Chạy Minecraft**.
5. Configure keyboard/mouse controls in AndroidBox for the actual Minecraft screen layout.

## Build on Windows
```powershell
py -3 -m pip install --upgrade pyinstaller
py -3 -m PyInstaller --onefile --windowed --clean --noconfirm --name TideusCraft tideuscraft.py
```
Output: `dist/TideusCraft.exe`.

TideusCraft is independent and is not affiliated with Google, Mojang, Microsoft, BlueStacks, or AndroidBox.
