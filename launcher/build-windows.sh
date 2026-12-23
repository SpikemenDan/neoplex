#!/bin/sh
# Builds dist/Neoplex-Launcher.exe on any system with Go. Usage: ./build-windows.sh
set -eu
cd "$(dirname "$0")"
V=${LAUNCHER_VERSION:-$(cat VERSION)}
go run github.com/tc-hib/go-winres@v0.3.3 simply --arch amd64 --icon assets/icon.png --manifest gui \
  --product-name "Neoplex Launcher" --file-description "Neoplex Launcher" --original-filename Neoplex-Launcher.exe \
  --product-version "$V" --file-version "$V"
mkdir -p dist
CGO_ENABLED=0 GOOS=windows GOARCH=amd64 go build -trimpath -ldflags "-s -w -H windowsgui -X main.version=$V" -o dist/Neoplex-Launcher.exe .
rm -f rsrc_windows_*.syso
ls -l dist/Neoplex-Launcher.exe
