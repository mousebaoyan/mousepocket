#!/usr/bin/env bash
# Puts back the names R8 took out of where the app crashed, as 鼠洞's admins see it or a shared journal has it (docs/design.md §11):
#   scripts/retrace.sh 0.2.0 < trace.txt
set -euo pipefail
version=${1:?"scripts/retrace.sh <版本> < 位置.txt"}
names=$(mktemp)
trap 'rm -f "$names"' EXIT
curl -fsSL "https://github.com/mousebaoyan/mousepocket/releases/download/v$version/mapping.txt.gz" | gunzip > "$names"
"$ANDROID_HOME/cmdline-tools/latest/bin/retrace" "$names"
