package com.tandem.mobile.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Constraints
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.android.gms.tasks.Tasks
import com.tandem.mobile.TandemApplication
import retrofit2.HttpException
import java.util.concurrent.TimeUnit

internal fun pushRegistrationMatchesSession(requestedAccountId: Long, sessionAccountId: Long, firebaseConfigured: Boolean): Boolean =
    requestedAccountId >= 0L && requestedAccountId == sessionAccountId && firebaseConfigured

/** Retries registration of the latest Firebase token while the same account session remains active. */
class PushTokenRegistrationWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? TandemApplication ?: return Result.failure()
        val accountId = inputData.getLong(KEY_ACCOUNT, -1L)
        val session = app.tokens.read() ?: return Result.success()
        if (!pushRegistrationMatchesSession(accountId, session.accountId, FirebaseApp.getApps(applicationContext).isNotEmpty())) return Result.success()
        return try {
            val token = Tasks.await(FirebaseMessaging.getInstance().token, 20, TimeUnit.SECONDS)
            val runtimePermission = android.os.Build.VERSION.SDK_INT < 33 ||
                androidx.core.content.ContextCompat.checkSelfPermission(applicationContext,
                    android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!shouldPostDeviceNotification(
                    androidx.core.app.NotificationManagerCompat.from(applicationContext).areNotificationsEnabled(), runtimePermission)) {
                app.repository.removePushToken(token)
                return Result.success()
            }
            app.repository.registerPushToken(token)
            Result.success()
        } catch (failure: HttpException) {
            if (failure.code() == 401) { app.tokens.clear(); Result.success() }
            else if (failure.code() == 429 || failure.code() >= 500) Result.retry() else Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val KEY_ACCOUNT = "account_id"
        fun enqueue(context: Context) {
            val app = context.applicationContext as? TandemApplication ?: return
            val accountId = app.tokens.read()?.accountId ?: return
            val request = OneTimeWorkRequestBuilder<PushTokenRegistrationWorker>()
                .setInputData(workDataOf(KEY_ACCOUNT to accountId))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("tandem-push-token-$accountId", ExistingWorkPolicy.REPLACE, request)
        }
    }
}
