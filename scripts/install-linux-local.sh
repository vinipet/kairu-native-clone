#!/usr/bin/env bash
# Instala o PO4 Desktop como app local no Linux (menu de aplicativos + icone + JRE embutido).
# Nao altera banco (~/.local/share/kairu) nem comandos CLI (kairu, kairu_Desk).
# Uso: ./scripts/install-linux-local.sh [versao]   (ex: ./scripts/install-linux-local.sh 0.1.1)
set -euo pipefail

VERSION="${1:-0.1.1}"
if [[ ! "$VERSION" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
  echo "Versao invalida '$VERSION'. Use x.y.z (ex: 0.1.0)." >&2
  exit 1
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(dirname "$SCRIPT_DIR")"
JDK21="${KAIRU_JDK21_HOME:-$HOME/.local/share/jdks/jdk21}"
if [ ! -x "$JDK21/bin/java" ]; then
  JDK21="$(dirname "$(dirname "$(readlink -f "$(command -v java)")")")"
fi

UBER_JAR="$REPO_ROOT/desktop/build/compose/jars/kairu-desktop-linux-x64-1.0.0.jar"
if [ -f "$UBER_JAR" ]; then
  mkdir -p /tmp/kairu-uber-backup
  mv "$UBER_JAR" "/tmp/kairu-uber-backup/kairu-desktop-$(date +%s).jar"
fi

echo "[1/3] Gerando distribuivel Linux (com JRE embutido)..."
(cd "$REPO_ROOT/desktop" && JAVA_HOME="$JDK21" ./gradlew --no-daemon createDistributable "-PkairuVersion=$VERSION" --console=plain)

APP_DIR="$REPO_ROOT/desktop/build/compose/binaries/main/app/PO4"
if [ ! -x "$APP_DIR/bin/PO4" ]; then
  echo "Binario nao encontrado em $APP_DIR/bin/PO4" >&2
  exit 1
fi

TARGET_DIR="/opt/po4-$VERSION"
TMP_LINK="/opt/po4.next.$$"
DESKTOP_TMP="$(mktemp)"
trap 'rm -f "$DESKTOP_TMP"' EXIT

cat > "$DESKTOP_TMP" <<EOF
[Desktop Entry]
Type=Application
Name=PO4
Comment=Cronometro de foco e cotas de estudo
Exec=/opt/po4/bin/PO4
Icon=po4
Terminal=false
StartupNotify=true
StartupWMClass=MainKt
Categories=Education;Utility;
EOF

echo "[2/3] Copiando para $TARGET_DIR (sudo)..."
sudo mkdir -p "$TARGET_DIR"
sudo cp -a "$APP_DIR/." "$TARGET_DIR/"
sudo chmod 755 "$TARGET_DIR/bin/PO4"
sudo ln -sfn "$TARGET_DIR" "$TMP_LINK"
sudo mv -Tf "$TMP_LINK" /opt/po4

echo "[3/3] Instalando icone e entrada no menu..."
ICON_PNG="$REPO_ROOT/desktop/src/main/resources/icon.png"
ICON_TMP_DIR="$(mktemp -d)"
python3 - "$ICON_PNG" "$ICON_TMP_DIR" <<'PY' || cp "$ICON_PNG" "$ICON_TMP_DIR/512x512.png"
import sys
from pathlib import Path
from PIL import Image
src = Image.open(sys.argv[1]).convert("RGBA")
out = Path(sys.argv[2])
for s in (16, 24, 32, 48, 64, 128, 256, 512):
    img = src if s == src.width else src.resize((s, s), Image.LANCZOS)
    img.save(out / f"{s}x{s}.png")
PY
[ -f "$ICON_TMP_DIR/512x512.png" ] || cp "$ICON_PNG" "$ICON_TMP_DIR/512x512.png"

USER_ICON_BASE="$HOME/.local/share/icons/hicolor"
for f in "$ICON_TMP_DIR"/*.png; do
  sz="$(basename "$f" .png)"
  mkdir -p "$USER_ICON_BASE/${sz}/apps"
  cp "$f" "$USER_ICON_BASE/${sz}/apps/po4.png"
done
if command -v gtk-update-icon-cache >/dev/null 2>&1; then
  gtk-update-icon-cache -f -t "$USER_ICON_BASE" || true
fi

for f in "$ICON_TMP_DIR"/*.png; do
  sz="$(basename "$f" .png)"
  sudo install -Dm 644 "$f" "/usr/share/icons/hicolor/${sz}/apps/po4.png"
done
rm -r "$ICON_TMP_DIR"

if command -v gtk-update-icon-cache >/dev/null 2>&1; then
  sudo gtk-update-icon-cache -f -t /usr/share/icons/hicolor || true
fi

sudo install -Dm 644 "$DESKTOP_TMP" /usr/share/applications/po4.desktop
if [ -f /usr/share/applications/kairu.desktop ]; then
  sudo mv -f /usr/share/applications/kairu.desktop /usr/share/applications/kairu.desktop.bak
fi
if command -v update-desktop-database >/dev/null 2>&1; then
  sudo update-desktop-database /usr/share/applications || true
fi

echo "Instalado em $TARGET_DIR (link /opt/po4). Abra 'PO4' no menu de aplicativos ou rode /opt/po4/bin/PO4."
