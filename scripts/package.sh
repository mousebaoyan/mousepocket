#!/usr/bin/env bash
# Builds the package as it is released, into build/release/ with the latest.json that goes beside it (docs/design.md §11).
# Needs the signing key at ~/.config/mousepocket/release.jks and its password in the keychain as `mousepocket-keystore`.
set -euo pipefail
cd "$(dirname "$0")/.."

# Of the certificate every release has: a phone takes no update signed with another.
SIGNER=$(<scripts/signer.sha256)
# Versions before this one no longer work with the sites, and have to be updated before they go on.
OLDEST=2

value() { sed -n "s/^ *$1 = \"\{0,1\}\([^\"]*\)\"\{0,1\}$/\1/p" app/build.gradle.kts; }
code=$(value versionCode)
version=$(value versionName)
if [[ $(sed -n '/^## /{p;q;}' CHANGELOG.md) != "## $version · "* ]]; then
  echo "CHANGELOG.md 最上面一节不是 ${version}，先把「未发布」换成版本号和日期" >&2
  exit 1
fi
if ! MOUSEPOCKET_KEYSTORE_PASSWORD=$(security find-generic-password -s mousepocket-keystore -w); then
  echo "钥匙串里没有签名密钥的密码 mousepocket-keystore，见 docs/design.md §11" >&2
  exit 1
fi
export MOUSEPOCKET_KEYSTORE_PASSWORD MOUSEPOCKET_KEYSTORE=$HOME/.config/mousepocket/release.jks

./gradlew --console=plain --quiet :app:assembleRelease

file=mousepocket-$version.apk
rm -rf build/release
mkdir -p build/release
tools=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
# Gradle packs it quickly; packed again with more care it is a thirtieth smaller, and has to be signed anew.
"$tools/zipalign" -f -z 4 app/build/outputs/apk/release/app-release.apk build/packed.apk
"$tools/apksigner" -J-enable-native-access=ALL-UNNAMED sign --ks "$MOUSEPOCKET_KEYSTORE" --ks-key-alias mousepocket \
  --ks-pass env:MOUSEPOCKET_KEYSTORE_PASSWORD --key-pass env:MOUSEPOCKET_KEYSTORE_PASSWORD \
  --v2-signing-enabled true --v3-signing-enabled false --v4-signing-enabled false --out "build/release/$file" build/packed.apk
# What scripts/retrace.sh reads a crash of this version with.
gzip -9c app/build/outputs/mapping/release/mapping.txt > build/mapping.txt.gz
signer=$("$tools/apksigner" -J-enable-native-access=ALL-UNNAMED verify --print-certs "build/release/$file" | sed -n 's/.*certificate SHA-256 digest: //p' | sort -u)
if [[ $signer != "$SIGNER" ]]; then
  echo "签名不对：安装包是 ${signer}，应当是 $SIGNER" >&2
  exit 1
fi
# The changelog of the last ten versions, and for those up to 0.1.4, which read `notes`, a few lines on what leaving them
# changes: the sheet they show it on doesn't scroll, and more would push its button off the screen.
log=$(awk '/^## / && ++n > 10 {exit} n' CHANGELOG.md)
jq -n --argjson code "$code" --arg version "$version" --arg file "$file" --argjson size "$(wc -c < "build/release/$file")" --argjson oldest "$OLDEST" --arg log "$log" '
  {code: $code, version: $version, file: $file, size: $size, oldest: $oldest, log: $log, notes: [{code: $code, version: $version, changes: [
    "修复安卓 16 上，通知栏中留有提醒时，新提醒静音的问题",
    "截止提醒未处理时，可以每 30 分钟再次提醒，或持续响铃",
    "回复的时间显示在楼层号旁，点击回复查看具体时间",
    "移除桌面小组件、每日话题提醒、定时检查消息和跟随壁纸配色",
    "发送使用情况，用于改进鼠兜，不含个人内容",
    "安装包减小一半"
  ]}]}' > build/release/latest.json
echo "打好了：build/release/$file，$(jq .size build/release/latest.json) 字节"
