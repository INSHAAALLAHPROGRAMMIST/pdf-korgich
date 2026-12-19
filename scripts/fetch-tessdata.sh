#!/bin/sh
# OCR til modellarini (tessdata_fast, Apache-2.0) ilova resurslariga yuklaydi.
# Modellar repoda saqlanmaydi (~16 MB); APK yiğişdan oldin şu skript işlatiladi.
set -eu
TAG=4.1.0
DIR="$(cd "$(dirname "$0")/.." && pwd)/app/src/main/assets/tessdata"
mkdir -p "$DIR"
for lang in uzb uzb_cyrl aze rus eng; do
  if [ ! -s "$DIR/$lang.traineddata" ]; then
    echo "yuklanmoqda: $lang"
    curl -fsSL --retry 3 -o "$DIR/$lang.traineddata" \
      "https://github.com/tesseract-ocr/tessdata_fast/raw/$TAG/$lang.traineddata"
  fi
done
ls -l "$DIR"
