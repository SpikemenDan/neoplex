#!/bin/sh
# Builds dist/Neoplex-Server-Linux.tar.gz, the host's app. Needs Linux, gcc and:
# libx11-dev libx11-xcb-dev libxkbcommon-x11-dev libxcursor-dev libxfixes-dev libegl-dev libgles-dev libvulkan-dev pkg-config
set -eu
cd "$(dirname "$0")"
V=${LAUNCHER_VERSION:-$(cat VERSION)}
W=server/linux/window/neoplex-server-window
# X11 only: Ubuntu's own title bar works there, also on Wayland.
CGO_ENABLED=1 GOARCH=amd64 go build -trimpath -tags nowayland \
  -ldflags "-s -w -X main.version=$V -X gioui.org/app.ID=dev.neoplex.server" -o $W ./server
mkdir -p dist
trap 'rm -f dist/neoplex-server' EXIT
CGO_ENABLED=0 GOARCH=amd64 go build -trimpath -ldflags "-s -w -X main.version=$V" -o dist/neoplex-server ./server/linux
tar -C dist --owner=0 --group=0 -czf dist/Neoplex-Server-Linux.tar.gz neoplex-server
ls -l dist/Neoplex-Server-Linux.tar.gz
