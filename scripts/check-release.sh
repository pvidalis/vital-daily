#!/usr/bin/env bash
# Build the release candidate and optionally check the APK signed in Android Studio.
set -euo pipefail

root="$(dirname -- "$(realpath -- "${BASH_SOURCE[0]}")")/.."
cd "$root"
if (( $# > 2 || ($# == 1) )); then
    echo "Usage: $0 [signed-apk android-sdk-build-tools-directory]" >&2
    exit 2
fi

./gradlew :app:testDebugUnitTest :app:assembleDebugAndroidTest :app:assembleRelease -Pksp.incremental=false
if (( $# == 0 )); then
    echo "Builds and local tests passed. Run the emulator tests and signed-APK smoke check in docs/testing.md."
    exit 0
fi

apk="$1"
build_tools="$2"
if [[ ! -f "$apk" || ! -x "$build_tools/aapt2" || ! -f "$build_tools/lib/apksigner.jar" ]]; then
    echo "Provide an existing signed APK and Android SDK build-tools directory." >&2
    exit 2
fi

java_bin=java
if [[ -n "${JAVA_HOME:-}" ]]; then java_bin="$JAVA_HOME/bin/java"; fi
"$java_bin" -jar "$build_tools/lib/apksigner.jar" verify --verbose "$apk"
signed_badging="$("$build_tools/aapt2" dump badging "$apk")"
built_badging="$("$build_tools/aapt2" dump badging app/build/outputs/apk/release/app-release-unsigned.apk)"
[[ "${signed_badging%%$'\n'*}" == "${built_badging%%$'\n'*}" ]] || {
    echo "The signed APK does not match the candidate's package and version metadata." >&2
    exit 1
}
grep -q "^launchable-activity: name='com.vitalblue.vitaldaily.ui.journal.JournalActivity'" <<< "$signed_badging"
echo "${signed_badging%%$'\n'*}"
echo "Signature, candidate version, and journal launcher verified. The startup/upgrade smoke check is still required."
