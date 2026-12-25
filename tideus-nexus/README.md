# TIDEUS NEXUS — Native Windows Workspace

TIDEUS NEXUS is a Windows desktop workspace for embedding and controlling existing application windows inside one resizable grid. It is **not** a virtual machine and does not boot another copy of Windows.

## Features

- Scan visible top-level windows on the Windows desktop.
- Launch an EXE using the Windows file picker, then attach its window to the workspace.
- Embed many windows at the same time. The workspace does not impose a fixed four-window cap; cards flow through a scrollable grid with 1–4 columns.
- Control the embedded app with its normal mouse and keyboard input.
- Per-window actions: minimize, restore, detach back to the desktop, or send a normal close request.
- Live system CPU and physical RAM monitoring.
- Per-process CPU priority selection (Below Normal, Normal, Above Normal, High).
- Per-process CPU affinity selection, including individual logical processors.
- Working-set trim for a selected process, with a confirmation step.
- Animated galaxy/aurora background, dark navy interface, cyan/violet highlights.
- Optional Windows startup entry and always-on-top mode.

## Important hardware notes

CPU priority and processor affinity only adjust Windows scheduling. They do not add CPU cores or overclock the processor. RAM telemetry reports the existing physical memory. The memory optimization button asks Windows to trim one process's working set; it does not create RAM, and the app may need to reload data later.

There is no artificial maximum number of embedded windows. Actual capacity depends on the machine's CPU, RAM, GPU and the applications being hosted. Many heavy game windows can use substantial resources.

## Window embedding compatibility

TIDEUS NEXUS uses the Windows native HWND parenting API. Most ordinary desktop windows can be embedded. Some games, exclusive-fullscreen applications, elevated applications, protected windows, or apps using specialized rendering may refuse to embed or may render incorrectly. For games, use windowed or borderless-window mode first. TIDEUS NEXUS runs asInvoker and does not bypass another app's protections or elevation.

Always use the per-card **Detach** control before closing TIDEUS NEXUS if an app must be returned to the desktop. On normal app shutdown, TIDEUS NEXUS attempts to detach all hosted windows automatically.

## Build and download

1. Open this repository's **Actions** tab.
2. Select **Build TIDEUS NEXUS**.
3. Choose **Run workflow** on branch `tideus-nexus-roblox`, or wait for the automatic build after a source change.
4. Open the completed workflow run and download artifact **TIDEUS-NEXUS-Windows-x64**.
5. Extract the ZIP and run `TideusNexus.exe`.

The Windows executable is self-contained and includes the .NET runtime. It is intentionally a real Windows application, not a tiny KB-sized launcher; the output will be many megabytes. The published artifact is compressed as a ZIP for transport.

## Requirements

- Windows 10 or Windows 11, x64.
- No separate .NET installation is required for the self-contained published build.
- For reliable multi-window control, run ordinary desktop applications at the same privilege level as TIDEUS NEXUS.

## Privacy

The app enumerates local desktop windows and process information to provide the workspace and resource controls. It has no account sign-in, no cloud service, and no telemetry upload.
