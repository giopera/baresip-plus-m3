#!/usr/bin/env bash
# Decide what the pipeline has to do for the current HEAD of custom.
# Prints build=, fdroid=, reason= (append to $GITHUB_OUTPUT).
#
#   build=true  when HEAD carries no release yet and app code changed since the last
#               release tag, when HEAD's tag has no GitHub Release (failed earlier run),
#               when there is no release tag at all, or when FORCE_RELEASE=true.
#   fdroid=true when a build happens, when fdroid/ metadata or the repo tooling changed,
#               or when the deployed repo does not serve the newest release (self-healing).
#
# Env: FORCE_RELEASE, EVENT_NAME, BEFORE (push only), GH_TOKEN
set -euo pipefail
cd "$(dirname "$0")/.."

# The site root is repo_url without its trailing /repo (fdroid/config.yml is the single source).
SITE_URL="$(sed -n 's|^repo_url: *\(.*\)/repo/*$|\1|p' fdroid/config.yml)"
APP_PATHS=(app gradle settings.gradle.kts build.gradle.kts gradle.properties upstream.version)
build=false; fdroid=false; reason=""

head_tag="$(git tag --points-at HEAD --list 'custom-v*' | sort -V | tail -n1)"
last_tag="$(git describe --tags --abbrev=0 --match 'custom-v*' HEAD 2>/dev/null || true)"

if [[ "${FORCE_RELEASE:-false}" == "true" ]]; then
  build=true; reason="forced by workflow_dispatch"
elif [[ -n "$head_tag" ]]; then
  if gh release view "$head_tag" >/dev/null 2>&1; then
    reason="HEAD is already released as $head_tag"
  else
    build=true; reason="HEAD is tagged $head_tag but has no GitHub Release yet"
  fi
elif [[ -z "$last_tag" ]]; then
  build=true; reason="no release tag reachable from HEAD"
elif ! git diff --quiet "$last_tag" HEAD -- "${APP_PATHS[@]}"; then
  build=true; reason="app code changed since $last_tag"
else
  reason="no app code changes since $last_tag"
fi

if [[ "$build" == "true" ]]; then
  fdroid=true
elif [[ "${EVENT_NAME:-}" == "push" && -n "${BEFORE:-}" && ! "$BEFORE" =~ ^0+$ ]] &&
     git cat-file -e "$BEFORE^{commit}" 2>/dev/null &&
     grep -qE '^(fdroid/|ci/make-icons\.py|ci/fdroid-prepare\.py|ci/cf-purge\.sh|\.github/workflows/fdroid-repo\.yml)' < <(git diff --name-only "$BEFORE" HEAD); then
  fdroid=true; reason="$reason; F-Droid metadata changed"
else
  latest_release="$(gh release list --limit 1 --exclude-drafts --json tagName --jq '.[0].tagName // ""')"
  deployed="$(curl -fsSL "$SITE_URL/latest.txt" 2>/dev/null | head -n1 || true)"
  if [[ -n "$latest_release" && "$deployed" != "$latest_release" ]]; then
    fdroid=true; reason="$reason; F-Droid repo serves '${deployed:-nothing}', newest release is $latest_release"
  fi
fi

echo "build=$build"
echo "fdroid=$fdroid"
echo "reason=$reason"
