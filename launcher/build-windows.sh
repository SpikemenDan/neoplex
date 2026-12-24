#!/bin/sh
# Builds dist/Neoplex-Launcher.exe on any system with Go, or dist/Neoplex-Server.exe
# for the host. Usage: ./build-windows.sh [server]
set -eu
cd "$(dirname "$0")"
V=${LAUNCHER_VERSION:-$(cat VERSION)}
NAME=Launcher SRC=. ICON=icon
if [ "${1:-}" = server ]; then NAME=Server SRC=./server ICON=server; fi
go run github.com/tc-hib/go-winres@v0.3.3 simply --arch amd64 --icon assets/$ICON.png --manifest gui --out $SRC/rsrc \
  --product-name "Neoplex $NAME" --file-description "Neoplex $NAME" --original-filename Neoplex-$NAME.exe \
  --product-version "$V" --file-version "$V"
mkdir -p dist
CGO_ENABLED=0 GOOS=windows GOARCH=amd64 go build -trimpath -ldflags "-s -w -H windowsgui -X main.version=$V" -o dist/Neoplex-$NAME.exe $SRC
rm -f $SRC/rsrc_windows_*.syso
ls -l dist/Neoplex-$NAME.exe
