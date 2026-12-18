#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
mkdir -p target
ROOT=$(mktemp -d "$PWD/target/mobile-business-kotlin-probe.XXXXXX")
mkdir -p "$ROOT/src/main/kotlin" "$ROOT/src/test/kotlin"
cp tools/recovery/study-kotlin-probe-pom.xml "$ROOT/pom.xml"
cp android/app/src/main/java/com/tandem/mobile/data/ApiModels.kt \
   android/app/src/main/java/com/tandem/mobile/ui/FocusTimerSupport.kt \
   android/app/src/main/java/com/tandem/mobile/ui/HabitRoutineSupport.kt \
   android/app/src/main/java/com/tandem/mobile/ui/InsightsSupport.kt "$ROOT/src/main/kotlin/"
cp android/app/src/test/java/com/tandem/mobile/ui/FocusTimerSupportTest.kt \
   android/app/src/test/java/com/tandem/mobile/ui/HabitRoutineSupportTest.kt \
   android/app/src/test/java/com/tandem/mobile/ui/InsightsSupportTest.kt \
   android/app/src/test/java/com/tandem/mobile/ui/GoalPayloadTest.kt "$ROOT/src/test/kotlin/"
mvn -q -f "$ROOT/pom.xml" test
cat "$ROOT"/target/surefire-reports/com.tandem.mobile.ui.*Test.txt
