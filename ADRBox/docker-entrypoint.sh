#!/bin/sh
set -eu

DATA_DIR="${ADRBOX_DATA_DIR:-/data}"
mkdir -p "$DATA_DIR"
chown 10001:10001 "$DATA_DIR"

exec gosu 10001:10001 "$@"
