#!/usr/bin/env bash
# Pasang SDK/NDK dengan retry: sdkmanager di runner kadang gagal fetch daftar paket.
SM="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
yes | "$SM" --licenses > /dev/null 2>&1 || true

echo "== platform yang tersedia =="
"$SM" --list 2>/dev/null | grep -E "platforms;android-3[5-9]" || true

for attempt in 1 2 3; do
  for platform in "platforms;android-37" "platforms;android-37.0"; do
    echo "== percobaan $attempt: $platform =="
    if "$SM" "$platform" "ndk;27.0.12077973" "cmake;3.22.1"; then
      echo "SDK terpasang: $platform"
      exit 0
    fi
  done
  sleep 15
done
echo "Gagal memasang SDK" >&2
exit 1
