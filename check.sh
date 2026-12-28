#!/usr/bin/env bash
# What has to hold before a commit: the tests, lint, and a package built like a release that stays small (docs/design.md §13).
set -euo pipefail
cd "$(dirname "$0")"

node --test --test-reporter=dot contract/
./gradlew --console=plain --quiet :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleTrial

# Packed with the same care as what is released (scripts/package.sh), as that is what people download.
most=3000000
"$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)/zipalign" -f -z 4 app/build/outputs/apk/trial/app-trial.apk build/packed.apk
size=$(wc -c < build/packed.apk | tr -d ' ')
if ((size > most)); then
  echo "The package has grown to $size bytes; $most is the most" >&2
  exit 1
fi
echo "Checked; the package is $size bytes"
