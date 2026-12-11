#!/usr/bin/env bash
# Upstream sync helpers for the custom branch. Used by .github/workflows/sync-upstream.yml.
#
#   ci/sync-upstream.sh latest
#       Print version=/tag= of the newest upstream GitHub Release named "baresip+ X.Y.Z"
#       that already has app-release.apk (tags such as "v85,0.0" are normalised).
#   ci/sync-upstream.sh current
#       Print version=/tag= from upstream.version.
#   ci/sync-upstream.sh rerere-restore | rerere-save
#       Load/store .git/rr-cache from/to the rerere-cache branch on origin.
#   ci/sync-upstream.sh rebase <new-tag> [--keep-conflict]
#       Rebase the current branch (custom) from its current upstream tag onto <new-tag>,
#       letting rerere replay known resolutions. Prints result=ok|conflict and, on
#       conflict, writes the files to $CONFLICT_FILE. Without --keep-conflict the
#       rebase is aborted on conflict.
#   ci/sync-upstream.sh finalize <new-version> <new-tag>
#       Record the new upstream in upstream.version, folded into the commit that
#       already owns that file (no extra commit per upstream release).
#   ci/sync-upstream.sh learn <old-stack> <resolved-stack>
#       Replay old-stack onto resolved-stack's upstream tag and, at each conflict,
#       take the files from the matching commit (same subject) of resolved-stack, so
#       that rerere records how a conflict was resolved (e.g. in a merged fix PR).
set -euo pipefail
cd "$(dirname "$0")/.."

UPSTREAM_REPO="${UPSTREAM_REPO:-juha-h/baresip-studio}"
UPSTREAM_URL="https://github.com/$UPSTREAM_REPO.git"
CONFLICT_FILE="${CONFLICT_FILE:-${RUNNER_TEMP:-/tmp}/conflict.txt}"

log() { echo "$*" >&2; }
die() { echo "::error::$*" >&2; exit 1; }

ensure_upstream_remote() {
  git remote get-url upstream >/dev/null 2>&1 || git remote add upstream "$UPSTREAM_URL"
}

fetch_upstream_tag() {   # <tag> -> prints commit sha
  local tag="$1"
  if [[ "${SYNC_NO_FETCH:-}" != "1" ]]; then   # SYNC_NO_FETCH=1: tests with local tags
    ensure_upstream_remote
    git fetch --quiet --no-tags upstream "+refs/tags/$tag:refs/tags/$tag"
  fi
  git rev-parse "refs/tags/$tag^{commit}"
}

current() {
  local v t
  v="$(sed -n 's/^version=//p' upstream.version)"
  t="$(sed -n 's/^tag=//p' upstream.version)"
  [[ -n "$v" && -n "$t" ]] || die "upstream.version is missing version= or tag="
  echo "version=$v"
  echo "tag=$t"
}

latest() {
  # name<TAB>tag<TAB>has_apk for every published baresip+ release
  gh api --paginate "repos/$UPSTREAM_REPO/releases?per_page=100" --jq '.[]
      | select(.draft == false and .prerelease == false)
      | select(.name | startswith("baresip+ "))
      | [.name, .tag_name, ([.assets[].name] | index("app-release.apk") != null)] | @tsv' |
  while IFS=$'\t' read -r name tag has_apk; do
    local v="${name#baresip+ }"
    v="${v//,/.}"
    [[ "$v" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || { log "skipping release '$name' ($tag): unparsable version"; continue; }
    [[ "$(tr ',' '.' <<<"$tag")" == "v$v" ]] || log "note: release '$name' has tag '$tag'"
    if [[ "$has_apk" != "true" ]]; then log "skipping $name: no app-release.apk yet"; continue; fi
    printf '%s\t%s\n' "$v" "$tag"
  done | sort -t$'\t' -k1,1V | tail -n1 | {
    IFS=$'\t' read -r v t || die "no usable upstream baresip+ release found"
    echo "version=$v"
    echo "tag=$t"
  }
}

rerere_restore() {
  git config rerere.enabled true
  git config rerere.autoUpdate true
  local dir; dir="$(git rev-parse --git-path rr-cache)"
  mkdir -p "$dir"
  if git fetch --quiet origin "+refs/heads/rerere-cache:refs/remotes/origin/rerere-cache" 2>/dev/null; then
    git archive refs/remotes/origin/rerere-cache | tar -x -C "$dir"
    log "restored $(find "$dir" -mindepth 1 -maxdepth 1 -type d | wc -l) rerere entries"
  else
    log "no rerere-cache branch yet"
  fi
}

rerere_save() {
  local dir tree parent commit idx
  dir="$(git rev-parse --git-path rr-cache)"
  [[ -d "$dir" ]] && [[ -n "$(ls -A "$dir")" ]] || { log "rerere cache empty, nothing to save"; return 0; }
  idx="$(mktemp)"; rm -f "$idx"
  GIT_INDEX_FILE="$idx" git --work-tree="$dir" add -A .
  tree="$(GIT_INDEX_FILE="$idx" git write-tree)"; rm -f "$idx"
  parent="$(git rev-parse -q --verify refs/remotes/origin/rerere-cache || true)"
  if [[ -n "$parent" && "$(git rev-parse "$parent^{tree}")" == "$tree" ]]; then
    log "rerere cache unchanged"; return 0
  fi
  commit="$(git commit-tree "$tree" ${parent:+-p "$parent"} -m "rerere cache update")"
  git push --quiet origin "$commit:refs/heads/rerere-cache"
  log "saved rerere cache ($commit)"
}

rebase_in_progress() {
  [[ -d "$(git rev-parse --git-path rebase-merge)" || -d "$(git rev-parse --git-path rebase-apply)" ]]
}

# Continue a stopped rebase for as long as rerere has resolved everything.
# Returns 0 when the rebase finished, 1 when a conflict needs a human/AI.
drive_rebase() {
  while rebase_in_progress; do
    local unresolved
    unresolved="$(git diff --name-only --diff-filter=U)"
    if [[ -n "$unresolved" ]]; then
      printf '%s\n' "$unresolved" > "$CONFLICT_FILE"
      log "unresolved conflict while applying: $(git log -1 --format='%h %s' REBASE_HEAD 2>/dev/null || echo '?')"
      return 1
    fi
    log "rerere resolved all conflicts in $(git log -1 --format='%h %s' REBASE_HEAD 2>/dev/null || echo '?'), continuing"
    git -c core.editor=true rebase --continue >&2 || true
  done
  return 0
}

do_rebase() {
  local new_tag="$1" keep="${2:-}"
  local old_tag old_sha new_sha
  old_tag="$(sed -n 's/^tag=//p' upstream.version)"
  old_sha="$(fetch_upstream_tag "$old_tag")"
  new_sha="$(fetch_upstream_tag "$new_tag")"
  git merge-base --is-ancestor "$old_sha" HEAD || die "HEAD is not based on upstream $old_tag"
  log "rebasing $(git rev-list --count "$old_sha..HEAD") commit(s) from $old_tag onto $new_tag"
  rm -f "$CONFLICT_FILE"
  if git -c core.editor=true rebase --empty=drop --onto "$new_sha" "$old_sha" >&2 || drive_rebase; then
    echo "result=ok"
    return 0
  fi
  echo "result=conflict"
  echo "stopped_at=$(git log -1 --format='%s' REBASE_HEAD 2>/dev/null || true)"
  if [[ "$keep" != "--keep-conflict" ]]; then
    git rebase --abort
  fi
}

finalize() {
  local version="$1" tag="$2" owner new_sha
  new_sha="$(fetch_upstream_tag "$tag")"
  owner="$(git log -1 --format=%H -- upstream.version)"
  [[ -n "$owner" ]] || die "no commit owns upstream.version"
  git merge-base --is-ancestor "$new_sha" "$owner" || die "upstream.version owner $owner is not on top of $tag"
  sed -i -e "s/^version=.*/version=$version/" -e "s/^tag=.*/tag=$tag/" upstream.version
  git diff --quiet -- upstream.version && { log "upstream.version already at $version"; return 0; }
  git add upstream.version
  git commit --quiet --fixup="$owner"
  GIT_SEQUENCE_EDITOR=true git -c core.editor=true rebase --quiet -i --autosquash "$new_sha" >&2
  log "upstream.version -> $version ($tag)"
}

learn() {
  local old_stack="$1" resolved="$2" old_tag new_tag old_sha new_sha learned=0
  old_tag="$(git show "$old_stack:upstream.version" | sed -n 's/^tag=//p')"
  new_tag="$(git show "$resolved:upstream.version" | sed -n 's/^tag=//p')"
  old_sha="$(fetch_upstream_tag "$old_tag")"
  new_sha="$(fetch_upstream_tag "$new_tag")"
  git checkout --quiet --detach "$old_stack"
  if ! git -c core.editor=true rebase --empty=drop --onto "$new_sha" "$old_sha" >&2; then
    while rebase_in_progress; do
      local files subject match
      files="$(git diff --name-only --diff-filter=U)"
      if [[ -n "$files" ]]; then
        subject="$(git log -1 --format=%s REBASE_HEAD)"
        match="$(git log --format='%H%x09%s' "$new_sha..$resolved" | awk -F'\t' -v s="$subject" '$2 == s {print $1; exit}')"
        if [[ -z "$match" ]]; then
          log "cannot learn: no commit '$subject' in the resolved stack"; git rebase --abort; return 0
        fi
        while IFS= read -r f; do
          if git cat-file -e "$match:$f" 2>/dev/null; then git checkout "$match" -- "$f"; else git rm --quiet -- "$f"; fi
        done <<<"$files"
        git add -A -- $files
        learned=$((learned + 1))
      fi
      git -c core.editor=true rebase --continue >&2 || true
    done
  fi
  git rerere >&2 || true
  log "learned resolutions for $learned conflicting step(s)"
}

cmd="${1:-}"; shift || true
case "$cmd" in
  latest) latest ;;
  current) current ;;
  rerere-restore) rerere_restore ;;
  rerere-save) rerere_save ;;
  rebase) do_rebase "$@" ;;
  finalize) finalize "$@" ;;
  learn) learn "$@" ;;
  *) sed -n '2,25p' "$0" >&2; exit 2 ;;
esac
