#!/usr/bin/env bash
# Download the upstream baresip+ release APK of <upstream-version> and extract
# its native libraries into prebuilt-jni/<abi>/ for -PprebuiltNative=true builds.
#
# Usage: ci/fetch-prebuilt-jni.sh 85.0.0
#
# Fails if the upstream GitHub Release or its app-release.apk is missing, if the
# APK is not signed by the known upstream certificate (ci/upstream-cert.sha256),
# or if any ABI listed in ABIS is absent from the APK.
set -euo pipefail

VERSION="${1:?usage: $0 <upstream-version, e.g. 85.0.0>}"
UPSTREAM_REPO="${UPSTREAM_REPO:-juha-h/baresip-studio}"
ABIS="${ABIS:-armeabi-v7a arm64-v8a}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/prebuilt-jni"
APK_DIR="$ROOT/build/upstream-apk"
APK="$APK_DIR/app-release-$VERSION.apk"

# Find the release named "baresip+ <version>". Tags can contain typos such as
# "v85,0.0", so match on the release name rather than guessing the tag.
TAG="$(gh api --paginate "repos/$UPSTREAM_REPO/releases?per_page=100" \
        --jq ".[] | select(.draft == false and .name == \"baresip+ $VERSION\") | .tag_name" | head -n1)"
if [[ -z "$TAG" ]]; then
  echo "::error::No upstream GitHub Release named 'baresip+ $VERSION' in $UPSTREAM_REPO" >&2
  exit 1
fi
echo "Upstream release 'baresip+ $VERSION' has tag '$TAG'"

mkdir -p "$APK_DIR"
if [[ ! -s "$APK" ]]; then
  rm -f "$APK_DIR"/app-release.apk
  gh release download "$TAG" --repo "$UPSTREAM_REPO" --pattern app-release.apk --dir "$APK_DIR" \
    || { echo "::error::Release $TAG has no app-release.apk" >&2; exit 1; }
  mv "$APK_DIR/app-release.apk" "$APK"
fi

# Verify the upstream signer so we never package native code from a tampered APK.
APKSIGNER="${APKSIGNER:-$(ls -d "${ANDROID_HOME:-$HOME/Android/Sdk}"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -n1)}"
EXPECTED_CERT="$(tr -d '[:space:]' < "$ROOT/ci/upstream-cert.sha256")"
ACTUAL_CERT="$("$APKSIGNER" verify --print-certs "$APK" | grep -oE 'certificate SHA-256 digest: [0-9a-f]{64}' | head -n1 | awk '{print $NF}')"
if [[ "$ACTUAL_CERT" != "$EXPECTED_CERT" ]]; then
  echo "::error::Upstream APK signer $ACTUAL_CERT does not match ci/upstream-cert.sha256 ($EXPECTED_CERT)" >&2
  exit 1
fi
echo "Upstream signer certificate OK ($ACTUAL_CERT)"

rm -rf "$OUT"
for abi in $ABIS; do
  mkdir -p "$OUT/$abi"
  unzip -q -j -o "$APK" "lib/$abi/*.so" -d "$OUT/$abi" \
    || { echo "::error::APK has no lib/$abi/*.so" >&2; exit 1; }
  # Libraries shipped inside AndroidX AARs are packaged by Gradle from the
  # dependency itself; keeping them here would create duplicate APK entries.
  rm -f "$OUT/$abi"/libandroidx.*.so
  [[ -f "$OUT/$abi/libbaresip.so" ]] || { echo "::error::APK has no lib/$abi/libbaresip.so" >&2; exit 1; }
done
echo "$VERSION" > "$OUT/VERSION"
find "$OUT" -name '*.so' -printf '%P %s\n' | sort
