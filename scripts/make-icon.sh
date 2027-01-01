#!/usr/bin/env bash
# Gera icon.png (512x512) e icon.ico (16..256) do desktop a partir de um PNG/JPG/SVG quadrado ou nao.
# Uso: ./scripts/make-icon.sh caminho/para/icone.png
set -euo pipefail

SRC="${1:-}"
if [ -z "$SRC" ] || [ ! -f "$SRC" ]; then
  echo "Uso: $0 caminho/para/icone.png" >&2
  exit 1
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
RES_DIR="$SCRIPT_DIR/../desktop/src/main/resources"
mkdir -p "$RES_DIR"

TMP_PNG="$(mktemp --suffix=.png)"
trap 'rm -f "$TMP_PNG"' EXIT

EXT="${SRC##*.}"
EXT_LOWER="$(echo "$EXT" | tr '[:upper:]' '[:lower:]')"

if [ "$EXT_LOWER" = "svg" ]; then
  if command -v rsvg-convert >/dev/null 2>&1; then
    rsvg-convert -w 1024 -h 1024 -b none "$SRC" -o "$TMP_PNG"
  elif command -v inkscape >/dev/null 2>&1; then
    inkscape "$SRC" --export-type=png --export-width=1024 --export-height=1024 --export-filename="$TMP_PNG"
  else
    echo "Para SVG instale librsvg (rsvg-convert) ou inkscape, ou exporte um PNG grande (1024x1024)." >&2
    exit 1
  fi
  INPUT="$TMP_PNG"
else
  INPUT="$SRC"
fi

python3 - "$INPUT" "$RES_DIR" <<'PY'
import sys
from PIL import Image, ImageOps

src_path, res_dir = sys.argv[1], sys.argv[2]
im = Image.open(src_path).convert("RGBA")
resample = getattr(Image, "Resampling", Image).LANCZOS

side = max(im.size)
canvas = Image.new("RGBA", (side, side), (0, 0, 0, 0))
canvas.paste(im, ((side - im.width) // 2, (side - im.height) // 2))
square = canvas.resize((1024, 1024), resample)

png_out = f"{res_dir}/icon.png"
ico_out = f"{res_dir}/icon.ico"
square.resize((512, 512), resample).save(png_out, format="PNG")
square.save(ico_out, format="ICO", sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)])

check_ico = Image.open(ico_out)
print(f"Gerado {png_out} (512x512) e {ico_out} ({len(check_ico.ico.sizes())} tamanhos)")
PY
