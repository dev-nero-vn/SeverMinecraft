# PenguOS quality gates

This file is the release checklist. A green APK compile is necessary, but not sufficient for a real-device release.

## Gate A — source and build integrity

- [ ] Pin Gradle, Android Gradle Plugin, Kotlin, NDK, native source tags and all downloaded artifacts.
- [ ] Verify SHA-256 for every external native artifact and distro bootstrap.
- [ ] Run Kotlin compilation, unit tests, Android lint, dependency checks and shellcheck.
- [ ] Run native build with compiler warnings enabled; treat newly introduced warnings as failures.
- [ ] Run dependency/license report; include third-party notices in the APK.
- [ ] Build reproducibly from a clean GitHub Actions runner.

## Gate B — runtime correctness

- [ ] Install/uninstall and update without losing user rootfs data.
- [ ] Install a distro from its verified official bootstrap.
- [ ] Start a real shell command inside the guest; capture stdout, stderr and exit code.
- [ ] Stop/start/recover an environment without corrupting the rootfs.
- [ ] Reject incomplete, corrupt, wrong-architecture or tampered downloads.
- [ ] Ensure failed extraction cleans temporary data and does not mark the environment Ready.
- [ ] Verify independent rootfs/home directories for two environments.

## Gate C — desktop and input

- [ ] Start a real desktop process, not a static screenshot.
- [ ] Test touch tap, drag, scroll, two-finger gestures, mouse left/right click and wheel.
- [ ] Test USB-OTG mouse and physical keyboard with Shift/Ctrl/Alt/Super, function keys, arrows and combinations.
- [ ] Test the extra-key bar, key-down/key-up pairing, macros, clipboard and Vietnamese text input.
- [ ] Test portrait-to-landscape and back without losing the active session.
- [ ] Test display disconnect/reconnect, app background/foreground and screen rotation.

## Gate D — performance and device coverage

Record measured results on each device and Android build:
- cold start / warm start time;
- idle and active RAM;
- CPU usage;
- frame-time distribution (not only average FPS);
- input-to-display latency;
- battery drain per hour;
- battery temperature and thermal throttling;
- rootfs size, app storage, temporary extraction overhead.

A device is not advertised as supported until all critical cases pass. Performance targets are per-device tiers, not a universal “no lag” claim.

## Gate E — Android and Play policy

- [ ] Target API 36 for new Google Play submissions as of 31 August 2026.
- [ ] Use SAF for folder access; avoid broad all-files permission unless a documented Play-approved core use case requires it.
- [ ] Review execution of guest binaries and interpreted code against the current Device and Network Abuse policy before Play submission.
- [ ] Declare any foreground service type, ongoing notification and user-visible action correctly.
- [ ] Complete Data Safety, privacy policy, content rating, testing track and app signing checks.
- [ ] Do not state Play approval until Play Console has accepted the release.

## Gate F — release decision

Release only when all blocking gates are green. If a gate is not met, label the build as internal test and list the blocked capabilities. Never turn a missing capability into a demo state or a synthetic metric.
