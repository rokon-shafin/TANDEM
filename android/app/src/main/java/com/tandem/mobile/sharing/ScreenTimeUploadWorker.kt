package com.tandem.mobile.sharing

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
import retrofit2.HttpException
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Uploads this phone's screen time while the member keeps sharing on.
 *
 * <p>Account-bound: the worker does nothing unless the signed-in account is
 * the one that opted in, consent is still on, and Usage Access is still
 * granted. A 401/403 clears the local opt-in so uploads never loop against
 * a withdrawn consent.
 */
class ScreenTimeUploadWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? TandemApplication ?: return Result.failure()
        val store = SharingStore(applicationContext)
        val snapshot = store.snapshot()
        val sessionAccount = app.tokens.read()?.accountId ?: return Result.success()
        if (!snapshot.screenTimeEnabled || snapshot.accountId != sessionAccount) {
            return Result.success()
        }
        if (!SharingPermissions.hasUsageAccess(applicationContext)) return Result.success()
        val days = ScreenTimeCollector.collectTodayAndYesterday(applicationContext)
        if (days.isEmpty()) return Result.success()
        return try {
            days.forEach { day -> app.repository.uploadScreenTime(day) }
            Result.success()
        } catch (failure: HttpException) {
            when {
                failure.code() == 401 || failure.code() == 403 -> {
                    store.clear()
                    Result.success()
                }
                failure.code() == 429 || failure.code() in 500..599 -> Result.retry()
                else -> Result.success()
            }
        } catch (failure: IOException) {
            Result.retry()
        } catch (failure: Exception) {
            android.util.Log.w(
                "TandemSharing",
                "screen_time_upload_failed type=${failure.javaClass.simpleName}"
            )
            Result.success()
        }
    }

    companion object {
        private const val PERIODIC_WORK = "tandem-screen-time-upload"
        private const val NOW_WORK = "tandem-screen-time-upload-now"

        private fun constraints(): Constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        /** Periodic upload every 6 hours; safe to call on every app start. */
        fun enqueuePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<ScreenTimeUploadWorker>(
                6, TimeUnit.HOURS, 1, TimeUnit.HOURS
            ).setConstraints(constraints()).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun enqueueNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<ScreenTimeUploadWorker>()
                .setConstraints(constraints())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                NOW_WORK,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun cancel(context: Context) {
            val work = WorkManager.getInstance(context)
            work.cancelUniqueWork(PERIODIC_WORK)
            work.cancelUniqueWork(NOW_WORK)
        }
    }
}
