package com.tandem.mobile.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tandem.mobile.TandemApplication
import com.tandem.mobile.data.PlannerDto
import com.tandem.mobile.data.RoutineDto
import com.tandem.mobile.data.TaskDto
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

/**
 * Local alarms for the signed-in member's own synced work.
 *
 * Until now only the dialogs on the creating phone scheduled alarms, so a
 * task/planner block/class created by the admin, on the web, or on another
 * device never rang on this phone. This sync fetches the member's own items
 * from the server and reconciles device-local alarms with them:
 * account-bound (other members' items are never scheduled), deduped against
 * alarms the dialogs already set (same item keys), and completed, deleted
 * or rescheduled items have their stale alarms cancelled.
 *
 * Explicit times are honoured. A task with a due date but no time, and an
 * all-day planner block, use the documented default of 09:00 account time
 * so they still alert instead of silently never ringing.
 */
internal const val SYNCED_DEFAULT_TIME = "09:00"
internal const val SYNCED_PLANNER_WINDOW_DAYS = 30L

internal data class SyncedWorkItem(
    val itemKey: String,
    val title: String,
    val startMillis: Long,
    val endMillis: Long?,
    val occurrenceDate: String,
    /** Server-stored before-offset for planner items; -1 = off. */
    val reminderMinutes: Int = -1
)

internal fun syncedTaskItems(
    tasks: List<TaskDto>, accountId: Long, zone: ZoneId
): List<SyncedWorkItem> = tasks.asSequence()
    .filter { it.ownerId == accountId && it.status in setOf("PENDING", "IN_PROGRESS") }
    .mapNotNull { task ->
        val deadline = task.deadline?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val date = runCatching { LocalDate.parse(deadline.take(10)) }.getOrNull()
            ?: return@mapNotNull null
        val time = if (deadline.length > 15) {
            runCatching { LocalTime.parse(deadline.substring(11, 16)) }.getOrNull()
        } else {
            null
        } ?: LocalTime.parse(SYNCED_DEFAULT_TIME)
        SyncedWorkItem(
            itemKey = "task:${task.id}",
            title = task.title,
            startMillis = date.atTime(time).atZone(zone).toInstant().toEpochMilli(),
            endMillis = null,
            occurrenceDate = date.toString()
        )
    }
    .distinctBy { it.itemKey }
    .toList()

internal fun syncedPlannerItems(
    planner: List<PlannerDto>, accountId: Long, zone: ZoneId, nowMillis: Long
): List<SyncedWorkItem> = planner.asSequence()
    .filter { it.ownerId == accountId && it.status in setOf("PENDING", "IN_PROGRESS") && it.reminderMinutes >= 0 }
    .mapNotNull { item ->
        val date = runCatching { LocalDate.parse(item.date.take(10)) }.getOrNull()
            ?: return@mapNotNull null
        val startTime = item.start?.take(5)?.let {
            runCatching { LocalTime.parse(it) }.getOrNull()
        } ?: LocalTime.parse(SYNCED_DEFAULT_TIME)
        val endTime = item.end?.take(5)?.let {
            runCatching { LocalTime.parse(it) }.getOrNull()
        }?.takeIf { it.isAfter(startTime) }
        SyncedWorkItem(
            itemKey = "planner:${item.id}",
            title = item.title,
            startMillis = date.atTime(startTime).atZone(zone).toInstant().toEpochMilli(),
            endMillis = endTime?.let { date.atTime(it).atZone(zone).toInstant().toEpochMilli() },
            occurrenceDate = date.toString(),
            reminderMinutes = item.reminderMinutes
        )
    }
    // One alarm set per series: the nearest occurrence that still has a
    // future alert. Later occurrences are picked up by the next sync.
    .groupBy { it.itemKey }
    .values
    .mapNotNull { occurrences ->
        occurrences.sortedBy { it.startMillis }.firstOrNull { occurrence ->
            (occurrence.endMillis ?: occurrence.startMillis) > nowMillis
        }
    }

internal fun syncedRoutineRules(
    routines: List<RoutineDto>, accountId: Long, timezone: String,
    defaults: WorkReminderDefaults
): List<Pair<String, WeeklyReminderRule>> = routines.asSequence()
    .filter { it.ownerId == accountId }
    .distinctBy { it.id }
    .map { routine ->
        routine.subject to WeeklyReminderRule(
            seriesKey = "routine:${routine.id}",
            weekday = routine.weekday,
            start = routine.start.take(5),
            end = routine.end.take(5),
            timezone = timezone,
            settings = defaults.settings,
            soundChoice = defaults.soundChoice
        )
    }
    .toList()

/**
 * True when stored alarms already cover [item] as-is: same title and
 * occurrence, and every stored phase still aligns with the item's start/end
 * (allowing quiet-hours deferral and a short snooze). This keeps dialog-set
 * custom settings and snoozes intact instead of overwriting them with
 * defaults on every sync.
 */
internal fun syncedItemAlreadyScheduled(
    item: SyncedWorkItem, existing: List<StoredWorkReminder>
): Boolean {
    if (existing.isEmpty()) return false
    if (existing.any { it.title != item.title }) return false
    if (existing.any {
            it.occurrenceDate != null && it.occurrenceDate != item.occurrenceDate
        }
    ) return false
    // Trigger times may include quiet-hour delays or snoozes. Compare the
    // original schedule anchors instead of guessing from the delivery time.
    return existing.all {
        it.scheduledStartMillis == item.startMillis &&
            it.scheduledEndMillis == item.endMillis &&
            (it.phase != WorkReminderPhase.BEFORE || item.reminderMinutes < 0 ||
                (item.reminderMinutes > 0 && it.beforeMinutes == item.reminderMinutes))
    }
}

/** Settings for a reschedule: preserve the item's existing choices if any. */
internal fun syncedSettingsFor(
    item: SyncedWorkItem,
    existing: List<StoredWorkReminder>,
    defaults: WorkReminderDefaults
): Pair<WorkReminderSettings, NotificationSoundChoice> {
    if (existing.isEmpty()) {
        val settings = if (item.reminderMinutes >= 0) {
            defaults.settings.copy(
                beforeEnabled = item.reminderMinutes > 0,
                beforeMinutes = item.reminderMinutes.takeIf { it > 0 }
                    ?: defaults.settings.beforeMinutes,
                atStartEnabled = if (item.reminderMinutes == 0) true else defaults.settings.atStartEnabled
            )
        } else {
            defaults.settings
        }
        return settings to defaults.soundChoice
    }
    val first = existing.first()
    return WorkReminderSettings(
        beforeEnabled = if (item.reminderMinutes >= 0) item.reminderMinutes > 0
            else existing.any { it.phase == WorkReminderPhase.BEFORE },
        beforeMinutes = item.reminderMinutes.takeIf { it > 0 } ?: first.beforeMinutes,
        atStartEnabled = item.reminderMinutes == 0 ||
            existing.any { it.phase == WorkReminderPhase.AT_START },
        afterEnabled = existing.any { it.phase == WorkReminderPhase.AFTER },
        vibrationEnabled = first.vibrationEnabled,
        ringEvenOnSilent = defaults.settings.ringEvenOnSilent
    ) to first.soundChoice
}

/**
 * Reconciles stored alarms with one successfully loaded source. Only keys
 * with [managedPrefix] are cancelled when absent from [desired], so a
 * partial/failed source never wipes another source's alarms.
 * [cancelWindowEndMillis] bounds planner cancellation to the fetched range.
 */
internal fun reconcileSyncedItems(
    context: Context,
    desired: List<SyncedWorkItem>,
    managedPrefix: String,
    zone: ZoneId,
    cancelWindowEndMillis: Long = Long.MAX_VALUE
) {
    val defaults = WorkReminderScheduler.readDefaults(context)
    val stored = WorkReminderScheduler.storedForCurrentAccount(context)
    val desiredKeys = desired.map { it.itemKey }.toSet()
    stored.filter {
        it.itemKey.startsWith(managedPrefix) && it.itemKey !in desiredKeys &&
            it.weeklyRule == null && it.triggerAtMillis <= cancelWindowEndMillis
    }.map { it.itemKey }.distinct().forEach { key ->
        WorkReminderScheduler.cancelItem(context, key)
    }
    desired.forEach { item ->
        val existing = stored.filter { it.itemKey == item.itemKey }
        if (syncedItemAlreadyScheduled(item, existing)) return@forEach
        val (settings, sound) = syncedSettingsFor(item, existing, defaults)
        // explicitReschedule=false: a Done tap whose completion has not
        // synced yet still suppresses the alert; sync must not resurrect it.
        WorkReminderScheduler.scheduleItem(
            context = context,
            itemKey = item.itemKey,
            title = item.title,
            startMillis = item.startMillis,
            endMillis = item.endMillis,
            settings = settings,
            soundChoice = sound,
            zone = zone,
            occurrenceDate = item.occurrenceDate,
            explicitReschedule = false
        )
    }
}

internal fun reconcileSyncedRoutines(
    context: Context,
    desired: List<Pair<String, WeeklyReminderRule>>
) {
    val stored = WorkReminderScheduler.storedForCurrentAccount(context)
    val desiredSeries = desired.map { it.second.seriesKey }.toSet()
    stored.mapNotNull { it.weeklyRule?.seriesKey }.distinct()
        .filter { it.startsWith("routine:") && it !in desiredSeries }
        .forEach { WorkReminderScheduler.cancelSeries(context, it) }
    desired.forEach { (title, rule) ->
        val existingRule = WorkReminderScheduler.weeklyRule(context, rule.seriesKey)
        val existingTitle = stored.firstOrNull {
            it.weeklyRule?.seriesKey == rule.seriesKey
        }?.title
        if (existingRule != null && existingTitle == title &&
            existingRule.weekday == rule.weekday &&
            existingRule.start == rule.start && existingRule.end == rule.end &&
            existingRule.timezone == rule.timezone
        ) {
            return@forEach
        }
        // Keep the member's per-class alert choices when only the class
        // details changed; new/restored classes use the defaults carried
        // in [rule].
        val effective = if (existingRule != null) {
            rule.copy(settings = existingRule.settings, soundChoice = existingRule.soundChoice)
        } else {
            rule
        }
        WorkReminderScheduler.scheduleWeekly(context, title, effective)
    }
}

/** Fetches own tasks/planner/classes and reconciles local alarms. */
class SyncedReminderSyncWorker(
    context: Context, params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? TandemApplication ?: return Result.failure()
        val session = app.tokens.read() ?: return Result.success()
        val accountId = session.accountId
        val zone = runCatching { ZoneId.of(session.timezone ?: "Asia/Dhaka") }
            .getOrDefault(ZoneId.of("Asia/Dhaka"))
        var anyFailure = false

        // Each source reconciles only when it loaded successfully: a 403
        // (module revoked) or network failure must not cancel alarms that
        // a later successful sync would simply recreate, and must never
        // touch another account's alarms after a mid-sync account switch.
        try {
            val tasks = mutableListOf<TaskDto>()
            var page = 0
            while (true) {
                val result = app.repository.tasksForReminderSync(page)
                tasks += result.items
                if (page + 1 >= result.totalPages) break
                // Never reconcile a truncated snapshot. The guard also
                // prevents a malformed pagination response looping forever.
                if (result.items.isEmpty() || page >= 10_000) {
                    throw java.io.IOException("Incomplete task snapshot")
                }
                page++
            }
            if (app.tokens.read()?.accountId == accountId) {
                reconcileSyncedItems(
                    applicationContext, syncedTaskItems(tasks, accountId, zone),
                    managedPrefix = "task:", zone = zone
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            anyFailure = true
        }

        try {
            val today = LocalDate.now(zone)
            val planner = app.repository.plannerRangeForReminderSync(
                today.toString(), today.plusDays(SYNCED_PLANNER_WINDOW_DAYS).toString()
            )
            if (app.tokens.read()?.accountId == accountId) {
                val windowEnd = today.plusDays(SYNCED_PLANNER_WINDOW_DAYS + 1)
                    .atStartOfDay(zone).toInstant().toEpochMilli()
                reconcileSyncedItems(
                    applicationContext,
                    syncedPlannerItems(planner, accountId, zone, System.currentTimeMillis()),
                    managedPrefix = "planner:", zone = zone,
                    cancelWindowEndMillis = windowEnd
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            anyFailure = true
        }

        try {
            val routines = app.repository.routines()
            if (app.tokens.read()?.accountId == accountId) {
                val defaults = WorkReminderScheduler.readDefaults(applicationContext)
                // Restore this account's parked weekly alert choices from
                // before logout; consumed only now that the server class
                // list loaded, and only for classes it still returns.
                val parked = ParkedWeeklyRuleStore
                    .takeForAccount(applicationContext, accountId)
                reconcileSyncedRoutines(
                    applicationContext,
                    restoreParkedWeeklyChoices(
                        syncedRoutineRules(routines, accountId, zone.id, defaults),
                        parked, accountId, System.currentTimeMillis()
                    )
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            anyFailure = true
        }

        return if (anyFailure) Result.retry() else Result.success()
    }

    companion object {
        private const val UNIQUE_ONCE = "tandem-synced-reminders-once"
        private const val UNIQUE_PERIODIC = "tandem-synced-reminders-periodic"

        /** Run on app open / login so other-device items alarm promptly. */
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<SyncedReminderSyncWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_ONCE, ExistingWorkPolicy.KEEP, request
            )
        }

        fun enqueuePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<SyncedReminderSyncWorker>(
                1, TimeUnit.HOURS
            )
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request
            )
        }
    }
}
