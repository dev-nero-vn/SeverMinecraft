# PenguOS — Architecture Decision Record

Status: accepted for the Android product line  
Date: 2026-12-03  
Applies to: `penguos-ondevice`

## Product boundary

PenguOS is an Android application that runs a Linux userland locally on the Android device without root. It must not silently switch to a cloud host, a remote SSH desktop, a browser mock-up, or a pre-rendered demo.

The first supported runtime is **PRoot + an ARM64 Linux root filesystem**. PRoot provides a user-space implementation of chroot-style path translation and bind mounts; guest programs still use the Android device's Linux kernel. This is a genuine Linux distribution userland and desktop session, but it is **not a separate Linux kernel VM**. The interface must call it a “Linux environment” or “PRoot instance”, not claim a hardware-virtualized VM.

AVF/pKVM is an optional future capability only after the device exposes the required APIs and permission. The app must feature-detect it and must not claim AVF support merely because Android 14+ is installed. The current public AVF Java APIs are SystemApi and require a restricted permission, so a normal third-party Play Store app cannot assume access.

## Runtime layers

1. **Android app shell** — Kotlin UI, lifecycle, SAF permissions, notifications, input routing, thermal/battery monitoring.
2. **Runtime supervisor** — one state machine per Linux environment; owns process start/stop, logs, exit codes, health probes and recovery.
3. **PRoot engine** — ARM64 native executable built from audited source, packaged in the APK's native library area with matching native dependencies and license notices. No arbitrary native executable is silently fetched and launched from an untrusted URL.
4. **Distro root filesystem** — downloaded over HTTPS from a pinned, documented source; checked against a published checksum/signature before extraction. Each environment has its own rootfs and persistent home.
5. **Desktop session** — start an ARM64 desktop environment inside the rootfs. XFCE/LXQt is the low-memory profile; KDE Plasma is an optional high-memory profile. Use a Windows-like theme, panel/taskbar, application menu, window management, file manager and settings tools where the selected desktop provides them.
6. **Display bridge** — select and test a local display backend. The first integrated path can use a local VNC server plus an embedded VNC client; a native X11/Wayland bridge is a performance upgrade, not an untested promise. Display ports bind to loopback only.
7. **Linux package manager** — the guest distribution's package manager (APT/Pacman) installs guest software. Package installation is visible, cancellable and logs errors.
8. **Storage bridge** — Android Storage Access Framework grants explicit access to user-selected folders. No broad storage permission is requested by default.
9. **Input bridge** — Android touch, mouse/trackpad mode, hardware OTG mouse, hardware keyboard and the configurable extra-key/macro bar map to desktop pointer and key events.

## Resource policy

- Detect actual available memory, CPU ABI, storage space, thermal status and battery state before creating an environment.
- Offer profiles with honest resource reservations; never show invented CPU/RAM/temperature/FPS values.
- Use conservative defaults on 4 GB devices: one active graphical environment, lightweight desktop, 720p initial resolution and a configurable frame-rate cap. Higher resolutions and refresh rates are opt-in and only exposed when measured.
- Pause visual refresh and background indexing when not visible. Preserve environment state where possible; Android may still kill background processes, so recover from persisted metadata and show the last real exit reason.
- Do not promise zero lag. Measure launch time, frame pacing, input latency, memory, battery and temperature on real devices.

## Multi-environment model

Each environment has a stable ID, distro, architecture, rootfs path, home path, install status, runtime status, desktop profile, storage cap and last exit code. A card is shown as running only while the supervised process and health probe confirm it. A created config is not a running Linux environment.

## Security model

- Pin and verify HTTPS source metadata; verify checksum/signature before extraction.
- Normalize every archive path and reject traversal, absolute paths, device nodes and unsafe symlinks.
- Quote shell arguments; never interpolate untrusted names into shell scripts.
- Keep private app data separate from shared SAF folders. Bind only user-granted locations.
- Bind local display services to loopback. Do not expose a VNC port to the network by default.
- Do not load arbitrary community scripts as root or with Android privileges. Display source, permissions, checksum and consent before running a recipe inside the Linux userland.
- Store secrets using Android Keystore-backed encryption; do not log passwords or tokens.
- Provide opt-in diagnostics, scrub filesystem paths and usernames, and never upload guest files.

## Open-source and proprietary boundary

PenguOS-owned Kotlin, UI, orchestration and product scripts can be distributed under a proprietary license. Every bundled third-party component keeps its original license and required notices/source availability. Do not obfuscate, remove notices from, or misrepresent third-party GPL/MPL code. R8 is used only for PenguOS release code and is not a substitute for legal licensing.

## Explicit non-goals for the first local MVP

- A separate Linux kernel or KVM VM on every Android device.
- Guaranteed GPU Vulkan/Turnip acceleration on all chipsets.
- Guaranteed 60/120 FPS or zero latency on low-memory phones.
- Windows game compatibility as a core promise.
- Public VNC/SSH relay without a reviewed security design.
- An app store that executes unreviewed community scripts.

## Acceptance definition

A feature is “real” only after it passes the matching automated test and is exercised on a physical Android device. The app must label unsupported capability as unavailable, not simulate it.
