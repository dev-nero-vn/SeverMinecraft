# PenguOS 1.0.0 — Android Linux VM Manager

PenguOS is an Android remote manager for real QEMU/KVM virtual machines on a Linux host.

## Real host requirements
- Ubuntu or Debian Linux host with hardware virtualization and accessible `/dev/kvm`.
- SSH access to that host; use a trusted network and verify the SSH SHA-256 host-key fingerprint on first connection.
- The account must be root or be allowed to use sudo to install and manage libvirt.
- The host needs enough physical RAM, CPU and disk space for the VMs. The VM disk images are sparse QCOW2 files on the host, not on the phone.
- The Android app does not contain an operating system or a virtual machine image.

## Features in this build
- SSH connection with a saved host-key pin; the password is not saved.
- Host preparation for Ubuntu/Debian: QEMU/KVM, libvirt, virt-install, noVNC and websockify.
- Create/start/shutdown real libvirt VMs with a user-supplied HTTPS installer ISO, vCPU, RAM and QCOW2 disk size.
- Remote desktop using QEMU VNC + noVNC through an SSH local port forward. VNC itself binds only to host loopback.
- Landscape remote desktop, touch input, OTG mouse, physical keyboard, on-screen extra keys and text entry.
- Real host terminal, host resource monitor, VM status and snapshot create/restore.
- File transfer to/from the SSH user's `~/PenguOS-Share` directory.

## Important limitations
- This is a first real host-connected build, not a hosted cloud VM service. No Linux server is bundled or automatically rented/provisioned.
- VM installation is performed in the remote desktop installer. Choose an ISO that matches the host architecture and guest architecture. The app does not silently install guest operating systems.
- The app's live resource screen reports host statistics and libvirt VM metadata; it does not invent guest CPU temperature or percentages.
- Ubuntu/Debian host setup is supported by the built-in script. Other distributions are not auto-configured yet.
- GPU passthrough/Vulkan, unattended OS installation, guest-side app store, multi-user accounts and automatic public relay/TURN are not part of this first build.
- The SSH connection and port-forward are closed when the controller disconnects; VMs continue running on the Linux host unless you explicitly shut them down.

## Build
GitHub Actions workflow `.github/workflows/penguos-apk.yml` fetches noVNC 1.7.0 into app assets, builds the debug APK, and uploads it as the `PenguOS-Android-APK` artifact.
