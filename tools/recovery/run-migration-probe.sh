#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
: "${PG_BIN:?Set PG_BIN to the PostgreSQL binary directory}"
mkdir -p target
ROOT=$(mktemp -d "$PWD/target/recovery-probe.XXXXXX")
mkdir -p "$ROOT/socket"
mvn -q -DskipTests compile dependency:build-classpath -Dmdep.outputFile="$ROOT/classpath"
"$PG_BIN/initdb" -D "$ROOT/data" --no-locale -E UTF8 > "$ROOT/init.log" 2>&1
PORT=$(python3 -c 'import socket; s=socket.socket(); s.bind(("127.0.0.1",0)); print(s.getsockname()[1]); s.close()')
"$PG_BIN/pg_ctl" -D "$ROOT/data" -l "$ROOT/server.log" -o "-h 127.0.0.1 -p $PORT -k $ROOT/socket" -w start
trap '"$PG_BIN/pg_ctl" -D "$ROOT/data" -m fast -w stop' EXIT
java -cp "$(cat "$ROOT/classpath")" tools/recovery/MigrationProbe.java "$PORT" > "$ROOT/probe.log" 2>&1
java -cp "target/classes:$(cat "$ROOT/classpath")" tools/recovery/HibernateSchemaProbe.java "$PORT" > "$ROOT/hibernate.log" 2>&1
java -cp "target/classes:$(cat "$ROOT/classpath")" tools/recovery/StudyPersistenceProbe.java "$PORT" > "$ROOT/study.log" 2>&1 || { tail -50 "$ROOT/study.log"; exit 1; }
javac -cp "target/classes:$(cat "$ROOT/classpath")" -d "$ROOT" tools/recovery/ReminderDeliveryProbe.java tools/recovery/ReminderRecoveryProbe.java tools/recovery/GoalPresentationProbe.java tools/recovery/FocusLockProbe.java tools/recovery/TaskTimeCreditProbe.java tools/recovery/GoalModeProbe.java tools/recovery/ScheduleProjectionProbe.java tools/recovery/TaskSortProbe.java tools/recovery/TaskPageBenchmark.java
java -cp "$ROOT:target/classes:$(cat "$ROOT/classpath")" ReminderRecoveryProbe "$PORT" > "$ROOT/recovery.log" 2>&1 || { tail -50 "$ROOT/recovery.log"; exit 1; }
java -cp "target/classes:$(cat "$ROOT/classpath")" tools/recovery/ReminderDeliveryProbe.java "$PORT" > "$ROOT/reminders.log" 2>&1 || { tail -50 "$ROOT/reminders.log"; exit 1; }
java -cp "$ROOT:target/classes:$(cat "$ROOT/classpath")" GoalPresentationProbe "$PORT" > "$ROOT/goals.log" 2>&1 || { tail -50 "$ROOT/goals.log"; exit 1; }
java -cp "$ROOT:target/classes:$(cat "$ROOT/classpath")" FocusLockProbe "$PORT" > "$ROOT/focus.log" 2>&1 || { tail -50 "$ROOT/focus.log"; exit 1; }
java -cp "$ROOT:target/classes:$(cat "$ROOT/classpath")" TaskTimeCreditProbe "$PORT" > "$ROOT/task-time.log" 2>&1 || { tail -50 "$ROOT/task-time.log"; exit 1; }
java -cp "$ROOT:target/classes:$(cat "$ROOT/classpath")" GoalModeProbe "$PORT" > "$ROOT/goal-mode.log" 2>&1 || { tail -50 "$ROOT/goal-mode.log"; exit 1; }
java -cp "$ROOT:target/classes:$(cat "$ROOT/classpath")" ScheduleProjectionProbe "$PORT" > "$ROOT/schedule.log" 2>&1 || { tail -50 "$ROOT/schedule.log"; exit 1; }
java -cp "$ROOT:target/classes:$(cat "$ROOT/classpath")" TaskSortProbe "$PORT" > "$ROOT/task-sort.log" 2>&1 || { tail -50 "$ROOT/task-sort.log"; exit 1; }
if [[ "${TANDEM_BENCHMARK:-0}" == 1 ]]; then
    java -cp "$ROOT:target/classes:$(cat "$ROOT/classpath")" TaskPageBenchmark "$PORT" > "$ROOT/benchmark.log" 2>&1 || { tail -50 "$ROOT/benchmark.log"; exit 1; }
    grep TASK_PAGE_SYNTHETIC "$ROOT/benchmark.log"
fi
grep -E '^(CLEAN migrations|BASELINE migrations|UPGRADE migrations|V20_BASELINE migrations|V20_UPGRADE migrations|COLUMN_INVENTORY_MATCH)=' "$ROOT/probe.log"
grep HIBERNATE_VALIDATE_PASS "$ROOT/hibernate.log"
grep TASK_PRIORITY_PAGING_PASS "$ROOT/task-sort.log"
grep SCHEDULE_PROJECTION_PASS "$ROOT/schedule.log"
grep GOAL_MODE_LIFECYCLE_PASS "$ROOT/goal-mode.log"
grep TASK_TIME_CREDIT_CONCURRENCY_PASS "$ROOT/task-time.log"
grep FOCUS_LOCK_QUERIES_PASS "$ROOT/focus.log"
grep GOAL_PRESENTATION_BATCH_PASS "$ROOT/goals.log"
grep STUDY_PERSISTENCE_PASS "$ROOT/study.log"
grep REMINDER_RECOVERY_ROLLBACK_CONCURRENCY_PASS "$ROOT/recovery.log"
grep REMINDER_CONCURRENT_INSERT_PASS "$ROOT/reminders.log"
printf 'Logs and disposable data: %s\n' "$ROOT"
