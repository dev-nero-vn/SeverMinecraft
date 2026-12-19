# ORVEXA — build integration workspace

This branch is an isolated CI workspace for the ORVEXA project. It is kept separate from the default Minecraft server branch.

## GitHub Actions

The workflow `.github/workflows/orvexa-build.yml` builds two upstream runtime bases:

- **Windows:** Veyra Beta-0.21, using its own Windows build and self-test workflow.
- **Android:** Wayondroid `dev`, using Gradle, Android SDK/NDK, unit tests and APK assembly.

After both jobs pass, GitHub Actions publishes an `ORVEXA-ENGINE-BASES` ZIP artifact.

## Important: what the first CI build does and does not mean

This is an upstream engine build, **not yet a unified ORVEXA release**. The current artifacts retain their upstream application identity. The workflow deliberately labels them as engine bases rather than pretending the Windows and Android binaries already have an identical ORVEXA interface.

The complete product still needs a shared ORVEXA UI and instance manager, a persistent VM host/service, per-instance storage lifecycle, and a per-instance virtual-chip identity/encryption module. A virtual CPU profile and encryption identity are metadata/security functions; they do not create additional physical CPU or RAM.

## Why two separate engines

Veyra is a Windows QEMU/Android-x86 guest manager. Wayondroid is an Android-hosted userspace Android environment. They are not interchangeable binaries and their guests do not yet share one runtime format. This CI compiles each upstream base independently so the build status and binaries can be verified before integration.

## Licensing

- Veyra upstream: MIT. Retain its LICENSE and notices.
- Wayondroid upstream: GPL-3.0. Redistribution of modified binaries requires the corresponding source and GPL compliance.
- QEMU, Android images, Waydroid/LineageOS and bundled native components have their own notices and redistribution terms. Review all notices before a public release.

## Get the outputs

Open the repository's **Actions** tab, select **ORVEXA upstream engine builds**, and open the latest successful run. Download the `ORVEXA-ENGINE-BASES` artifact. Individual Windows and Android artifacts are also attached to the run.

The workflow can also be started manually with **Run workflow**.
