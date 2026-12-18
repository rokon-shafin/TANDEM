#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
mkdir -p target
ROOT=$(mktemp -d "$PWD/target/study-kotlin-probe.XXXXXX")
mkdir -p "$ROOT/src/main/kotlin" "$ROOT/src/test/kotlin"
cp tools/recovery/study-kotlin-probe-pom.xml "$ROOT/pom.xml"
cp android/app/src/main/java/com/tandem/mobile/data/StudyNotebookModels.kt \
   android/app/src/main/java/com/tandem/mobile/ui/StudyNotebookSupport.kt "$ROOT/src/main/kotlin/"
cp android/app/src/test/java/com/tandem/mobile/ui/StudyNotebookSupportTest.kt "$ROOT/src/test/kotlin/"
mvn -q -f "$ROOT/pom.xml" test
cat "$ROOT/target/surefire-reports/com.tandem.mobile.ui.StudyNotebookSupportTest.txt"
