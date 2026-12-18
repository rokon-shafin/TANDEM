#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
mkdir -p target
ROOT=$(mktemp -d "$PWD/target/planner-kotlin-probe.XXXXXX")
mkdir -p "$ROOT/src/main/kotlin" "$ROOT/src/test/kotlin"
cp tools/recovery/study-kotlin-probe-pom.xml "$ROOT/pom.xml"
cp android/app/src/main/java/com/tandem/mobile/data/ApiModels.kt \
   android/app/src/main/java/com/tandem/mobile/ui/PlannerSupport.kt \
   android/app/src/main/java/com/tandem/mobile/ui/WindowRequests.kt "$ROOT/src/main/kotlin/"
cp android/app/src/test/java/com/tandem/mobile/ui/PlannerTimelineTest.kt \
   android/app/src/test/java/com/tandem/mobile/ui/PlannerSupportTest.kt \
   android/app/src/test/java/com/tandem/mobile/ui/WindowRequestsTest.kt "$ROOT/src/test/kotlin/"
mvn -q -f "$ROOT/pom.xml" test
cat "$ROOT"/target/surefire-reports/com.tandem.mobile.ui.*Test.txt
