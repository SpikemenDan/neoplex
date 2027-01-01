#!/bin/sh
# Builds dist/Neoplex-Launcher.exe (or beta / server variants) on any system with Go.
# Usage: ./build-windows.sh [server] [beta]
#   Also accepts: ./build-windows.sh beta | ./build-windows.sh server-beta | LAUNCHER_CHANNEL=beta
set -eu
cd "$(dirname "$0")"
V=${LAUNCHER_VERSION:-$(cat VERSION)}
CHANNEL=${LAUNCHER_CHANNEL:-release}
NAME=Launcher SRC=. ICON=icon
for arg in "$@"; do
  case "$arg" in
    server) NAME=Server SRC=./server ICON=server ;;
    beta) CHANNEL=beta ;;
    server-beta) NAME=Server SRC=./server ICON=server CHANNEL=beta ;;
    release) CHANNEL=release ;;
    *) echo "Unknown option: $arg" >&2; exit 2 ;;
  esac
done
PRODUCT="Neoplex $NAME"
OUT="Neoplex-$NAME"
if [ "$CHANNEL" = beta ]; then
  PRODUCT="Neoplex $NAME Beta"
  OUT="Neoplex-$NAME-Beta"
  ICON="$ICON-beta"
fi
go run github.com/tc-hib/go-winres@v0.3.3 simply --arch amd64 --icon assets/$ICON.png --manifest gui --out $SRC/rsrc \
  --product-name "$PRODUCT" --file-description "$PRODUCT" --original-filename "$OUT.exe" \
  --product-version "$V" --file-version "$V"
mkdir -p dist
CGO_ENABLED=0 GOOS=windows GOARCH=amd64 go build -trimpath \
  -ldflags "-s -w -H windowsgui -X main.version=$V -X neoplex.dev/launcher/core.channel=$CHANNEL" \
  -o "dist/$OUT.exe" $SRC
rm -f $SRC/rsrc_windows_*.syso
ls -l "dist/$OUT.exe"
