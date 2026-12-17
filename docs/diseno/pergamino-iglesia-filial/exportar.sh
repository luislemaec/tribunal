#!/usr/bin/env bash
# Exporta los pergaminos a PDF (A1 vertical) y PNG con Chrome.
# Uso: bash exportar.sh
cd "$(dirname "$0")" || exit 1
R=$(pwd -W 2>/dev/null || pwd)
C="${CHROME:-/c/Program Files/Google/Chrome/Application/chrome.exe}"
O=(--headless=new --disable-gpu --allow-file-access-from-files "--user-data-dir=$(mktemp -d)")
exportar() { # nombre de salida, página
  local url="file:///$R/$2"
  "$C" "${O[@]}" --no-pdf-header-footer "--print-to-pdf=$R/$1.pdf" "$url"
  "$C" "${O[@]}" --hide-scrollbars --window-size=2245,3179 --force-device-scale-factor=1.5 "--screenshot=$R/$1.png" "$url"
}
exportar pergamino-ejemplo "pergamino.html"
exportar pergamino-sin-marco "pergamino.html?sin-marco"
exportar pergamino-moderno "pergamino-moderno.html"
