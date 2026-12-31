#!/usr/bin/env bash
# Diňe şahsy maglumat bolmadyk synag emulýatory üçin.
set -euo pipefail
cd "$(dirname "$0")/.."
device="${ANDROID_SERIAL:-$(adb get-serialno)}"
[[ "$device" == emulator-* ]] || { echo "Android emulýatoryny saýlaň." >&2; exit 1; }
[[ ! -e app/google-services.json ]] || { echo "Ekran synagy üçin Firebase sazlanmadyk debug wersiýasy gerek." >&2; exit 1; }
target=tm.dafcargo.asia.debug
runner="$target.test/androidx.test.runner.AndroidJUnitRunner"
out=$(mktemp -d "app/build/emulator-qa-XXXXXXXX")
echo "Synag netijeleri $out bukjasynda."
device_adb() { adb -s "$device" "$@"; }
device_adb install -r -t app/build/outputs/apk/debug/app-debug.apk
device_adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
device_adb shell am instrument -w -r -e capture true -e class tm.dafcargo.asia.ScreenCaptureTest "$runner" | tee "$out/capture.log"
if grep -q '^OK (1 test)' "$out/capture.log"; then
    for screen in karta chat hasap sazlamalar; do
        device_adb exec-out run-as "$target" cat "cache/$screen.png" > "$out/$screen.png"
    done
    python3 - "$out" <<'PY'
from pathlib import Path
import sys
for image in Path(sys.argv[1]).glob('*.png'):
    data=image.read_bytes()
    if not (data.startswith(b'\x89PNG\r\n\x1a\n') and data.endswith(b'IEND\xaeB`\x82')):
        raise SystemExit(f"{image} doly ýazylmady")
PY
fi
device_adb shell am instrument -w -r -e notClass tm.dafcargo.asia.ScreenCaptureTest "$runner" | tee "$out/tests.log"
grep -q '^OK (1 test)' "$out/capture.log"
grep -Eq '^OK \([1-9][0-9]* tests?\)' "$out/tests.log"
