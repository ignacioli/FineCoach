#!/bin/bash
# AD-04 stage B Android adaptive icon (design/design-system/README.md §9.2).
# Foreground master: app-icon-light.png scaled to 72/108 of a transparent canvas, centred.
# Density copies: 108/162/216/324/432 px (mdpi..xxxhdpi). Background is a colour resource, not an image.
# Requires ImageMagick 7 (`magick`). Re-run after the master changes; AppIconAssetTests checks the sums.
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/../.." && pwd)
ASSETS=$ROOT/design/design-system/assets
RES=$ROOT/android/app/src/main/res
SRC=$ASSETS/app-icon-light.png
MASTER=$ASSETS/app-icon-android-foreground-b.png
SUMS=$ASSETS/app-icon-android-b.sha256
PNG=(-strip -define png:exclude-chunks=date,time -define png:color-type=6)

# 1024 px icon on a 1536 px canvas: 1024 / 1536 = 72 / 108.
magick "$SRC" -background none -gravity center -extent 1536x1536 "${PNG[@]}" "$MASTER"

for pair in mdpi:108 hdpi:162 xhdpi:216 xxhdpi:324 xxxhdpi:432; do
  density=${pair%%:*}; size=${pair##*:}
  mkdir -p "$RES/mipmap-$density"
  magick "$MASTER" -filter Lanczos -resize "${size}x${size}" "${PNG[@]}" "$RES/mipmap-$density/ic_launcher_foreground.png"
done

cd "$ROOT"
{
  shasum -a 256 design/design-system/assets/app-icon-light.png
  shasum -a 256 design/design-system/assets/app-icon-android-foreground-b.png
  for density in mdpi hdpi xhdpi xxhdpi xxxhdpi; do
    shasum -a 256 "android/app/src/main/res/mipmap-$density/ic_launcher_foreground.png"
  done
} > "$SUMS"
cat "$SUMS"
