#!/usr/bin/env bash
# Unggah APK rilis ke server update VIBELYS (Cloudflare Worker + R2) supaya aplikasi bisa update langsung (OTA).
#
#   UPDATE_URL=https://xxx.workers.dev UPDATE_ADMIN_TOKEN=... \
#     ./scripts/publish-update.sh APK VERSI VERSIONCODE [catatan.md]
#
# UPDATE_ADMIN_TOKEN = ADMIN_TOKEN Worker (akses owner). Dipanggil otomatis dari .github/workflows/release.yml.
set -euo pipefail

APK="${1:?pemakaian: publish-update.sh APK VERSI VERSIONCODE [catatan.md]}"
VERSION="${2:?versi kosong (contoh 2.1.18)}"
CODE="${3:?versionCode kosong}"
NOTES_FILE="${4:-}"
: "${UPDATE_URL:?UPDATE_URL belum diisi}"
: "${UPDATE_ADMIN_TOKEN:?UPDATE_ADMIN_TOKEN belum diisi}"

[ -f "$APK" ] || { echo "APK tidak ditemukan: $APK" >&2; exit 1; }
BASE="${UPDATE_URL%/}"
SHA="$(sha256sum "$APK" | cut -d' ' -f1)"
echo "Mengunggah $APK ($(du -h "$APK" | cut -f1)) sebagai $VERSION, sha256=$SHA"

curl -fsS -X PUT "$BASE/admin/api/release/apk?version=$VERSION&sha256=$SHA" \
  -H "Authorization: Bearer $UPDATE_ADMIN_TOKEN" \
  -H "Content-Type: application/vnd.android.package-archive" \
  --data-binary "@$APK"
echo

NOTES=""
[ -n "$NOTES_FILE" ] && [ -f "$NOTES_FILE" ] && NOTES="$(cat "$NOTES_FILE")"
BODY="$(VERSION="$VERSION" CODE="$CODE" NOTES="$NOTES" python3 -c '
import json, os
print(json.dumps({"version": os.environ["VERSION"], "version_code": int(os.environ["CODE"]), "notes": os.environ["NOTES"], "published": True}))
')"

curl -fsS -X POST "$BASE/admin/api/release" \
  -H "Authorization: Bearer $UPDATE_ADMIN_TOKEN" \
  -H "Content-Type: application/json" \
  --data "$BODY"
echo
echo "Selesai: versi $VERSION ($CODE) sekarang ditawarkan ke aplikasi."
