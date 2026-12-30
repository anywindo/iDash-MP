#!/bin/sh
# Builds "build/iBooth Dash.app".
# Usage: ./build.sh [debug|release|run] [-Pgradle.property=value ...]
# Set CODESIGN_IDENTITY to choose a signing certificate, or "-" for ad-hoc signing.
set -eu
cd "$(dirname "$0")"

mode="${1:-debug}"
[ $# -gt 0 ] && shift
config=debug; kotlin=Debug
case "$mode" in
    debug|run) ;;
    release) config=release; kotlin=Release ;;
    *) echo "Usage: $0 [debug|release|run] [-Pkey=value ...]" >&2; exit 64 ;;
esac

(cd .. && ./gradlew ":core:link${kotlin}FrameworkMacosArm64" "$@")

export IDASH_CORE_CONFIG=$config
swift build -c "$config" --product IDash
bin="$(swift build -c "$config" --show-bin-path)"

app="build/iBooth Dash.app"
rm -rf "$app"
mkdir -p "$app/Contents/MacOS" "$app/Contents/Resources"
cp "$bin/IDash" "$app/Contents/MacOS/IDash"
cp Support/Info.plist "$app/Contents/Info.plist"
cp Support/AppIcon.icns "$app/Contents/Resources/"
cp -R ../shared/assets "$app/Contents/Resources/assets"
find "$app" -name .DS_Store -delete
xattr -cr "$app"

identity="${CODESIGN_IDENTITY:-$(security find-identity -v -p codesigning | awk '/Apple Development/ { print $2; exit }')}"
codesign --force --sign "${identity:--}" "$app" 2>/dev/null \
    || { [ -z "${CODESIGN_IDENTITY:-}" ] && codesign --force --sign - "$app"; }

echo "Built $(pwd)/$app"
[ "$mode" = run ] && open "$app"
exit 0
