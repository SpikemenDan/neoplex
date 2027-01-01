#!/bin/sh
# Builds dist/Neoplex-Launcher-Mac.zip (or beta / server variants) for Apple silicon and Intel.
# Needs a Mac with Go and Xcode's tools.
# Usage: ./build-mac.sh [server] [beta]
#   Also accepts: ./build-mac.sh beta | ./build-mac.sh server-beta | LAUNCHER_CHANNEL=beta
set -eu
cd "$(dirname "$0")"
V=${LAUNCHER_VERSION:-$(cat VERSION)}
CHANNEL=${LAUNCHER_CHANNEL:-release}
NAME=Launcher SRC=. ICON=icon ID=launcher
for arg in "$@"; do
  case "$arg" in
    server) NAME=Server SRC=./server ICON=server ID=server ;;
    beta) CHANNEL=beta ;;
    server-beta) NAME=Server SRC=./server ICON=server ID=server CHANNEL=beta ;;
    release) CHANNEL=release ;;
    *) echo "Unknown option: $arg" >&2; exit 2 ;;
  esac
done
APP_NAME="Neoplex $NAME"
EXEC="Neoplex$NAME"
OUT="Neoplex-$NAME-Mac.zip"
if [ "$CHANNEL" = beta ]; then
  APP_NAME="Neoplex $NAME Beta"
  EXEC="Neoplex${NAME}Beta"
  ID="$ID.beta"
  OUT="Neoplex-$NAME-Beta-Mac.zip"
  ICON="$ICON-beta"
fi
APP="dist/$APP_NAME.app"
export CGO_ENABLED=1 MACOSX_DEPLOYMENT_TARGET=12.0
rm -rf "$APP" dist/tmp
mkdir -p "$APP/Contents/MacOS" "$APP/Contents/Resources" dist/tmp/icon.iconset
for arch in arm64 amd64; do
  GOARCH=$arch go build -trimpath \
    -ldflags "-s -w -X main.version=$V -X neoplex.dev/launcher/core.channel=$CHANNEL" \
    -o dist/tmp/$arch $SRC
done
lipo -create -output "$APP/Contents/MacOS/$EXEC" dist/tmp/arm64 dist/tmp/amd64
for n in 16 32 128 256; do
  sips -z $n $n assets/$ICON.png --out dist/tmp/icon.iconset/icon_${n}x$n.png >/dev/null
  sips -z $((n * 2)) $((n * 2)) assets/$ICON.png --out dist/tmp/icon.iconset/icon_${n}x$n@2x.png >/dev/null
done
iconutil -c icns -o "$APP/Contents/Resources/icon.icns" dist/tmp/icon.iconset
cat > "$APP/Contents/Info.plist" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
<key>CFBundleName</key><string>$APP_NAME</string>
<key>CFBundleDisplayName</key><string>$APP_NAME</string>
<key>CFBundleIdentifier</key><string>dev.neoplex.$ID</string>
<key>CFBundleExecutable</key><string>$EXEC</string>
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
rm -rf dist/tmp "dist/$OUT"
ditto -c -k --keepParent "$APP" "dist/$OUT"
ls -l "dist/$OUT"
