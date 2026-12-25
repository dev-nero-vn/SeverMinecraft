# TIDEUS NEXUS

**TIDEUS NEXUS** is a branded Windows virtual-machine workspace based on the WinQEMU source archive already stored at the repository root as `winqemufrontend-main.zip`.

It gives the main Windows installation a separate guest Windows/Linux environment using QEMU and WHPX hardware acceleration. It does **not** add physical CPU cores or RAM: the guest receives a portion of the host laptop's existing resources.

## Hardware profile for the Acer Aspire A14-51M in this project

The owner-provided host specification is Intel Core i5-1235U (10 cores / 12 logical processors), 16 GB DDR5-4800 and Intel UHD integrated graphics.

The branded Windows 11 preset is tuned conservatively:

| Resource | Guest allocation | Reason |
|---|---:|---|
| Virtual CPU | 2 vCPU | Leaves logical CPU capacity for host Windows |
| RAM | 4096 MiB (4 GB) | Windows 11 baseline; leaves most memory to host |
| Virtual disk | 64 GB QCOW2 | Dynamically allocated; does not pre-allocate the full capacity |
| Accelerator | Auto / WHPX when available | Uses Windows Hypervisor Platform when enabled |
| Firmware | UEFI + Secure Boot + TPM 2.0 | Windows 11-compatible guest setup |

The 4 GB VM profile is an entry-level guest profile, not a performance upgrade. Running a Windows VM while also running five Roblox clients is likely to make this 16 GB laptop run out of comfortable headroom. Shut down the VM before a heavy gaming session.

## Build the Windows app

1. Keep `winqemufrontend-main.zip` in the repository root.
2. Open GitHub → Actions → **Build TIDEUS NEXUS**.
3. Choose **Run workflow** on the main branch.
4. Download the `TIDEUS-NEXUS-Windows-x64` artifact after the workflow completes.
5. Extract the artifact and launch `TideusNexus.exe`.

The artifact is a ZIP because WinUI 3 / Windows App SDK applications require companion runtime files; packaging everything into one EXE is not supported by this source project's build setup.

## First setup

- In the app, open Settings and use the built-in QEMU runtime installer or point to an existing QEMU installation.
- Make sure CPU virtualization (Intel VT-x) is enabled in the laptop firmware and Windows Hypervisor Platform is enabled in Windows Features.
- Create a Windows 11 VM from an official Microsoft Windows 11 ISO.
- Leave the default 2 vCPU / 4096 MiB RAM profile in place initially. Increase resources only after checking Task Manager on the host.
- Use the VM's snapshot feature before major guest changes.

## Safety and expectations

- CPU and RAM are shared with the current Windows installation; they are not extra hardware.
- The app does not overclock the i5-1235U or bypass thermal/power limits.
- Never allocate all host RAM to a VM. The recommender reserves memory for the main Windows installation.
- Keep Windows Defender and SmartScreen enabled. Only use official OS installation media.
- Virtual disk capacity is a maximum; a QCOW2 disk grows as guest data is written.
- The original WinQEMU source and its MIT license / third-party notices are retained in the extracted build source. TIDEUS NEXUS is an independent rebrand and is not affiliated with QEMU or Microsoft.

## Branding

- Product: TIDEUS NEXUS
- Subtitle: VIRTUAL PC WORKSPACE
- Visual identity: black galaxy, deep navy, cyan orbital ring and violet core
- App icon source: [TIDEUS-NEXUS.svg](branding/TIDEUS-NEXUS.svg)
