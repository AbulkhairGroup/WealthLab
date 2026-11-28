package com.abulkhair.wealthlab

import android.app.Application
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.abulkhair.wealthlab.work.AutoBackupWorker
import com.abulkhair.wealthlab.work.RecurringWorker
import com.abulkhair.wealthlab.work.ReminderWorker
import java.util.concurrent.TimeUnit

/**
 * Application entry point: builds the single [AppContainer] and schedules the three background jobs.
 *
 * All three jobs are LOCAL ONLY (no network constraint is meaningful because the app has no INTERNET
 * permission in this build). They run at coarse intervals to stay friendly to battery.
 */
class WealthLabApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        scheduleWork()
    }

    private fun scheduleWork() {
        val wm = WorkManager.getInstance(this)
        val offline = Constraints.Builder().setRequiredNetworkType(NetworkType.NOT_REQUIRED).build()

        // Recurring engine: every 15 minutes, WorkManager's minimum periodic interval.
        wm.enqueueUniquePeriodicWork(
            RecurringWorker.NAME, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<RecurringWorker>(15, TimeUnit.MINUTES)
                .setConstraints(offline).build()
        )
        // Reminders: notifications must be timely, so this also runs every 15 minutes.
        wm.enqueueUniquePeriodicWork(
            ReminderWorker.NAME, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ReminderWorker>(15, TimeUnit.MINUTES)
                .setConstraints(offline).build()
        )
        // Auto backup: once a day (keeps last N copies, user-chosen folder).
        wm.enqueueUniquePeriodicWork(
            AutoBackupWorker.NAME, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<AutoBackupWorker>(1, TimeUnit.DAYS)
                .setConstraints(offline).build()
        )
    }
}
