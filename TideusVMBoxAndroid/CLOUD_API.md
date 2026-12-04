# Zayvrix Vivo Node Server

The Vivo device is used as a small local network API host only. It is not a cloud hypervisor and it does not run guest Android VMs.

## Pair
1. The Node service prints its six-digit PIN and LAN address through Android logcat.
2. Open `http://VIVO-LAN-IP:8765` on a device on the same trusted LAN.
3. Enter the PIN once. The browser receives a persistent bearer token.

## Safety
The service uses plain HTTP for local LAN access. Do not port-forward it to the Internet or use it for secrets. The PIN has an attempt limit, and all API operations after pairing require the token.

## VM support status
The current app only reports whether `/dev/kvm` exists. It does not include a QEMU runtime or Android system image. No VM can be created from this Node version.
