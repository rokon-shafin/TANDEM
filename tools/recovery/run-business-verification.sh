#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."

# Explicit selection keeps unrelated test suites outside this runner.
mvn -q -Dtest=ReminderRecoveryServiceTest,ReminderRangeRecoveryTest,ReminderWindowTest,ReminderCalendarTest,NotificationPaginationTest,AnalyticsRangeTest,CalendarSelectionTest,ScheduleTimingTest,ScheduleSlotsTest,TaskPrioritySortTest,PlannerStudyPresentationTest,PlannerFormErrorTest,GoalProgressStatusTest,GoalMilestoneProgressTest,GoalFormRedirectTest,StudyPageTest,StudyPayloadTest,StudyPresentationTest,FocusSessionAccountingTest,TimeTrackingAccountingTest,TimeEntryTest,FocusSessionTest,HabitTest,ScheduledActivityTest,TaskRecordTest test
bash tools/recovery/run-study-kotlin-probe.sh
bash tools/recovery/run-planner-kotlin-probe.sh
bash tools/recovery/run-mobile-business-kotlin-probe.sh
for script in src/main/resources/static/js/*.js; do
    node --check "$script"
done
node --test tools/recovery/planner-layout.test.cjs

if [[ -n "${PG_BIN:-}" ]]; then
    bash tools/recovery/run-migration-probe.sh
else
    printf 'PostgreSQL probes skipped. Set PG_BIN to a PostgreSQL binary directory to run them.\n'
fi
