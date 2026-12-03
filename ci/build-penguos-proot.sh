#!/usr/bin/env bash
set -euo pipefail

# Reproducible ARM64 PRoot bundle builder.
# Build environment is pinned to Termux packages commit 463d49939b992e4ea5acd12e636c4053fb8b3377.
# PRoot is compiled from the official Termux package recipe; no third-party prebuilt executable is used.

readonly TERMUX_PACKAGES_REF="463d49939b992e4ea5acd12e636c4053fb8b3377"
readonly WORK_DIR="${RUNNER_TEMP:-/tmp}/penguos-termux-packages"
readonly APP_JNI_DIR="PenguOS/app/src/main/jniLibs/arm64-v8a"

rm -rf "$WORK_DIR"
git clone --filter=blob:none https://github.com/termux/termux-packages.git "$WORK_DIR"
git -C "$WORK_DIR" checkout --detach "$TERMUX_PACKAGES_REF"

(
  cd "$WORK_DIR"
  ./scripts/run-docker.sh bash -lc '
    set -euo pipefail
    cd /home/builder/termux-packages

    ./build-package.sh -I -a aarch64 proot

    source scripts/properties.sh
    PREFIX="$TERMUX__PREFIX"
    PACKAGE="$(find output -maxdepth 1 -type f -name "proot_*_aarch64.deb" -print -quit)"
    test -n "$PACKAGE"

    STAGE="output/penguos-proot-stage"
    BUNDLE="output/penguos-native"
    rm -rf "$STAGE" "$BUNDLE"
    mkdir -p "$STAGE" "$BUNDLE"
    dpkg-deb -x "$PACKAGE" "$STAGE"

    PROOT_BIN="$(find "$STAGE" -type f -path "*/bin/proot" -print -quit)"
    PROOT_LOADER="$(find "$STAGE" -type f -path "*/libexec/proot/loader" -print -quit)"
    test -s "$PROOT_BIN"
    test -s "$PROOT_LOADER"

    install -m 0755 "$PROOT_BIN" "$BUNDLE/libproot.so"
    install -m 0755 "$PROOT_LOADER" "$BUNDLE/libproot-loader.so"

    # Copy only non-platform DT_NEEDED dependencies from the pinned Termux prefix.
    readelf -d "$PROOT_BIN" |
      grep -o "Shared library: \[[^]]*\]" |
      cut -d "[" -f 2 | tr -d "]" |
      while IFS= read -r soname; do
        case "$soname" in
          libc.so|libm.so|libdl.so|liblog.so|libandroid.so|libc++_shared.so) continue ;;
        esac
        candidate="$(find "$PREFIX/lib" -maxdepth 1 -name "$soname" -print -quit)"
        if [ -z "$candidate" ]; then
          echo "Missing required PRoot dependency: $soname" >&2
          exit 42
        fi
        install -m 0755 "$(readlink -f "$candidate")" "$BUNDLE/$soname"
      done

    readelf -h "$BUNDLE/libproot.so" | grep -q "AArch64"
    readelf -h "$BUNDLE/libproot-loader.so" | grep -q "AArch64"
    readelf -d "$BUNDLE/libproot.so" | grep "NEEDED" || true
    (cd "$BUNDLE" && sha256sum * > SHA256SUMS)
    test -s "$BUNDLE/libproot.so"
    test -s "$BUNDLE/libproot-loader.so"
  '
)

mkdir -p "$APP_JNI_DIR"
find "$APP_JNI_DIR" -maxdepth 1 -type f -name "libproot*" -delete
cp "$WORK_DIR/output/penguos-native/"* "$APP_JNI_DIR/"
test -s "$APP_JNI_DIR/libproot.so"
test -s "$APP_JNI_DIR/libproot-loader.so"
sha256sum "$APP_JNI_DIR"/*
