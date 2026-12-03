TIDEUS LINUX — WEB TEST LAB

This branch is the web-first prototype requested before Android APK packaging.

Preview features:
- Responsive dark dashboard.
- Create, clone, start, stop and delete demo Linux instances.
- Browser-simulated task progress (0–100%).
- Waydroid / Android status page.
- App launcher concepts for Chrome, Cốc Cốc, Waydroid, Files, Settings and Terminal.
- Storage target page (500GB+ logical target; no real disk is provisioned in this preview).
- Local browser state persisted in localStorage.

Important: this is a front-end test environment. Machine operations and progress are simulated in the browser. It does not provision Cloud compute, install Waydroid, create a real Cloud disk, or start a Linux desktop. No Cloud provider credentials or real server endpoint are configured.

The main repository has the user-provided source archive at the repository root: waydroid-1.6.3.tar.gz. The web preview does not execute that archive.

Open locally by opening index.html in a modern browser.

Next real-backend stage:
- Authenticated Linux host agent/control API.
- Create/list/start/stop/delete isolated Linux instances.
- Queue operations and stream real task progress (SSE/WebSocket).
- Persistent sparse volume on provider-backed storage.
- Waydroid initialization on a supported Ubuntu/Wayland/Binder host.
- Health checks for CPU/RAM/disk/GPU/Binder.
- HTTPS remote-desktop gateway with per-user authentication.

Do not expose raw VNC/noVNC, Docker socket, SSH, or host admin APIs directly to the public Internet. Integrate the Android APK only after the web API has been tested against a real Linux host.