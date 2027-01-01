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
import struct
import sys
from PIL import Image

src_path, res_dir = sys.argv[1], sys.argv[2]
im = Image.open(src_path).convert("RGBA")
resample = getattr(Image, "Resampling", Image).LANCZOS

side = max(im.size)
canvas = Image.new("RGBA", (side, side), (0, 0, 0, 0))
canvas.paste(im, ((side - im.width) // 2, (side - im.height) // 2))
square = canvas.resize((1024, 1024), resample)

png_out = f"{res_dir}/icon.png"
ico_out = f"{res_dir}/icon.ico"
sizes = [(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)]

square.resize((512, 512), resample).save(png_out, format="PNG")


def dib_entry(size: int, img: Image.Image) -> bytes:
    bmp_header = struct.pack("<IiiHHIIiiII", 40, size, size * 2, 1, 32, 0, size * size * 4, 0, 0, 0, 0)
    pixels = bytearray()
    and_rows = bytearray()
    and_stride = ((size + 31) // 32) * 4
    px = img.load()
    for y in range(size - 1, -1, -1):
        row_mask = bytearray(and_stride)
        for x in range(size):
            r, g, b, a = px[x, y]
            pixels.extend((b, g, r, a))
            if a < 128:
                row_mask[x // 8] |= 0x80 >> (x % 8)
        and_rows.extend(row_mask)
    return bmp_header + bytes(pixels) + bytes(and_rows)


icons = [dib_entry(s, square.resize((s, s), resample)) for (s, _) in sizes]
header = struct.pack("<HHH", 0, 1, len(icons))
offset = 6 + 16 * len(icons)
entries = bytearray()
for (w, h), data in zip(sizes, icons):
    wb = 0 if w >= 256 else w
    hb = 0 if h >= 256 else h
    entries.extend(struct.pack("<BBBBHHII", wb, hb, 0, 0, 1, 32, len(data), offset))
    offset += len(data)
with open(ico_out, "wb") as f:
    f.write(header + entries + b"".join(icons))

check_ico = Image.open(ico_out)
print(f"Gerado {png_out} (512x512) e {ico_out} ({len(check_ico.ico.sizes())} tamanhos, BMP/DIB)")
PY
