#!/usr/bin/env bash
# Derive customRevision and the release tag for HEAD from existing tags.
#   custom-v<upstream>-m3.N  ->  next N for the current upstream version (0 if none).
# If HEAD already carries such a tag (a re-run), that tag is reused, so the
# result is idempotent. Prints key=value lines (append to $GITHUB_OUTPUT in CI).
set -euo pipefail
cd "$(dirname "$0")/.."

UPSTREAM="$(sed -n 's/^version=//p' upstream.version)"
[[ "$UPSTREAM" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "bad upstream.version: '$UPSTREAM'" >&2; exit 1; }

# Make sure we see every release tag (shallow CI checkouts may lack them).
git fetch --quiet --force origin "refs/tags/custom-v${UPSTREAM}-m3.*:refs/tags/custom-v${UPSTREAM}-m3.*" 2>/dev/null || true

revs() { sed -n "s/^custom-v${UPSTREAM//./\\.}-m3\.\([0-9][0-9]*\)$/\1/p" | sort -n; }

EXISTING="$(git tag --points-at HEAD --list "custom-v${UPSTREAM}-m3.*" | revs | tail -n1)"
if [[ -n "$EXISTING" ]]; then
  REV="$EXISTING"; NEW=false
else
  LAST="$(git tag --list "custom-v${UPSTREAM}-m3.*" | revs | tail -n1)"
  REV=$(( ${LAST:--1} + 1 )); NEW=true
fi
(( REV <= 99 )) || { echo "customRevision $REV > 99 for upstream $UPSTREAM" >&2; exit 1; }

echo "upstream=$UPSTREAM"
echo "revision=$REV"
echo "version_name=${UPSTREAM}-m3.${REV}"
echo "tag=custom-v${UPSTREAM}-m3.${REV}"
echo "new_tag=$NEW"
