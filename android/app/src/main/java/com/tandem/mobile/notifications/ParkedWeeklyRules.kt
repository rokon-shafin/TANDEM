package com.tandem.mobile.notifications

import android.content.Context
import com.google.gson.Gson
import org.json.JSONArray
import org.json.JSONObject

/**
 * Weekly class alert rules parked across a logout/session expiry.
 *
 * Logout deletes every stored reminder (titles included) so nothing of the
 * previous account can surface for the next one — but that also deleted the
 * weekly rules, and they never came back after signing in again. The rules
 * themselves (weekday, times, alert choices; no subject/title) are parked
 * here, bound to their account, and restored only when that same account
 * syncs its classes from the server again. A different account never sees
 * or applies them, classes deleted on the server are not resurrected
 * (restore only overrides alert choices of a class the server still
 * returns), and parked rules expire after [PARKED_WEEKLY_RETENTION_MILLIS].
 */
internal const val PARKED_WEEKLY_RETENTION_MILLIS: Long = 30L * 24 * 60 * 60 * 1000

internal data class ParkedWeeklyRule(
    val accountId: Long,
    val rule: WeeklyReminderRule,
    val parkedAtMillis: Long
)

internal fun liveParkedWeeklyRules(
    parked: List<ParkedWeeklyRule>, nowMillis: Long
): List<ParkedWeeklyRule> = parked.filter {
    it.accountId > 0L && nowMillis - it.parkedAtMillis in 0..PARKED_WEEKLY_RETENTION_MILLIS
}

/**
 * Applies parked alert choices to the server's current classes for the same
 * account. Server weekday/times/title always win; only the member's alert
 * settings and sound are restored.
 */
internal fun restoreParkedWeeklyChoices(
    desired: List<Pair<String, WeeklyReminderRule>>,
    parked: List<ParkedWeeklyRule>,
    accountId: Long,
    nowMillis: Long
): List<Pair<String, WeeklyReminderRule>> {
    val bySeries = liveParkedWeeklyRules(parked, nowMillis)
        .filter { it.accountId == accountId }
        .associateBy { it.rule.seriesKey }
    if (bySeries.isEmpty()) return desired
    return desired.map { (title, rule) ->
        val parkedRule = bySeries[rule.seriesKey]?.rule
        if (parkedRule == null) {
            title to rule
        } else {
            title to rule.copy(
                settings = parkedRule.settings,
                soundChoice = parkedRule.soundChoice
            )
        }
    }
}

internal object ParkedWeeklyRuleStore {
    private const val PREFS = "tandem_parked_weekly_rules"
    private const val KEY_RULES = "rules"

    /** Parks rules from stored reminders about to be deleted at logout. */
    @Synchronized
    fun parkFrom(context: Context, reminders: List<StoredWorkReminder>) {
        val now = System.currentTimeMillis()
        val fresh = reminders
            .filter { it.accountId > 0L && it.weeklyRule != null }
            .distinctBy { it.accountId to it.weeklyRule!!.seriesKey }
            .map { ParkedWeeklyRule(it.accountId, it.weeklyRule!!, now) }
        if (fresh.isEmpty()) return
        val kept = liveParkedWeeklyRules(load(context), now)
            .filterNot { old ->
                fresh.any {
                    it.accountId == old.accountId &&
                        it.rule.seriesKey == old.rule.seriesKey
                }
            }
        save(context, kept + fresh)
    }

    /**
     * Returns and removes this account's parked rules. Call only after the
     * server class list loaded successfully, so a failed sync does not
     * consume them. Other accounts' parked rules stay parked (never
     * applied, never shown) until they expire or that account returns.
     */
    @Synchronized
    fun takeForAccount(context: Context, accountId: Long): List<ParkedWeeklyRule> {
        val now = System.currentTimeMillis()
        val live = liveParkedWeeklyRules(load(context), now)
        val mine = live.filter { it.accountId == accountId }
        if (mine.isNotEmpty() || live.size != load(context).size) {
            save(context, live.filterNot { it.accountId == accountId })
        }
        return mine
    }

    private fun load(context: Context): List<ParkedWeeklyRule> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_RULES, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { index ->
                val item = array.getJSONObject(index)
                ParkedWeeklyRule(
                    accountId = item.getLong("accountId"),
                    rule = Gson().fromJson(
                        item.getString("rule"), WeeklyReminderRule::class.java
                    ),
                    parkedAtMillis = item.getLong("parkedAtMillis")
                )
            }.filter { it.rule != null }
        }.getOrDefault(emptyList())
    }

    private fun save(context: Context, parked: List<ParkedWeeklyRule>) {
        val array = JSONArray()
        parked.forEach { entry ->
            array.put(
                JSONObject()
                    .put("accountId", entry.accountId)
                    .put("rule", Gson().toJson(entry.rule))
                    .put("parkedAtMillis", entry.parkedAtMillis)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_RULES, array.toString()).apply()
    }
}
