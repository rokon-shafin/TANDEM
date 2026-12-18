#!/usr/bin/env bash
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/../.." && pwd)
SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
if [[ -z "$SDK" || ! -f "$SDK/platforms/android-35/android.jar" ]]; then
    echo "Set ANDROID_HOME or ANDROID_SDK_ROOT to an SDK containing platform 35." >&2
    exit 1
fi
export ANDROID_HOME="$SDK" ANDROID_SDK_ROOT="$SDK"
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$ROOT/target/gradle-home}"
export ANDROID_USER_HOME="${ANDROID_USER_HOME:-$ROOT/target/android-toolchain/android-user}"
mkdir -p "$ANDROID_USER_HOME"
cd "$ROOT/android"
./gradlew --no-daemon --max-workers=2 --console=plain :app:assembleDebug :app:testDebugUnitTest \
    --tests '*PlannerSupportTest' --tests '*PlannerTimelineTest' --tests '*StudyNotebookSupportTest' \
    --tests '*FocusTimerSupportTest' --tests '*HabitRoutineSupportTest' --tests '*InsightsSupportTest' \
    --tests '*GoalPayloadTest' --tests '*AppearanceSettingsTest' --tests '*NavigationLoadPolicyTest' \
    --tests '*WindowRequestsTest'
printf 'Debug APK: %s\n' "$ROOT/android/app/build/outputs/apk/debug/app-debug.apk"
