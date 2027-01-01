package com.tandem.mobile

import com.tandem.mobile.data.persistentPendingOperations

import android.app.Application
import androidx.room.Room
import com.google.gson.Gson
import com.tandem.mobile.data.*
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.tandem.mobile.notifications.NotificationPollWorker
import com.tandem.mobile.notifications.WorkReminderScheduler
import com.tandem.mobile.notifications.PushTokenRegistrationWorker
import com.tandem.mobile.notifications.runIsolatedRecoverySteps
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.tandem.mobile.sharing.LocationSharingService
import com.tandem.mobile.sharing.ScreenTimeUploadWorker
import com.tandem.mobile.sharing.SharingPermissions
import com.tandem.mobile.sharing.SharingStore

class TandemApplication : Application() {
    lateinit var tokens: TokenVault
        private set
    lateinit var repository: WorkspaceRepository
        private set
    override fun onCreate() {
        super.onCreate()
        configureFirebaseIfPresent()
        tokens = TokenVault(this)
        val db = Room.databaseBuilder(this, TandemCacheDatabase::class.java, "tandem-cache.db").build()
        repository = WorkspaceRepository(
            ApiClient.create(BuildConfig.API_BASE_URL, tokens) { WorkReminderScheduler.cancelAll(this) },
            tokens, AccountCache(db.cache(), Gson(), db),
            persistentPendingOperations(this),
            { WorkReminderScheduler.cancelAll(this) },
            tokens,
            { com.tandem.mobile.data.LogoutRevocationWorker.enqueue(this) }
        )
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            // Isolated: a completion-ledger failure must not block work-alarm restore.
            runIsolatedRecoverySteps(
                listOf(
                    "completion_recovery" to {
                        com.tandem.mobile.notifications.ReminderCompletionWorker.recover(this@TandemApplication)
                    },
                    "logout_revocation_recovery" to {
                        com.tandem.mobile.data.LogoutRevocationWorker.recover(this@TandemApplication)
                    },
                    "work_alarm_restore" to { WorkReminderScheduler.rescheduleAll(this@TandemApplication) }
                )
            ) { step, failure ->
                android.util.Log.w("TandemStartup", "recovery_step_failed step=$step type=${failure.javaClass.simpleName}")
            }
        }
        PushTokenRegistrationWorker.enqueue(this)
        com.tandem.mobile.notifications.SyncedReminderSyncWorker.enqueuePeriodic(this)
        com.tandem.mobile.update.AppUpdateWorker.enqueueDaily(this)
        val work = WorkManager.getInstance(this)
        work.cancelUniqueWork("tandem-notification-poll")
        work.cancelUniqueWork("tandem-notification-poll-v2")
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val refresh = PeriodicWorkRequestBuilder<NotificationPollWorker>(15, TimeUnit.MINUTES, 5, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        work.enqueueUniquePeriodicWork("tandem-notification-poll-v3", ExistingPeriodicWorkPolicy.KEEP, refresh)
        // Isolated from the recovery steps above so sharing still resumes.
        runIsolatedRecoverySteps(listOf("sharing_resume" to { resumeSharingIfConsented() })) { step, failure ->
            android.util.Log.w("TandemStartup", "recovery_step_failed step=$step type=${failure.javaClass.simpleName}")
        }
    }

    /**
     * Sharing survives process death only while consent, account and Android
     * permission all still hold; otherwise nothing is started here.
     */
    private fun resumeSharingIfConsented() {
        val accountId = tokens.read()?.accountId ?: return
        val snapshot = SharingStore(this).snapshot()
        if (snapshot.accountId != accountId) return
        if (snapshot.locationEnabled && SharingPermissions.hasForegroundLocation(this)) {
            LocationSharingService.start(this, accountId)
        }
        if (snapshot.screenTimeEnabled) {
            ScreenTimeUploadWorker.enqueuePeriodic(this)
        }
    }

    private fun configureFirebaseIfPresent() {
        if (BuildConfig.FIREBASE_APP_ID.isBlank() || BuildConfig.FIREBASE_API_KEY.isBlank()
            || BuildConfig.FIREBASE_PROJECT_ID.isBlank() || BuildConfig.FIREBASE_SENDER_ID.isBlank()) return
        if (FirebaseApp.getApps(this).isNotEmpty()) return
        val options = FirebaseOptions.Builder()
            .setApplicationId(BuildConfig.FIREBASE_APP_ID)
            .setApiKey(BuildConfig.FIREBASE_API_KEY)
            .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
            .setGcmSenderId(BuildConfig.FIREBASE_SENDER_ID)
            .build()
        FirebaseApp.initializeApp(this, options)
    }
}
