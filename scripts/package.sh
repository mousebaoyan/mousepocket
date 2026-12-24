#!/usr/bin/env bash
# Builds the package as it is released, into build/release/ with the latest.json that goes beside it (docs/design.md §11).
# Needs the signing key at ~/.config/mousepocket/release.jks and its password in the keychain as `mousepocket-keystore`.
set -euo pipefail
cd "$(dirname "$0")/.."

# Of the certificate every release has: a phone takes no update signed with another.
SIGNER=$(<scripts/signer.sha256)

value() { sed -n "s/^ *$1 = \"\{0,1\}\([^\"]*\)\"\{0,1\}$/\1/p" app/build.gradle.kts; }
code=$(value versionCode)
version=$(value versionName)
if [[ $(jq -r '.notes[0] | "\(.code) \(.version)"' releases.json) != "$code $version" ]]; then
  echo "releases.json 最上面不是 ${version}（${code}），先写好这一版改了什么" >&2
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
cp app/build/outputs/apk/release/app-release.apk "build/release/$file"
tools=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
signer=$("$tools/apksigner" -J-enable-native-access=ALL-UNNAMED verify --print-certs "build/release/$file" | sed -n 's/.*certificate SHA-256 digest: //p' | sort -u)
if [[ $signer != "$SIGNER" ]]; then
  echo "签名不对：安装包是 ${signer}，应当是 $SIGNER" >&2
  exit 1
fi
jq --arg file "$file" --argjson size "$(wc -c < "build/release/$file")" \
  '{code: .notes[0].code, version: .notes[0].version, file: $file, size: $size, oldest, notes: .notes[:10]}' releases.json > build/release/latest.json
echo "打好了：build/release/$file，$(jq .size build/release/latest.json) 字节"
