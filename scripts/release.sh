#!/usr/bin/env bash
# Publishes the pushed commit (docs/design.md §11): the package and latest.json to AtomGit, then to GitHub, where they are a
# draft until both have them; GitHub also gets what scripts/retrace.sh reads a crash with. Needs `gh` signed in and AtomGit's
# token in the keychain as `mousebaoyan-atomgit`, which git pushes to AtomGit with too, besides what check.sh and
# scripts/package.sh need.
set -euo pipefail
cd "$(dirname "$0")/.."

REPO=mousebaoyan/mousepocket
ATOMGIT=https://atomgit.com/$REPO
ATOMGIT_API=https://api.atomgit.com/api/v5/repos/$REPO

# Tries again where the connection broke off, as those to GitHub do now and then. What it refuses isn't asked twice.
errors=$(mktemp)
trap '/bin/rm -f "$errors"' EXIT
steady() {
  local status wait
  for wait in 10 20 30 60 60 0; do
    status=0
    "$@" 2> "$errors" || status=$?
    if ((status == 0 || wait == 0)) || ! grep -qiE 'TLS|time.?out|timed out|deadline|reset|EOF|connect' "$errors"; then
      cat "$errors" >&2
      return "$status"
    fi
    echo "和 GitHub 的连接断了，$wait 秒后重试" >&2
    sleep "$wait"
  done
}

steady git fetch --quiet origin
commit=$(git rev-parse HEAD)
if [[ $commit != $(git rev-parse origin/main) || -n $(git status --porcelain) ]]; then
  echo "先把改动提交并推送到 main，再发布" >&2
  exit 1
fi
version=$(sed -n '/^## /{s/^## \([0-9.]*\) .*/\1/p;q;}' CHANGELOG.md)
[[ -n $version ]] || { echo "CHANGELOG.md 最上面一节还没有版本号" >&2; exit 1; }
# Built again, it would differ from what is out. 2: no such tag.
if steady git ls-remote --exit-code --quiet origin "refs/tags/v$version" >/dev/null; then
  echo "v$version 发布过了" >&2
  exit 1
elif [[ $? != 2 ]]; then
  echo "查不到 GitHub 上有没有 v${version}，没有发布" >&2
  exit 1
fi
if ! token=$(security find-generic-password -s mousebaoyan-atomgit -w); then
  echo "钥匙串里没有 AtomGit 的令牌 mousebaoyan-atomgit" >&2
  exit 1
fi
./check.sh
scripts/package.sh
body=$(awk '/^## / && ++n > 1 {exit} n && !/^## /' CHANGELOG.md)
files=(build/release/*)

echo "传到 GitHub 的草稿"
# One that broke off is there without all its files.
draft() {
  local drafts
  drafts=$(gh release list --repo "$REPO" --json tagName,isDraft --jq '.[] | select(.isDraft) | .tagName') || return
  if grep -qx "v$version" <<<"$drafts"; then gh release delete "v$version" --repo "$REPO" --yes || return; fi
  gh release create "v$version" "${files[@]}" build/mapping.txt.gz --repo "$REPO" --target "$commit" --title "鼠兜 $version" --draft --notes "$body" >/dev/null
}
steady draft

echo "传到 AtomGit"
# The token by a file descriptor, not in the arguments others see.
atomgit() { curl -fsS --retry 3 -H @<(printf 'Authorization: Bearer %s\n' "$token") "$@"; }
# git asks for the same token: this Mac's own helper may hold another repository's.
login='!f() { printf "username=JunieXD\npassword=%s\n" "$(security find-generic-password -s mousebaoyan-atomgit -w)"; }; f'
git -c credential.https://atomgit.com.helper= -c credential.https://atomgit.com.helper="$login" \
  push --quiet "$ATOMGIT.git" "$commit:refs/heads/main" "$commit:refs/tags/v$version"
if ! curl -fs -o /dev/null "$ATOMGIT_API/releases/v$version"; then
  atomgit -X POST -H 'Content-Type: application/json' "$ATOMGIT_API/releases" \
    -d "$(jq -n --arg tag "v$version" --arg name "鼠兜 $version" --arg body "$body" '{tag_name: $tag, name: $name, body: $body}')" >/dev/null
fi
# Each to the address AtomGit gives for it, with the headers it gives. One of the same name from an earlier run has to go first:
# it would stay the one that is downloaded.
for file in "${files[@]}"; do
  for id in $(atomgit "$ATOMGIT_API/releases/v$version" | jq -r --arg name "${file##*/}" '.assets[] | select(.type != "source" and .name == $name) | .id'); do
    atomgit -X DELETE -o /dev/null "$ATOMGIT_API/releases/v$version/attach_files/$id"
  done
  upload=$(atomgit "$ATOMGIT_API/releases/v$version/upload_url?file_name=${file##*/}")
  curl -fsS --retry 3 -X PUT -H @<(jq -r '.headers | to_entries[] | "\(.key): \(.value)"' <<<"$upload") --upload-file "$file" "$(jq -r .url <<<"$upload")" >/dev/null
done
for file in "${files[@]}"; do
  if ! curl -fsSL "$ATOMGIT/releases/download/v$version/${file##*/}" | cmp -s - "$file"; then
    echo "AtomGit 上的 ${file##*/} 和本地的不一样，没有公开 GitHub 的草稿；重跑一次" >&2
    exit 1
  fi
done

steady gh release edit "v$version" --repo "$REPO" --draft=false --latest >/dev/null
echo "已发布鼠兜 $version"
