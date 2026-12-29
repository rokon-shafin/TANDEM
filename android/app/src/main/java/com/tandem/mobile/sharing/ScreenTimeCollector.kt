package com.tandem.mobile.sharing

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import com.tandem.mobile.data.ScreenTimeAppRequest
import com.tandem.mobile.data.ScreenTimeUploadRequest
import com.tandem.mobile.ui.UsageEventSample
import com.tandem.mobile.ui.aggregateUsage
import com.tandem.mobile.ui.usageMinutes
import java.time.LocalDate
import java.time.ZoneId

/**
 * Reads this phone's own app usage for one local day from UsageStats.
 *
 * <p>Only runs after the member grants Usage Access in Android settings and
 * turns screen-time sharing on. Events are replayed (resumed/paused) rather
 * than trusting bucket totals, clipped to the local day, with the launcher
 * and System UI excluded. Nothing here can read another person's phone.
 */
object ScreenTimeCollector {
    private const val MAX_APPS = 100

    fun collect(context: Context, date: LocalDate, zone: ZoneId = ZoneId.systemDefault()):
        ScreenTimeUploadRequest? {
        if (!SharingPermissions.hasUsageAccess(context)) return null
        val usageStats = context.getSystemService(Context.USAGE_STATS_SERVICE)
            as? UsageStatsManager ?: return null
        val dayStart = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = minOf(
            date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
            System.currentTimeMillis()
        )
        if (dayEnd <= dayStart) {
            return ScreenTimeUploadRequest(date.toString(), 0, 0, emptyList())
        }
        // Look back a day so an app already foreground at midnight is clipped
        // to the day instead of being missed entirely.
        val queryStart = dayStart - LOOKBACK_MILLIS
        val samples = mutableListOf<UsageEventSample>()
        val events = usageStats.queryEvents(queryStart, dayEnd)
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val packageName = event.packageName ?: continue
            samples += UsageEventSample(packageName, event.eventType, event.timeStamp)
        }
        val aggregation = aggregateUsage(
            events = samples,
            dayStartMillis = dayStart,
            dayEndMillis = dayEnd,
            deniedPackages = deniedPackages(context)
        )
        val apps = aggregation.foregroundMillisByPackage.entries
            .map { (packageName, millis) ->
                ScreenTimeAppRequest(
                    packageName = packageName,
                    appName = appLabel(context, packageName),
                    minutes = usageMinutes(millis)
                )
            }
            .filter { it.minutes >= 1 }
            .sortedWith(
                compareByDescending<ScreenTimeAppRequest> { it.minutes }
                    .thenBy { it.packageName }
            )
            .take(MAX_APPS)
        val totalMinutes = usageMinutes(aggregation.foregroundMillisByPackage.values.sum())
            .coerceIn(0, 1_440)
        return ScreenTimeUploadRequest(
            date = date.toString(),
            totalMinutes = totalMinutes,
            unlocks = aggregation.unlocks.coerceIn(0, 10_000),
            apps = apps
        )
    }

    /** Today and yesterday, ready to upsert; yesterday settles after midnight. */
    fun collectTodayAndYesterday(context: Context): List<ScreenTimeUploadRequest> {
        val today = LocalDate.now()
        return listOfNotNull(
            collect(context, today.minusDays(1)),
            collect(context, today)
        )
    }

    private fun deniedPackages(context: Context): Set<String> {
        val denied = mutableSetOf("com.android.systemui", "android")
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val launcher = context.packageManager
            .resolveActivity(home, 0)?.activityInfo?.packageName
        if (!launcher.isNullOrBlank()) denied += launcher
        return denied
    }

    private fun appLabel(context: Context, packageName: String): String {
        val label = runCatching {
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            context.packageManager.getApplicationLabel(info).toString()
        }.getOrNull()
        return label?.takeIf { it.isNotBlank() }?.take(255)
            ?: packageName.substringAfterLast('.')
                .replaceFirstChar { it.uppercase() }
                .take(255)
    }

    private const val LOOKBACK_MILLIS = 24L * 60L * 60L * 1_000L
}
