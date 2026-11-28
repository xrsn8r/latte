#!/usr/bin/env bash
# Renders README screenshots with Robolectric (real blur via hardware rendering).
# Usage: scripts/screenshots.sh [testName ...]
# Set ROBOLECTRIC_DEPS to a directory holding android-all-instrumented jars to run offline.
set -euo pipefail
cd "$(dirname "$0")/.."
tests=("$@")
if [ ${#tests[@]} -eq 0 ]; then
  tests=($(grep -oP '(?<=fun )\w+(?=\(\))' app/src/test/java/app/latte/shots/ScreenshotTest.kt | grep -v -e setUp -e settle -e tearDown -e vm))
fi
extra=()
[ -n "${ROBOLECTRIC_DEPS:-}" ] && extra+=("-ProbolectricDeps=$ROBOLECTRIC_DEPS")
for t in "${tests[@]}"; do
  echo "• $t"
  ./gradlew -q :app:testDebugUnitTest --rerun -Pscreenshots -PpixelCopyMode=hardware "${extra[@]}" \
    --tests "app.latte.shots.ScreenshotTest.$t" --console=plain
done
echo "Saved to docs/screenshots/"
