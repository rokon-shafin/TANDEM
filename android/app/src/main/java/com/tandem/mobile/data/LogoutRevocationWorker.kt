package com.tandem.mobile.data

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tandem.mobile.BuildConfig
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Retries server revocation using only an encrypted, captured old-session token. */
class LogoutRevocationWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val store = TokenVault(applicationContext)
        return try {
            while (true) {
                val pending = store.pendingLogouts()
                if (pending.isEmpty()) return Result.success()
                for (item in pending) {
                    val response = ApiClient.create(BuildConfig.API_BASE_URL, store)
                        .logout(LogoutRequest(item.refreshToken))
                    if (!response.isSuccessful) return Result.retry()
                    store.completeLogout(item.id)
                }
            }
            @Suppress("UNREACHABLE_CODE") Result.success()
        } catch (_: IOException) {
            Result.retry()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_WORK = "tandem-pending-session-revocations"

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<LogoutRevocationWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_WORK, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        fun recover(context: Context) {
            if (TokenVault(context).pendingLogouts().isNotEmpty()) enqueue(context)
        }
    }
}
