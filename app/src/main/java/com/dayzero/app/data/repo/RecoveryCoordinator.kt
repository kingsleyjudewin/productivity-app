package com.dayzero.app.data.repo

import com.dayzero.app.data.local.AppUsageDao
import com.dayzero.app.data.local.NotificationSeenDao
import com.dayzero.app.domain.Clock
import com.dayzero.app.domain.DayKeys
import com.dayzero.app.domain.health.HealthKind
import com.dayzero.app.domain.health.HealthStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** Starts/stops the live monitoring service to match settings and permissions. */
interface MonitorControl { suspend fun sync() }

/** Asks Android to reconnect the notification listener if it has dropped. */
interface ListenerRebinder { fun rebindIfNeeded() }

data class RecoveryReport(val failed: List<String>) { val ok get() = failed.isEmpty() }

/**
 * One idempotent routine for "make everything consistent again", used after reboot, app update,
 * clock change, backup restore, from the 15-minute worker and from the Device Health refresh button.
 * Every step is independent: a failure in one is reported but never stops the others.
 * Running it twice is harmless: reminders, interventions and the budget alert all persist their
 * "already fired" state in the database, so nothing is announced a second time.
 */
@Singleton
class RecoveryCoordinator @Inject constructor(
    private val reminders: ReminderEngine,
    private val screen: ScreenTimeEngine,
    private val monitor: MonitorControl,
    private val budgets: BudgetRepository,
    private val settings: SettingsRepository,
    private val rebinder: ListenerRebinder,
    private val seenDao: NotificationSeenDao,
    private val usageDao: AppUsageDao,
    private val health: HealthStore,
    private val clock: Clock,
) {
    private val mutex = Mutex()

    suspend fun recover(): RecoveryReport = mutex.withLock {
        val failed = mutableListOf<String>()
        suspend fun step(name: String, block: suspend () -> Unit) {
            try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { failed += name }
        }
        step("reminders") { reminders.syncAll() }                       // re-arm alarms, fire what came due
        step("screen-time") { screen.refresh() }                         // reconcile today's usage
        step("monitor-service") { monitor.sync() }                       // service only when Android permits
        step("budget") {                                                 // recalc; never re-alerts a known crossing
            val s = settings.current()
            budgets.reevaluate(DayKeys.keyFor(clock.now(), s.resetMinuteOfDay))
        }
        step("payment-listener") { rebinder.rebindIfNeeded() }
        step("maintenance") {
            val now = clock.now()
            seenDao.prune(now - PaymentIngestor.RETENTION_MS)
            val today = DayKeys.keyFor(now, settings.current().resetMinuteOfDay)
            usageDao.pruneBefore(DayKeys.shift(today, -USAGE_RETENTION_DAYS.toLong()))
        }
        if (failed.isEmpty()) health.mark(HealthKind.RECOVERY, clock.now())
        RecoveryReport(failed)
    }

    companion object { const val USAGE_RETENTION_DAYS = 180 }
}
