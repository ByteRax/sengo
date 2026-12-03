#!/bin/sh
set -eu

# Download only the pinned PP-OCRv4 detection and recognition models and dictionary.
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
dest="$root/app/src/main/assets/ocr"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT HUP INT TERM
base=https://raw.githubusercontent.com/hzkitty/RapidOCR4j-Android/8e11959786c0fe609c68f4b133ee3210940a0df8/OcrLibrary/src/main/assets
curl -fLsS "$base/ch_PP-OCRv4_det_infer.onnx" -o "$tmp/det.onnx"
curl -fLsS "$base/ch_PP-OCRv4_rec_infer.onnx" -o "$tmp/rec.onnx"
curl -fLsS https://raw.githubusercontent.com/PaddlePaddle/PaddleOCR/8cce9b6fd7ccb50226d0c38f94054d81c29b8184/ppocr/utils/ppocr_keys_v1.txt -o "$tmp/keys.raw"
# The upstream dictionary has no final newline; preserve its characters and normalize that delimiter.
python3 - "$tmp/keys.raw" "$tmp/keys.txt" <<'PY'
import pathlib, sys
raw = pathlib.Path(sys.argv[1]).read_bytes()
pathlib.Path(sys.argv[2]).write_bytes(raw.rstrip(b'\n') + b'\n')
PY
python3 - "$tmp" <<'PY'
import hashlib, pathlib, sys
expected = {
    'det.onnx': 'd2a7720d45a54257208b1e13e36a8479894cb74155a5efe29462512d42f49da9',
    'rec.onnx': '48fc40f24f6d2a207a2b1091d3437eb3cc3eb6b676dc3ef9c37384005483683b',
    'keys.txt': 'a1c84d9bdb9ab29043c58896224d32941783eb821629618416dcb08f12886492',
}
for name, digest in expected.items():
    if hashlib.sha256((pathlib.Path(sys.argv[1]) / name).read_bytes()).hexdigest() != digest:
        raise SystemExit('SHA-256 mismatch: ' + name)
PY
mkdir -p "$dest"
for name in det.onnx rec.onnx keys.txt; do
    if [ -e "$dest/$name" ]; then
        cmp -s "$tmp/$name" "$dest/$name" || {
            printf 'Refusing to overwrite different file: %s\n' "$dest/$name" >&2
            exit 1
        }
    else
        cp "$tmp/$name" "$dest/$name"
    fi
done
printf 'Verified PP-OCRv4 models and dictionary installed in %s\n' "$dest"
