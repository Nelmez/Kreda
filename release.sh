#!/bin/sh
# Builds the release APK and publishes it as GitHub release v<versionName>; installed apps update from it.
set -eu
cd "$(dirname "$0")"
version=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' app/build.gradle.kts)
[ -z "$(git status --porcelain)" ] || { echo "Commit your changes first."; exit 1; }
git push
./gradlew -q testDebugUnitTest assembleRelease
mkdir -p build
cp app/build/outputs/apk/release/app-release.apk "build/Kreda-$version.apk"
gh release create "v$version" "build/Kreda-$version.apk" --target "$(git rev-parse HEAD)" --title "Kreda $version" --notes "${1:-Kreda $version}" --latest
