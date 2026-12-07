#!/usr/bin/env bash
# Regenerates the PNG icons of the installable web app from the brand icon (Sobre-IO marca, version 1).
# macOS only: it renders the SVG with Quick Look (qlmanage) and resizes with sips.
#   tools/web-icons.sh [path/to/sobre-io-icono-app-claro.svg]
# Default source: sobre_io_marca/ next to this repository (or next to worktrees/): sobre-io-icono-app-claro.svg next to this repository. Writes to
# shared/src/wasmJsMain/resources/icons/: icon-192/512 (any), icon-maskable-192/512 (the icon at 80% on the
# paper colour, inside the safe zone of the maskable spec) and apple-touch-icon (180).
set -euo pipefail
cd "$(dirname "$0")/.."
SRC="${1:-}"
if [ -z "$SRC" ]; then
    for dir in ../sobre_io_marca ../../sobre_io_marca; do # from the main checkout, from a worktree
        [ -f "$dir/sobre-io-icono-app-claro.svg" ] && SRC="$dir/sobre-io-icono-app-claro.svg"
    done
fi
[ -f "$SRC" ] || { echo "Brand icon not found: pass the path to sobre-io-icono-app-claro.svg" >&2; exit 1; }
OUT=shared/src/wasmJsMain/resources/icons
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
mkdir -p "$OUT"

# An SVG that holds the whole icon, drawn at 80% and centred on the paper colour
python3 - "$SRC" "$WORK/maskable.svg" <<'PY'
import re, sys
svg = open(sys.argv[1], encoding="utf-8").read()
inner = re.sub(r'^.*?<svg[^>]*>', '', svg, flags=re.S)
inner = inner.rsplit('</svg>', 1)[0]
inner = re.sub(r'<title>.*?</title>', '', inner, flags=re.S)
open(sys.argv[2], "w", encoding="utf-8").write(
    '<svg xmlns="http://www.w3.org/2000/svg" width="1024" height="1024" viewBox="0 0 1024 1024">'
    '<rect width="1024" height="1024" fill="#ffffff"/>'
    '<g transform="translate(102.4 102.4) scale(0.8)">' + inner + '</g></svg>')
PY

render() { # svg size out
    qlmanage -t -s 1024 -o "$WORK" "$1" >/dev/null 2>&1
    sips -z "$2" "$2" "$WORK/$(basename "$1").png" --out "$3" >/dev/null
}
for size in 192 512; do
    render "$SRC" "$size" "$OUT/icon-$size.png"
    render "$WORK/maskable.svg" "$size" "$OUT/icon-maskable-$size.png"
done
render "$SRC" 180 "$OUT/apple-touch-icon.png"
ls -l "$OUT"
