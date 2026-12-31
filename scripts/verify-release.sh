#!/usr/bin/env bash
# scripts/verify-release.sh
#
# Empirically verifies, against the REAL signed release bundle (not a proxy/unsigned build):
#   REL-01: the com.google.android.wearable.standalone meta-data survives the R8 shrink pass
#           with value "true"; also confirms android:debuggable="true" is ABSENT.
#   REL-06: the permissions the merged manifest requests are exactly the module's ALLOWED
#           set: an extra one and a missing one both fail.
#   REL-02: the real per-device APK size (via bundletool build-apks in the default split mode
#           + get-size total, which computes the min/max download size across all device
#           configurations present in the APK Set -- the same math Google Play uses to
#           compute the delivered download) is under 5,000,000 bytes. Deliberately NOT using
#           --mode=universal here: a universal APK merges every ABI/density/language split
#           into one file, which only yields a conservative upper bound, not the real
#           per-device split-delivery size this check is meant to certify.
#   PLAT-02: package is com.app.deadlyloudmouthdice, and app-release.aab and phone-release.aab
#            carry the same (non-empty) signing-certificate SHA-256.
#   PLAT-03: versionCode == base + versionN from gradle.properties (2000000 app / 1000000 phone).
#   PLAT-04: app requires the watch feature, the com.google.android.wearable library and
#            standalone=true; phone must contain neither the watch feature nor any wearable ref.
#   REL-03:  zero renamed classes in the module's R8 mapping.txt (unobfuscated build).
#   REL-07:  array/android_wear_capabilities = ["deadly_loudmouth_dice"] survives R8 resource
#            shrinking in the bundle (retention lives in core/src/main/res/raw/dld_keep.xml).
#
# Usage: bash scripts/verify-release.sh [app|phone] [manifest.xml]   (default: app, the Wear artifact)
# With a manifest text file, only the permission set of that file is checked (no build, no SDK).
#
# bundletool is not assumed to be installed globally -- this script wraps a project-local
# standalone jar (downloaded from the google/bundletool GitHub releases page).
set -euo pipefail

# Resolved before the cd: the path is relative to the caller. A given but empty or missing file is an error.
MANIFEST_FILE=""
if [ "$#" -ge 2 ]; then MANIFEST_FILE="$(realpath -e -- "$2")"; fi

cd "$(dirname "$0")/.."  # repo root

MODULE="${1:-app}"
case "$MODULE" in
  app)
    VC_BASE=2000000
    ALLOWED="android.permission.VIBRATE com.app.deadlyloudmouthdice.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
    ;;
  phone)
    VC_BASE=1000000
    ALLOWED="android.permission.VIBRATE com.app.deadlyloudmouthdice.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
    ;;
  *) echo "usage: $0 [app|phone] [manifest.xml]" >&2; exit 2 ;;
esac

# Reads manifest text on stdin. Every <uses-permission*> element is a request (also -sdk-23, -sdk-m).
# Only the plain form that bundletool prints is reduced to its name. Anything else, such as another
# attribute, prefix or quote, or a comment, stays as it is and so counts as extra.
check_permissions() {
  local found wanted
  found="$(tr '\r\n' '  ' | grep -oE '<([[:alnum:]_.-]+:)?uses-permission[^>]*>?|<!--' | sed -E 's|^<uses-permission +android:name="([^"]*)" */?>$|\1|' | LC_ALL=C sort -u || true)"
  wanted="$(printf '%s\n' $ALLOWED | LC_ALL=C sort -u)"
  if [ "$found" = "$wanted" ]; then
    echo "PASS (REL-06): permissions are exactly: $(echo $found)"
    return 0
  fi
  echo "FAIL (REL-06): $MODULE permissions differ from the allowed set (- missing, + extra):" >&2
  LC_ALL=C comm -23 <(echo "$wanted") <(echo "$found") | sed '/^$/d; s/^/- /' >&2
  LC_ALL=C comm -13 <(echo "$wanted") <(echo "$found") | sed '/^$/d; s/^/+ /' >&2
  return 1
}

if [ -n "$MANIFEST_FILE" ]; then
  check_permissions < "$MANIFEST_FILE"
  exit
fi

BUNDLETOOL_JAR="tools/bundletool-all-1.18.3.jar"
if [ ! -f "$BUNDLETOOL_JAR" ]; then
  echo "ERROR: bundletool jar not found at $BUNDLETOOL_JAR" >&2
  echo "Download the standalone jar from https://github.com/google/bundletool/releases" >&2
  echo "and place it at $BUNDLETOOL_JAR (see docs/REPRODUCIBLE-BUILD.md)." >&2
  exit 1
fi
bundletool() {
  java -jar "$BUNDLETOOL_JAR" "$@"
}

export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
TMP_APKS=""
cleanup() {
  [ -n "$TMP_APKS" ] && rm -f "$TMP_APKS"
}
trap cleanup EXIT


echo "==> Building signed release bundle (./gradlew clean bundleRelease)..."
if ! ./gradlew clean bundleRelease; then
  echo "" >&2
  echo "AUTH-GATE: ./gradlew clean bundleRelease FAILED." >&2
  echo "This is the expected shape of failure if keystore.properties still holds" >&2
  echo "placeholder REPLACE_ME values (no real upload keystore generated yet)." >&2
  echo "Action needed: generate the upload keystore and fill in keystore.properties" >&2
  echo "(see the keytool command in keystore.properties' own header comment), then" >&2
  echo "re-run this script. Not proceeding to REL-01/REL-02 checks on a failed/unsigned build." >&2
  exit 1
fi

AAB="$MODULE/build/outputs/bundle/release/$MODULE-release.aab"
if [ ! -f "$AAB" ]; then
  echo "ERROR: expected bundle not found at $AAB after a reported-successful build" >&2
  exit 1
fi

TMP_APKS="$(mktemp -u --suffix=.apks)"

echo "==> Building split APK set from the signed bundle (default mode: one split-APK config per"
echo "    device, not a merged universal APK)..."
bundletool build-apks --bundle="$AAB" --output="$TMP_APKS" --overwrite

echo "==> Measuring real per-device size across all device configurations (bundletool get-size total)..."
SIZE_OUTPUT="$(bundletool get-size total --apks="$TMP_APKS")"
echo "$SIZE_OUTPUT"

HEADER_LINE="$(echo "$SIZE_OUTPUT" | head -n1 | tr -d '\r')"
if [ "$HEADER_LINE" != "MIN,MAX" ]; then
  echo "ERROR: unexpected bundletool get-size CSV header: $HEADER_LINE" >&2
  echo "Expected 'MIN,MAX' -- bundletool's CSV format may have changed; the column-2-is-MAX" >&2
  echo "assumption below no longer holds. Update the parsing logic before trusting the result." >&2
  exit 1
fi

MAX_SIZE="$(echo "$SIZE_OUTPUT" | tail -n +2 | awk -F, '{print $2}' | tr -d '\r' | sort -n | tail -1)"

if [ -z "${MAX_SIZE:-}" ]; then
  echo "ERROR: could not parse a size value from bundletool get-size total output above" >&2
  exit 1
fi

echo "==> Max reported size across configs: ${MAX_SIZE} bytes"
if [ "$MAX_SIZE" -ge 5000000 ]; then
  echo "FAIL (REL-02): size ${MAX_SIZE} bytes >= 5,000,000 bytes" >&2
  exit 1
fi
echo "PASS (REL-02): ${MAX_SIZE} bytes < 5,000,000 bytes"

echo "==> Dumping merged manifest from the bundle..."
MANIFEST="$(bundletool dump manifest --bundle="$AAB")"

echo "==> Checking the permissions against the allowed set..."
check_permissions <<<"$MANIFEST"

echo "==> Checking the manifest package..."
PKG="$(bundletool dump manifest --bundle="$AAB" --xpath /manifest/@package | tr -d '\r')"
if [ "$PKG" != "com.app.deadlyloudmouthdice" ]; then
  echo "FAIL (PLAT-02): package '$PKG' != com.app.deadlyloudmouthdice" >&2
  exit 1
fi
echo "PASS (PLAT-02): package $PKG"

echo "==> Checking versionCode against gradle.properties versionN..."
N="$(grep '^versionN=' gradle.properties | cut -d= -f2 | tr -d '\r')"
VC="$(bundletool dump manifest --bundle="$AAB" --xpath /manifest/@android:versionCode | tr -d '\r')"
if [ "$VC" != "$((VC_BASE + N))" ]; then
  echo "FAIL (PLAT-03): versionCode '$VC' != $VC_BASE + $N" >&2
  exit 1
fi
echo "PASS (PLAT-03): versionCode $VC = $VC_BASE + $N"

echo "==> Checking per-form-factor manifest elements ($MODULE)..."
if [ "$MODULE" = app ]; then
  if ! echo "$MANIFEST" | grep -q 'android.hardware.type.watch'; then
    echo "FAIL (PLAT-04): android.hardware.type.watch feature missing from the Wear manifest" >&2
    exit 1
  fi
  if ! echo "$MANIFEST" | grep -q '"com.google.android.wearable"'; then
    echo "FAIL (PLAT-04): com.google.android.wearable uses-library missing from the Wear manifest" >&2
    exit 1
  fi
  STANDALONE="$(bundletool dump manifest --bundle="$AAB" \
    --xpath "/manifest/application/meta-data[@android:name='com.google.android.wearable.standalone']/@android:value" | tr -d '\r')"
  if [ "$STANDALONE" != "true" ]; then
    echo "FAIL (REL-01): com.google.android.wearable.standalone = '$STANDALONE' (missing or not true)" >&2
    exit 1
  fi
  echo "PASS (REL-01): com.google.android.wearable.standalone = true survives shrink"
  echo "PASS (PLAT-04): Wear manifest has watch feature, wearable library and standalone=true"
else
  WEAR_TAGS="$(echo "$MANIFEST" | grep -E 'android\.hardware\.type\.watch|com\.google\.android\.wearable|wear-sdk' || true)"
  if [ -n "$WEAR_TAGS" ]; then
    echo "FAIL (PLAT-04): Wear-only manifest elements found in the phone artifact:" >&2
    echo "$WEAR_TAGS" >&2
    exit 1
  fi
  echo "PASS (PLAT-04): phone manifest has no watch feature, no com.google.android.wearable reference and no wear-sdk"
fi

echo "==> Checking the Wear capability survived resource shrinking (REL-07)..."
CAP="$(bundletool dump resources --bundle="$AAB" --resource=array/android_wear_capabilities --values 2>&1 || true)"
if ! echo "$CAP" | grep -q '"deadly_loudmouth_dice"'; then
  echo "FAIL (REL-07): android_wear_capabilities missing from the release bundle (see core/src/main/res/raw/dld_keep.xml)" >&2
  echo "$CAP" >&2
  exit 1
fi
echo "PASS (REL-07): android_wear_capabilities = [deadly_loudmouth_dice] survives R8 resource shrinking"

echo "==> Checking android:debuggable=\"true\" is ABSENT on the release build..."
if echo "$MANIFEST" | grep -qi 'android:debuggable="true"'; then
  echo "FAIL: android:debuggable=\"true\" present on the release build (Security Domain V14)" >&2
  exit 1
fi
echo "PASS: android:debuggable=\"true\" absent"

echo "==> Comparing signing certificates of app-release.aab and phone-release.aab..."
cert() { keytool -printcert -jarfile "$1" | grep -m1 'SHA256:' | tr -d '\r' || true; }
CERT_APP="$(cert app/build/outputs/bundle/release/app-release.aab)"
CERT_PHONE="$(cert phone/build/outputs/bundle/release/phone-release.aab)"
if [ -z "$CERT_APP" ] || [ -z "$CERT_PHONE" ]; then
  echo "FAIL (PLAT-02): could not read a SHA256 certificate fingerprint from both bundles" >&2
  echo "  app:   '$CERT_APP'" >&2
  echo "  phone: '$CERT_PHONE'" >&2
  exit 1
fi
if [ "$CERT_APP" != "$CERT_PHONE" ]; then
  echo "FAIL (PLAT-02): signing certificates differ" >&2
  echo "  app:   $CERT_APP" >&2
  echo "  phone: $CERT_PHONE" >&2
  exit 1
fi
echo "PASS (PLAT-02): same signing certificate on both artifacts: $(echo $CERT_APP)"

echo "==> Checking the R8 mapping for renamed classes (no obfuscation)..."
MAPPING="$MODULE/build/outputs/mapping/release/mapping.txt"
if [ ! -f "$MAPPING" ]; then
  echo "FAIL (REL-03): $MAPPING not found" >&2
  exit 1
fi
RENAMED="$(awk -F' -> ' '/^[^ #].* -> .*:$/ && !/R8\$\$REMOVED/ { t = $2; sub(/:$/, "", t); if ($1 != t) n++ } END { print n + 0 }' "$MAPPING")"
if [ "$RENAMED" -ne 0 ]; then
  echo "FAIL (REL-03): $RENAMED renamed classes in $MAPPING (build is obfuscated)" >&2
  exit 1
fi
echo "PASS (REL-03): 0 renamed classes in $MAPPING"

echo ""
STANDALONE_NOTE=""
[ "$MODULE" = app ] && STANDALONE_NOTE="REL-01 standalone + "
echo "ALL CHECKS PASSED ($MODULE): ${STANDALONE_NOTE}REL-06 permission set + REL-02 size + PLAT-02 package/certificate + PLAT-03 versionCode + PLAT-04 form factor + REL-03 no obfuscation + REL-07 capability, against the real signed bundle."
