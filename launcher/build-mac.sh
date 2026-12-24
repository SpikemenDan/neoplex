#!/bin/sh
# Builds dist/Neoplex-Launcher-Mac.zip, or dist/Neoplex-Server-Mac.zip for the host, for Apple silicon
# and Intel. Needs a Mac with Go and Xcode's tools. Usage: ./build-mac.sh [server]
set -eu
cd "$(dirname "$0")"
V=${LAUNCHER_VERSION:-$(cat VERSION)}
NAME=Launcher SRC=. ICON=icon ID=launcher
if [ "${1:-}" = server ]; then NAME=Server SRC=./server ICON=server ID=server; fi
APP="dist/Neoplex $NAME.app"
export CGO_ENABLED=1 MACOSX_DEPLOYMENT_TARGET=12.0
rm -rf "$APP" dist/tmp
mkdir -p "$APP/Contents/MacOS" "$APP/Contents/Resources" dist/tmp/icon.iconset
for arch in arm64 amd64; do
  GOARCH=$arch go build -trimpath -ldflags "-s -w -X main.version=$V" -o dist/tmp/$arch $SRC
done
lipo -create -output "$APP/Contents/MacOS/Neoplex$NAME" dist/tmp/arm64 dist/tmp/amd64
for n in 16 32 128 256; do
  sips -z $n $n assets/$ICON.png --out dist/tmp/icon.iconset/icon_${n}x$n.png >/dev/null
  sips -z $((n * 2)) $((n * 2)) assets/$ICON.png --out dist/tmp/icon.iconset/icon_${n}x$n@2x.png >/dev/null
done
iconutil -c icns -o "$APP/Contents/Resources/icon.icns" dist/tmp/icon.iconset
cat > "$APP/Contents/Info.plist" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
<key>CFBundleName</key><string>Neoplex $NAME</string>
<key>CFBundleDisplayName</key><string>Neoplex $NAME</string>
<key>CFBundleIdentifier</key><string>dev.neoplex.$ID</string>
<key>CFBundleExecutable</key><string>Neoplex$NAME</string>
<key>CFBundleIconFile</key><string>icon</string>
<key>CFBundlePackageType</key><string>APPL</string>
<key>CFBundleShortVersionString</key><string>$V</string>
<key>CFBundleVersion</key><string>$V</string>
<key>LSMinimumSystemVersion</key><string>12.0</string>
<key>NSHighResolutionCapable</key><true/>
</dict></plist>
PLIST
# Signed without an Apple account. Without any signature macOS calls the app
# damaged; with this one, players can allow it in Privacy & Security.
codesign --force --sign - "$APP"
codesign --verify --strict "$APP"
rm -rf dist/tmp dist/Neoplex-$NAME-Mac.zip
ditto -c -k --keepParent "$APP" dist/Neoplex-$NAME-Mac.zip
ls -l dist/Neoplex-$NAME-Mac.zip
