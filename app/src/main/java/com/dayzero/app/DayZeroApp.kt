package com.dayzero.app

import android.app.Application
import com.dayzero.app.monitor.UsageWork
import com.dayzero.app.reminders.Channels
import com.dayzero.app.reminders.ReminderWork
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class DayZeroApp : Application(), androidx.work.Configuration.Provider {
    /**
     * WorkManager is initialised on demand (its startup initializer is removed in the manifest) so its database and
     * thread-pool setup no longer run on the main thread before the first frame. The system still initialises it
     * through this provider whenever it needs to run a job in a fresh process.
     */
    override val workManagerConfiguration: androidx.work.Configuration
        get() = androidx.work.Configuration.Builder().build()

    override fun onCreate() {
        super.onCreate()
        // Debuggable builds only: log (never crash) main-thread disk/network access and leaked closeables.
        if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            android.os.StrictMode.setThreadPolicy(android.os.StrictMode.ThreadPolicy.Builder().detectAll().penaltyLog().build())
            android.os.StrictMode.setVmPolicy(android.os.StrictMode.VmPolicy.Builder().detectLeakedClosableObjects().detectLeakedSqlLiteObjects().detectActivityLeaks().penaltyLog().build())
        }
        Channels.ensure(this)
        // Idempotent re-arm on every process start, but off the main thread: the first WorkManager call builds its
        // database. Reliability is unchanged (same three calls); only the thread differs.
        Thread({
            ReminderWork.schedulePeriodic(this)
            UsageWork.schedulePeriodic(this)
            ReminderWork.syncNow(this)
        }, "dz-startup").start()
    }
}
