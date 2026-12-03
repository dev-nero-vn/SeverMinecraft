#!/usr/bin/env bash
set -euo pipefail
if [[ "$(id -u)" -ne 0 ]]; then
  echo "Run this setup script as root or via sudo."
  exit 20
fi
. /etc/os-release
case "${ID:-}" in
  ubuntu|debian) ;;
  *) echo "PenguOS host bootstrap currently supports Ubuntu/Debian hosts only."; exit 21 ;;
esac
apt-get update
DEBIAN_FRONTEND=noninteractive apt-get install -y \
  qemu-kvm qemu-utils libvirt-daemon-system libvirt-clients virtinst \
  bridge-utils novnc websockify curl ca-certificates
systemctl enable --now libvirtd
virsh net-start default >/dev/null 2>&1 || true
virsh net-autostart default >/dev/null 2>&1 || true
mkdir -p /var/lib/libvirt/images
chmod 755 /var/lib/libvirt/images
echo "PENGUOS_HOST_READY"
uname -m
test -e /dev/kvm && echo "KVM_DEVICE_OK" || echo "KVM_DEVICE_MISSING"
virsh version
