#!/usr/bin/env bash
# Brings up to date what the package carries of the sites, so that it shows at once and without a network
# (docs/design.md §11): the schools' emblems from 鼠钟, and what there is to read on the main site. All of it or nothing.
# Needs a checkout of 鼠洞 beside this one, for scripts/logos.mjs.
set -euo pipefail
cd "$(dirname "$0")/../app/src/main/assets"
root=../../../..
CLOCK=https://ddl.mousebaoyan.cn
HOME_SITE=https://mousebaoyan.cn

# Into a file, which a second try starts over.
get() { curl --fail --silent --show-error --retry 5 --retry-all-errors --max-time 60 --output "$2" "$1"; }
new=$(mktemp -d)
trap '/bin/rm -rf "$new"' EXIT

# The list, and beside it each of what it lists: /experiences/submission-1/ is in home/experiences/submission-1.json.
mkdir -p "$new"/home/{experiences,resources,talks}
get "$HOME_SITE/app.json" "$new/home/app.json"
jq -e '[.phases, .experiences, .resources, .talks, .faq, .groups] | all(type == "array" and length > 0)' "$new/home/app.json" > /dev/null ||
  { echo "官网的列表不完整" >&2; exit 1; }
for page in $(jq -r '(.experiences + .resources + .talks)[].url | rtrimstr("/")' "$new/home/app.json"); do
  get "$HOME_SITE$page.json" "$new/home$page.json"
  jq -e '.title and (.html or .video)' "$new/home$page.json" > /dev/null || { echo "$page 没有正文" >&2; exit 1; }
done

# By the school's ID and the emblem's version, as their addresses have them: /api/v1/schools/22/logo?v=1795630733184
mkdir "$new/logos"
get "$CLOCK/api/v1/colleges" "$new/colleges.json"
names=$(jq -r '.schools[].logo | select(.) | capture("schools/(?<id>[0-9]+)/logo\\?v=(?<v>[0-9]+)") | "\(.id)-\(.v)"' "$new/colleges.json")
[[ -n $names ]] || { echo "鼠钟没有返回校徽" >&2; exit 1; }
for name in $names; do
  if [[ -f logos/$name.webp ]]; then
    cp "logos/$name.webp" "$new/logos/"
    continue
  fi
  get "$CLOCK/api/v1/schools/${name%-*}/logo?v=${name#*-}" "$new/logos/$name.webp"
  # One that is no picture stops it here.
  node "$root/scripts/logos.mjs" "$root/../mousehole" "$new/logos/$name.webp"
  sleep 0.3
done

/bin/rm -rf home logos
mv "$new/home" "$new/logos" .
echo "官网 $(find home -name '*.json' | wc -l | tr -d ' ') 个文件，校徽 $(find logos -name '*.webp' | wc -l | tr -d ' ') 个，共 $(du -sk home logos | awk '{all += $1} END {print all}') KB"
