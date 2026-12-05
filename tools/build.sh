#!/bin/sh
# Builds dist/Reze Client Setup.exe
set -e
ROOT=$(cd "$(dirname "$0")/.." && pwd)
B=$ROOT/build
rm -rf "$B"; mkdir -p "$B/icons" "$B/payload/site-packages" "$ROOT/setup/payload" "$ROOT/dist"

# 0. the Reze mod (needs the yarn mappings for 1.21.11, see mod/build.sh)
if [ ! -d "${YARN_DIR:-/tmp/yarn/mappings}" ]; then
  git clone -q --depth 1 -b 1.21.11 --filter=blob:none --sparse https://github.com/FabricMC/yarn.git /tmp/yarn
  (cd /tmp/yarn && git sparse-checkout set mappings)
fi
sh "$ROOT/mod/build.sh"
mkdir -p "$ROOT/app/mods" && cp "$ROOT/mod/build/reze-client.jar" "$ROOT/app/mods/"

# 1. icons (pre-rendered in tools/icons; re-render with tools/render_icons.py if the logo changes)
if [ -f "$ROOT/tools/icons/256.png" ]; then cp "$ROOT"/tools/icons/*.png "$B/icons/"; else python3 -I "$ROOT/tools/render_icons.py" "$ROOT/app/ui/icon.svg" "$B/icons"; fi
ICONS="$B/icons/256.png $B/icons/64.png $B/icons/48.png $B/icons/32.png $B/icons/24.png $B/icons/16.png"
python3 -I "$ROOT/tools/mksyso.py" "$ROOT/stub/rsrc_windows_amd64.syso" "$ROOT/tools/app.manifest" $ICONS
cp "$ROOT/stub/rsrc_windows_amd64.syso" "$ROOT/setup/rsrc_windows_amd64.syso"

# 2. Python packages for Windows (cp312, 64-bit), unpacked into site-packages
pip download -q --only-binary=:all: --platform win_amd64 --python-version 3.12 --implementation cp \
  -d "$B/wheels" minecraft-launcher-lib requests
for w in "$B"/wheels/*.whl; do (cd "$B/payload/site-packages" && unzip -q -o "$w"); done

# 3. launcher files
mkdir -p "$B/payload/app"
cp -r "$ROOT/app/main.py" "$ROOT/app/reze" "$ROOT/app/ui" "$ROOT/app/mods" "$B/payload/app/"
VERSION=$(tr -d ' \r\n' < "$ROOT/VERSION")
printf '%s' "$VERSION" > "$B/payload/app/VERSION"
find "$B/payload" -name __pycache__ -prune -exec rm -rf {} +
(cd "$B/payload" && rm -f "$ROOT/setup/payload/app.zip" && zip -q -r -9 "$ROOT/setup/payload/app.zip" app site-packages)

# 4. exes
cd "$ROOT/stub"
GOOS=windows GOARCH=amd64 CGO_ENABLED=0 go build -trimpath -ldflags "-s -w -H=windowsgui" -o "$ROOT/setup/payload/stub.exe" .
cd "$ROOT/setup"
GOOS=windows GOARCH=amd64 CGO_ENABLED=0 go vet . || true
GOOS=windows GOARCH=amd64 CGO_ENABLED=0 go build -trimpath -ldflags "-s -w -H=windowsgui -X main.appVersion=$VERSION" -o "$ROOT/dist/Reze-Client-Setup.exe" .
(cd "$ROOT/dist" && sha256sum Reze-Client-Setup.exe > SHA256SUMS)
echo "built Reze Client $VERSION"
ls -la "$ROOT/dist"
