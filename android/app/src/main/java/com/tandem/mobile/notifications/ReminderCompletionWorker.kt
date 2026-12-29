package com.tandem.mobile.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.tandem.mobile.R
import com.tandem.mobile.TandemApplication
import kotlinx.coroutines.CancellationException

/** The ledger owns the operation ID and state. WorkManager owns delivery attempts. */
class ReminderCompletionWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as TandemApplication
        val ledger = ReminderCompletionStore.ledger(applicationContext)
        val id = inputData.getString("operation") ?: run {
            // Work queued by an older app version can still be delivered after an update.
            val account = inputData.getLong("account", 0L)
            if (!reminderBelongsTo(account, app.tokens.read()?.accountId)) return Result.failure()
            val target = CompletionTarget.create(account, inputData.getString("key") ?: return Result.failure(),
                inputData.getString("date")) ?: return Result.failure()
            // Legacy work for an operation the user has since superseded by
            // rescheduling/reopening must not start a new completion cycle.
            if (ledger.findByTarget(target)?.state == CompletionState.SUPERSEDED) return Result.success()
            ledger.begin(target).also { WorkReminderScheduler.cancelOccurrence(applicationContext, target) }.operationId
        }
        val record = ledger.find(id) ?: return Result.success()
        val target = record.target
        if (!reminderBelongsTo(target.account, app.tokens.read()?.accountId)) return Result.failure()
        if (record.state == CompletionState.FAILED) return Result.failure()
        if (record.state == CompletionState.SYNCED) return Result.success()
        // Superseded by an explicit reschedule/reopen: never submit, and do
        // not cancel the rescheduled item's new alert.
        if (record.state == CompletionState.SUPERSEDED) return Result.success()
        val source = reminderSource(target.key) ?: return Result.failure()
        var status: Int? = null
        val outcome = completionAttempt(ledger, id) {
            val response = when (source.first) {
                "task" -> app.repository.completeReminderTask(id, source.second)
                "planner" -> app.repository.completeReminderPlanner(id, source.second, requireNotNull(target.date))
                else -> error("Unknown completion source")
            }
            status = response.code()
            // A conflicting in-progress operation can be retried with the same ID.
            if (status == 409 && runAttemptCount < 8) 503 else response.code()
        }
        return when (outcome) {
            CompletionResult.SUCCESS -> {
                finishLocal(applicationContext, record)
                Result.success()
            }
            CompletionResult.RETRY -> Result.retry()
            CompletionResult.SUPERSEDED -> {
                // Rechecked immediately before submit (or superseded in
                // flight): the new occurrence and its alert stay untouched.
                CompletionRetryNotification.cancel(applicationContext, id)
                Result.success()
            }
            CompletionResult.FAILED -> {
                CompletionRetryNotification.show(applicationContext, id)
                Result.failure()
            }
        }
    }

    companion object {
        fun enqueue(context: Context, id: String, replace: Boolean = false) {
            val request = OneTimeWorkRequestBuilder<ReminderCompletionWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInputData(workDataOf("operation" to id))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("reminder-complete:$id", if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, request)
        }

        /** Repairs the gap between the ledger commit and WorkManager enqueue after a crash. */
        fun recover(context: Context) {
            val account = WorkReminderScheduler.currentAccountId(context)
            ReminderCompletionStore.ledger(context).pruneSynced()
            val records = ReminderCompletionStore.ledger(context).all().filter {
                reminderBelongsTo(it.target.account, account)
            }
            recoverCompletionRecords(records,
                pending = { record ->
                    WorkReminderScheduler.cancelOccurrence(context, record.target)
                    enqueue(context, record.operationId)
                },
                failed = { record ->
                    WorkReminderScheduler.cancelOccurrence(context, record.target)
                    CompletionRetryNotification.show(context, record.operationId)
                },
                synced = { CompletionRetryNotification.cancel(context, it.operationId) })
        }

        private fun finishLocal(context: Context, record: ReminderCompletion) {
            WorkReminderScheduler.cancelOccurrence(context, record.target)
            CompletionRetryNotification.cancel(context, record.operationId)
            // Keep a short synchronized receipt to absorb delayed duplicate Done actions.
        }

        /** Cancel one operation's queued WorkManager work and retry notification. */
        fun cancelWork(context: Context, id: String) {
            WorkManager.getInstance(context).cancelUniqueWork("reminder-complete:$id")
            CompletionRetryNotification.cancel(context, id)
        }

        /**
         * Explicit reschedule (date/time moved) or task reopen: tombstone the
         * item's old completion in every state and cancel its queued work,
         * so the new alert is not suppressed and the old worker cannot
         * complete the rescheduled/reopened item.
         */
        fun supersedeItem(context: Context, itemKey: String) {
            val account = WorkReminderScheduler.currentAccountId(context)
            if (account <= 0 || reminderSource(itemKey) == null) return
            supersedeCompletionForItem(ReminderCompletionStore.ledger(context), account, itemKey) { id ->
                cancelWork(context, id)
            }
        }

        /** Explicit reopen of one planner occurrence; other occurrences keep their completions. */
        fun supersedeOccurrence(context: Context, itemKey: String, date: String?) {
            val account = WorkReminderScheduler.currentAccountId(context)
            val target = CompletionTarget.create(account, itemKey, date) ?: return
            supersedeCompletionForOccurrence(ReminderCompletionStore.ledger(context), target) { id ->
                cancelWork(context, id)
            }
        }

        fun begin(context: Context, target: CompletionTarget) {
            queueCompletion(ReminderCompletionStore.ledger(context), target,
                cancel = { WorkReminderScheduler.cancelOccurrence(context, it) },
                enqueue = { enqueue(context, it) },
                failed = { CompletionRetryNotification.show(context, it) })
        }

        fun retry(context: Context, id: String) {
            val ledger = ReminderCompletionStore.ledger(context)
            val record = ledger.find(id) ?: return
            if (!reminderBelongsTo(record.target.account, WorkReminderScheduler.currentAccountId(context))) return
            if (record.state != CompletionState.FAILED) return
            ledger.transition(id, CompletionState.PENDING)
            CompletionRetryNotification.cancel(context, id)
            enqueue(context, id, replace = true)
        }
    }
}

/** A failed completion remains available for an explicit retry. */
internal object CompletionRetryNotification {
    private const val CHANNEL = "reminder_completion_retry"
    private const val ID = 1

    fun show(context: Context, operationId: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Completion updates", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val intent = Intent(context, WorkReminderReceiver::class.java).apply {
            action = WorkReminderReceiver.ACTION_RETRY_COMPLETION
            data = Uri.parse("tandem://completion-retry/$operationId")
            putExtra(WorkReminderReceiver.EXTRA_OPERATION_ID, operationId)
        }
        val retry = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Completion needs attention")
            .setContentText("The update could not be saved. Tap Retry to try again.")
            .setAutoCancel(false)
            .addAction(0, "Retry", retry)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify("completion:$operationId", ID, notification) }
    }

    fun cancel(context: Context, operationId: String) =
        NotificationManagerCompat.from(context).cancel("completion:$operationId", ID)

    fun hideAll(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.activeNotifications.filter { it.tag?.startsWith("completion:") == true }
            .forEach { manager.cancel(it.tag, it.id) }
    }
}
