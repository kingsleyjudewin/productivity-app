package com.dayzero.app.health

import android.Manifest
import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import com.dayzero.app.data.local.DayZeroDatabase
import com.dayzero.app.data.repo.ListenerRebinder
import com.dayzero.app.data.repo.PaymentAppRepository
import com.dayzero.app.data.repo.SettingsRepository
import com.dayzero.app.domain.Clock
import com.dayzero.app.domain.health.HealthInputs
import com.dayzero.app.domain.health.HealthKind
import com.dayzero.app.domain.health.HealthStore
import com.dayzero.app.monitor.MonitorService
import com.dayzero.app.monitor.UsageAccess
import com.dayzero.app.payments.PaymentListenerService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** Survives process restarts so "last successful check" is still known after the app is killed. */
@Singleton
class SharedPrefsHealthStore @Inject constructor(@ApplicationContext ctx: Context) : HealthStore {
    private val prefs = ctx.getSharedPreferences("dayzero_health", Context.MODE_PRIVATE)
    override fun mark(kind: HealthKind, at: Long) { prefs.edit().putLong(kind.name, at).apply() }
    override fun get(kind: HealthKind): Long? = if (prefs.contains(kind.name)) prefs.getLong(kind.name, 0) else null
    override fun clear(kind: HealthKind) { prefs.edit().remove(kind.name).apply() }
}

/** Reads real OS state. Nothing here is cached or assumed. */
@Singleton
class DeviceHealthChecker @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val db: DayZeroDatabase,
    private val settings: SettingsRepository,
    private val apps: PaymentAppRepository,
    private val store: HealthStore,
    private val clock: Clock,
) {
    suspend fun inputs(): HealthInputs {
        val s = settings.current()
        val pm = ctx.getSystemService(PowerManager::class.java)
        val am = ctx.getSystemService(AlarmManager::class.java)
        return HealthInputs(
            now = clock.now(),
            usageAccess = UsageAccess.isGranted(ctx),
            notificationListenerAccess = Access.listenerEnabled(ctx),
            notificationsAllowed = Access.notificationsAllowed(ctx),
            batteryUnrestricted = pm?.isIgnoringBatteryOptimizations(ctx.packageName) == true,
            monitoringEnabled = s.monitoringEnabled,
            monitorServiceRunning = MonitorService.running,
            listenerConnected = PaymentListenerService.connected,
            paymentAppsSelected = apps.observeSelected().first().size,
            exactAlarmsAllowed = Build.VERSION.SDK_INT < 31 || am?.canScheduleExactAlarms() == true,
            activeTasks = db.taskDao().getActive().size,
            lastMonitorOk = store.get(HealthKind.MONITOR_OK),
            lastReminderSync = store.get(HealthKind.REMINDER_SYNC),
            lastPaymentDetected = store.get(HealthKind.PAYMENT_DETECTED),
            databaseOk = DatabaseIntegrity.isHealthy(db),
            databaseQuarantinedAt = store.get(HealthKind.DB_QUARANTINED),
        )
    }
}

object Access {
    fun listenerEnabled(ctx: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    fun notificationsAllowed(ctx: Context): Boolean {
        if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < 33 ||
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
}

object DatabaseIntegrity {
    /** quick_check finds structural corruption; foreign_key_check must be empty (there are none by design). */
    fun isHealthy(db: DayZeroDatabase): Boolean = try {
        val h = db.openHelper.readableDatabase
        val ok = h.query("PRAGMA quick_check").use { it.moveToFirst() && it.getString(0) == "ok" }
        ok && h.query("PRAGMA foreign_key_check").use { !it.moveToFirst() }
    } catch (e: Exception) { false }
}

@Singleton
class AndroidListenerRebinder @Inject constructor(@ApplicationContext private val ctx: Context) : ListenerRebinder {
    /**
     * Android binds an enabled listener by itself after boot. If the process died and it is still
     * not connected, requestRebind() asks the system to bind it again; it is a no-op without access.
     */
    override fun rebindIfNeeded() {
        if (!Access.listenerEnabled(ctx) || PaymentListenerService.connected) return
        try { NotificationListenerService.requestRebind(ComponentName(ctx, PaymentListenerService::class.java)) } catch (_: Exception) { }
    }
}
