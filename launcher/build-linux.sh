#!/bin/sh
# Builds dist/Neoplex-Server-Linux.tar.gz (or beta variant), the host's app. Needs Linux, gcc and:
# libx11-dev libx11-xcb-dev libxkbcommon-x11-dev libxcursor-dev libxfixes-dev libegl-dev libgles-dev libvulkan-dev pkg-config
# Usage: ./build-linux.sh [beta]
set -eu
cd "$(dirname "$0")"
V=${LAUNCHER_VERSION:-$(cat VERSION)}
CHANNEL=${LAUNCHER_CHANNEL:-release}
for arg in "$@"; do
  case "$arg" in
    beta) CHANNEL=beta ;;
    release) CHANNEL=release ;;
    *) echo "Unknown option: $arg" >&2; exit 2 ;;
  esac
done
BIN=neoplex-server
APP_ID=dev.neoplex.server
OUT=Neoplex-Server-Linux.tar.gz
if [ "$CHANNEL" = beta ]; then
  BIN=neoplex-server-beta
  APP_ID=dev.neoplex.server.beta
  OUT=Neoplex-Server-Beta-Linux.tar.gz
fi
W="server/linux/window/$BIN-window"
rm -f server/linux/window/neoplex-server*-window
trap 'rm -f "dist/$BIN" "$W"' EXIT
# X11 only: Ubuntu's own title bar works there, also on Wayland.
CGO_ENABLED=1 GOARCH=amd64 go build -trimpath -tags nowayland \
  -ldflags "-s -w -X main.version=$V -X neoplex.dev/launcher/core.channel=$CHANNEL -X gioui.org/app.ID=$APP_ID" \
  -o "$W" ./server
mkdir -p dist
CGO_ENABLED=0 GOARCH=amd64 go build -trimpath \
  -ldflags "-s -w -X main.version=$V -X neoplex.dev/launcher/core.channel=$CHANNEL" \
  -o "dist/$BIN" ./server/linux
tar -C dist --owner=0 --group=0 -czf "dist/$OUT" "$BIN"
ls -l "dist/$OUT"
