#!/usr/bin/env bash
# What has to hold before a commit: the tests, lint, and a package built like a release that stays small (docs/design.md §13).
set -euo pipefail
cd "$(dirname "$0")"

node --test --test-reporter=dot contract/
./gradlew --console=plain --quiet :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleTrial

most=3000000
size=$(wc -c < app/build/outputs/apk/trial/app-trial.apk | tr -d ' ')
if ((size > most)); then
  echo "The package has grown to $size bytes; $most is the most" >&2
  exit 1
fi
echo "Checked; the package is $size bytes"
