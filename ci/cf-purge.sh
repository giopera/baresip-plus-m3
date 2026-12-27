#!/usr/bin/env bash
# Purge the F-Droid index files from Cloudflare's cache and verify that Cloudflare then
# serves exactly what was just deployed.
#
# Why: repo.giope.re is proxied by Cloudflare, which caches *.jar. A stale entry.jar (it
# pins the SHA-256 of index-v2.json) next to a fresh index-v2.json makes F-Droid clients
# fail with a signing exception. GitHub's own CDN can also serve the previous deploy for a
# short while, and Cloudflare could re-cache that, so this purges until the served files
# match the deployed ones.
#
# Usage: ci/cf-purge.sh <deployed-site-dir>    (e.g. site/, containing repo/entry.jar)
# Env:   CF_TOKEN (Zone > Cache Purge), CF_ZONE (zone ID); repo_url from fdroid/config.yml
set -euo pipefail
cd "$(dirname "$0")/.."

SITE_DIR="$(cd "${1:?usage: $0 <deployed-site-dir>}" && pwd)"
: "${CF_TOKEN:?CF_TOKEN (CLOUDFLARE_API_TOKEN secret) is not set}"
: "${CF_ZONE:?CF_ZONE (CLOUDFLARE_ZONE_ID variable) is not set}"
BASE="$(sed -n 's/^repo_url: *//p' fdroid/config.yml)"
SITE="${BASE%/repo}"

# Files with fixed names that change on every deploy (APKs and diffs have unique names).
CHECK=(repo/entry.jar repo/index-v2.json repo/index-v1.jar repo/index-v1.json repo/index.jar)
PURGE=("$SITE/" "$SITE/index.html" "$SITE/latest.txt" "$SITE/qr.png" "$SITE/icon.png" "$SITE/og.png" "$BASE/" "$BASE/index.html"
       "$BASE/entry.jar" "$BASE/entry.json" "$BASE/index-v2.json" "$BASE/index-v1.jar"
       "$BASE/index-v1.json" "$BASE/index.jar" "$BASE/index.xml")

purge() {
  local body
  body="$(printf '%s\n' "${PURGE[@]}" | jq -R . | jq -sc '{files: .}')"
  curl -fsS -X POST "https://api.cloudflare.com/client/v4/zones/$CF_ZONE/purge_cache" \
    -H "Authorization: Bearer $CF_TOKEN" -H "Content-Type: application/json" --data "$body" |
    jq -e '.success' >/dev/null || { echo "::error::Cloudflare purge request failed"; return 1; }
}

served_matches() {
  local f ok=0
  for f in "${CHECK[@]}"; do
    [[ -f "$SITE_DIR/$f" ]] || continue
    local want got
    want="$(sha256sum "$SITE_DIR/$f" | cut -d' ' -f1)"
    got="$(curl -fsS "$SITE/$f" | sha256sum | cut -d' ' -f1)" || got=""
    if [[ "$want" != "$got" ]]; then
      echo "  $f: served ${got:0:12}, deployed ${want:0:12}"; ok=1
    fi
  done
  return $ok
}

for attempt in $(seq 1 10); do
  purge
  sleep 15
  if served_matches; then
    echo "Cloudflare serves the deployed index files (attempt $attempt)."
    exit 0
  fi
  echo "Cloudflare still serves an older index (attempt $attempt); purging again in 30s."
  sleep 30
done
echo "::error::Cloudflare kept serving stale index files after 10 purges"
exit 1
