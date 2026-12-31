#!/usr/bin/env bash
# scripts/verify-reproducible.sh
#
# Empirically verifies REL-03: two independent, back-to-back `./gradlew clean bundleRelease`
# runs produce byte-identical `classes.dex` payloads inside the resulting `.aab`.
#
# Rationale (see docs/REPRODUCIBLE-BUILD.md "Verification"): a raw `diff` of two
# independently-signed `.aab`/APK files gives false negatives, because each signing pass embeds
# a fresh signature block even when the underlying code is identical. Comparing the unsigned
# dex content's sha256 instead isolates "did the same source produce the same bytecode" from
# "did the signing step run twice" (which it always will, trivially).
#
# Also verifies PLAT-03: both builds carry versionCode == base + versionN from gradle.properties
# (2000000 app / 1000000 phone).
#
# Usage: bash scripts/verify-reproducible.sh [app|phone]   (default: app, the Wear artifact)
set -euo pipefail

cd "$(dirname "$0")/.."  # repo root

MODULE="${1:-app}"
case "$MODULE" in
  app) VC_BASE=2000000 ;;
  phone) VC_BASE=1000000 ;;
  *) echo "usage: $0 [app|phone]" >&2; exit 2 ;;
esac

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
WORKDIR=""
cleanup() {
  [ -n "$WORKDIR" ] && rm -rf "$WORKDIR"
}
trap cleanup EXIT


AAB="$MODULE/build/outputs/bundle/release/$MODULE-release.aab"
WORKDIR="$(mktemp -d)"

echo "==> Build 1/2: ./gradlew clean :$MODULE:bundleRelease..."
./gradlew clean ":$MODULE:bundleRelease"
cp "$AAB" "$WORKDIR/build1.aab"

echo "==> Build 2/2: ./gradlew clean :$MODULE:bundleRelease..."
./gradlew clean ":$MODULE:bundleRelease"
cp "$AAB" "$WORKDIR/build2.aab"

echo "==> Checking versionCode of both builds against gradle.properties versionN..."
N="$(grep '^versionN=' gradle.properties | cut -d= -f2 | tr -d '\r')"
VC1="$(bundletool dump manifest --bundle="$WORKDIR/build1.aab" --xpath /manifest/@android:versionCode | tr -d '\r')"
VC2="$(bundletool dump manifest --bundle="$WORKDIR/build2.aab" --xpath /manifest/@android:versionCode | tr -d '\r')"
if [ "$VC1" != "$((VC_BASE + N))" ] || [ "$VC2" != "$((VC_BASE + N))" ]; then
  echo "FAIL (PLAT-03): versionCodes '$VC1' / '$VC2' != $VC_BASE + $N" >&2
  exit 1
fi
echo "PASS (PLAT-03): versionCode $VC1 identical across both builds"

echo "==> Enumerating dex files inside each build (base/dex/classes*.dex) -- not just classes.dex,"
echo "    since a future multidex build would also emit classes2.dex, classes3.dex, etc..."
DEX_LIST_1="$(unzip -Z1 "$WORKDIR/build1.aab" 'base/dex/classes*.dex' | sort)"
DEX_LIST_2="$(unzip -Z1 "$WORKDIR/build2.aab" 'base/dex/classes*.dex' | sort)"

if [ -z "$DEX_LIST_1" ]; then
  echo "ERROR: no base/dex/classes*.dex files found in build 1 ($WORKDIR/build1.aab)" >&2
  exit 1
fi

if [ "$DEX_LIST_1" != "$DEX_LIST_2" ]; then
  echo "" >&2
  echo "FAIL (REL-03): the set of dex files differs between the two builds -- this alone is a" >&2
  echo "reproducibility failure (e.g. one build went multidex and the other didn't)." >&2
  echo "Build 1 dex files:" >&2
  echo "$DEX_LIST_1" >&2
  echo "Build 2 dex files:" >&2
  echo "$DEX_LIST_2" >&2
  exit 1
fi

echo "==> Extracting all dex files ($(echo "$DEX_LIST_1" | tr '\n' ' ')) from each build and hashing (sha256)..."
HASH1="$(for f in $DEX_LIST_1; do unzip -p "$WORKDIR/build1.aab" "$f"; done | sha256sum | awk '{print $1}')"
HASH2="$(for f in $DEX_LIST_2; do unzip -p "$WORKDIR/build2.aab" "$f"; done | sha256sum | awk '{print $1}')"

echo "Build 1 dex payload sha256 (combined): $HASH1"
echo "Build 2 dex payload sha256 (combined): $HASH2"

if [ "$HASH1" != "$HASH2" ]; then
  echo "" >&2
  echo "FAIL (REL-03): combined dex payload hashes differ between two independent builds." >&2
  echo "  Build 1: $HASH1" >&2
  echo "  Build 2: $HASH2" >&2
  echo "This is NOT silently fixed inline -- naive back-to-back clean builds are not always" >&2
  echo "bit-identical without extra determinism measures (embedded build timestamps, or" >&2
  echo "incremental/build-cache state bleeding between runs). Record this mismatch in the" >&2
  echo "plan SUMMARY as a gap and route to gap-closure (/gsd-plan-phase 5 --gaps) --" >&2
  echo "candidate remediation: --no-build-cache, a fully clean checkout for the second build," >&2
  echo "or investigating timestamp-embedding R8/AGP options." >&2
  exit 1
fi

echo ""
echo "PASS (REL-03) ($MODULE): dex payload is byte-identical (sha256 ${HASH1}) across two independent builds"
echo "               ($(echo "$DEX_LIST_1" | wc -l) dex file(s): $(echo "$DEX_LIST_1" | tr '\n' ' '))."
